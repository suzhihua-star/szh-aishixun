package cn.njuit.data.application.analysis;

import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.persistence.StatMapper;
import cn.njuit.data.persistence.StatSnapshotRow;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 统计快照：生成、幂等复用与数值回溯。
 *
 * <p>实现来源：T032。
 *
 * <p>口径：只统计 {@code job_skill.stat_eligible = 1} 的行（INV-04），
 * 参与计算的批次集合写入 {@code stat_snapshot.source_batch_ids}（AC-12）。
 */
@Service
public class StatService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final AtomicInteger SEQ = new AtomicInteger();

    private final StatMapper statMapper;
    private final ObjectMapper objectMapper;

    public StatService(StatMapper statMapper, ObjectMapper objectMapper) {
        this.statMapper = statMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public StatSnapshotView build(String metricCode, String province, String city,
                                  LocalDate windowStart, LocalDate windowEnd, Long operatorId) {
        if (metricCode == null || province == null || city == null) {
            throw new IllegalArgumentException("指标与区域不能为空");
        }
        // 窗口留空时回退到该区域招聘数据的实际范围：页面上不必先知道数据集覆盖哪几个月。
        Map<String, Object> range = statMapper.findDateRange(province, city);
        LocalDate dataStart = toDate(range == null ? null : range.get("minDate"));
        LocalDate dataEnd = toDate(range == null ? null : range.get("maxDate"));
        if (dataStart == null || dataEnd == null) {
            throw new IllegalStateException("该区域还没有招聘数据，无法生成统计快照");
        }
        if (windowStart == null) {
            windowStart = dataStart;
        }
        if (windowEnd == null) {
            windowEnd = dataEnd;
        }
        if (windowEnd.isBefore(windowStart)) {
            throw new IllegalArgumentException("窗口结束不得早于开始");
        }
        String start = windowStart.toString();
        String end = windowEnd.toString();
        String scopeJson = scopeJson(province, city);

        Long existingId = statMapper.findReadySnapshotId(metricCode, start, end, scopeJson);
        if (existingId != null) {
            return load(existingId.longValue());
        }

        StatSnapshotRow row = new StatSnapshotRow();
        row.setSnapshotNo(nextSnapshotNo());
        row.setMetricCode(metricCode);
        row.setScopeJson(scopeJson);
        row.setWindowStart(start);
        row.setWindowEnd(end);
        row.setCaliberNote("只统计已复核或自动通过的技能要求；按岗位去重；区域=" + province + "/" + city);
        row.setOperatorId(operatorId);
        statMapper.insertSnapshot(row);

        List<StatValue> values = compute(metricCode, province, city, start, end);
        // 窗口与数据范围有交集却没有任何已复核技能 = 操作错误（提示去复核）；
        // 窗口完全落在数据范围之外 = 合法的空快照，页面显示 0 而不是报错（StatSnapshotTest / AC-12）。
        boolean overlapsData = !(windowEnd.isBefore(dataStart) || windowStart.isAfter(dataEnd));
        if (values.isEmpty() && overlapsData) {
            throw new IllegalStateException("窗口 " + start + " ~ " + end + " 内没有已复核的技能要求（INV-04）；"
                    + "先到「技能复核」通过 AI 抽取结果，或留空窗口按数据集范围生成；数据集覆盖 "
                    + dataStart + " ~ " + dataEnd);
        }
        for (StatValue value : values) {
            statMapper.insertResult(row.getId(), value.getEntityType(), value.getEntityId(),
                    value.getRegionCode(), value.getPeriod(), value.getMetricValue(), value.getRankNo());
        }
        statMapper.markReady(row.getId(), batchJson(province, city, start, end));
        return load(row.getId().longValue());
    }

    public StatSnapshotView load(Long id) {
        Map<String, Object> snapshot = statMapper.findSnapshot(id);
        if (snapshot == null) {
            throw new IllegalArgumentException(ErrorCode.NOT_FOUND.defaultMessage());
        }
        StatSnapshotView view = new StatSnapshotView();
        view.setId(((Number) snapshot.get("id")).longValue());
        view.setSnapshotNo(String.valueOf(snapshot.get("snapshotNo")));
        view.setMetricCode(String.valueOf(snapshot.get("metricCode")));
        view.setStatus(String.valueOf(snapshot.get("status")));
        view.setWindowStart(String.valueOf(snapshot.get("windowStart")));
        view.setWindowEnd(String.valueOf(snapshot.get("windowEnd")));
        view.setSourceBatchIds(parseBatches(String.valueOf(snapshot.get("sourceBatchIds"))));
        Map<String, String> scope = parseScope(String.valueOf(snapshot.get("scopeJson")));
        view.setQuarantinedCount(statMapper.countQuarantined(
                scope.get("province"), scope.get("city"),
                view.getWindowStart(), view.getWindowEnd()));
        view.setValues(statMapper.findResults(id));
        return view;
    }

    private List<StatValue> compute(String metricCode, String province, String city, String start, String end) {
        if (!"SKILL_HEAT".equals(metricCode)) {
            throw new IllegalArgumentException("暂只支持 SKILL_HEAT 口径");
        }
        List<Map<String, Object>> rows = statMapper.aggregateSkillHeat(province, city, start, end);
        List<StatValue> values = new ArrayList<StatValue>(rows.size());
        int rank = 0;
        for (Map<String, Object> row : rows) {
            rank++;
            values.add(new StatValue("SKILL", ((Number) row.get("skillId")).longValue(), city,
                    end, ((Number) row.get("cnt")).doubleValue(), Integer.valueOf(rank)));
        }
        return values;
    }

    /** MyBatis 返回的可能是 java.sql.Date / LocalDate / 字符串，这里统一成 LocalDate。 */
    private LocalDate toDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate) {
            return (LocalDate) value;
        }
        if (value instanceof java.sql.Date) {
            return ((java.sql.Date) value).toLocalDate();
        }
        if (value instanceof java.util.Date) {
            return new java.sql.Date(((java.util.Date) value).getTime()).toLocalDate();
        }
        String text = String.valueOf(value);
        return LocalDate.parse(text.length() > 10 ? text.substring(0, 10) : text);
    }

    private String batchJson(String province, String city, String start, String end) {
        List<Long> ids = statMapper.findSourceBatchIds(province, city, start, end);
        try {
            return objectMapper.writeValueAsString(ids);
        } catch (Exception ex) {
            throw new IllegalStateException("批次列表序列化失败", ex);
        }
    }

    private List<Long> parseBatches(String json) {
        List<Long> ids = new ArrayList<Long>();
        try {
            List<?> raw = objectMapper.readValue(json == null ? "[]" : json, List.class);
            for (Object item : raw) {
                ids.add(Long.valueOf(String.valueOf(item)));
            }
        } catch (Exception ex) {
            throw new IllegalStateException("批次列表解析失败：" + json, ex);
        }
        return ids;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> parseScope(String json) {
        try {
            return objectMapper.readValue(json == null ? "{}" : json, Map.class);
        } catch (Exception ex) {
            throw new IllegalStateException("统计范围解析失败：" + json, ex);
        }
    }

    private String scopeJson(String province, String city) {
        Map<String, String> scope = new LinkedHashMap<String, String>();
        scope.put("province", province);
        scope.put("city", city);
        try {
            return objectMapper.writeValueAsString(scope);
        } catch (Exception ex) {
            throw new IllegalStateException("统计范围序列化失败", ex);
        }
    }

    private String nextSnapshotNo() {
        return "STAT" + java.time.LocalDateTime.now().format(NO_FORMAT)
                + String.format("%04d", Integer.valueOf(SEQ.incrementAndGet() % 10000));
    }
}
