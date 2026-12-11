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
    /**
     * 口径版本写进 caliber_note 前缀：口径变化时新快照不复用旧快照，
     * 旧快照保留并标记 SUPERSEDED（REQ-06「口径变更→旧结果标记并说明」）。
     * 技能与招聘需求趋势是两套口径，各自独立版本，避免同一 metricCode 下误复用。
     */
    private static final String SKILL_CALIBER_VERSION = "CALIBER-2";
    private static final String POSTING_CALIBER_VERSION = "CALIBER-1";
    private static final String JOB_CALIBER_VERSION = "CALIBER-1";
    private static final String POSTING_TREND = "POSTING_TREND";
    private static final String JOB_HEAT = "JOB_HEAT";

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
        // 招聘需求趋势只看可统计的 ACTIVE 需求，避免被隔离/关闭数据把默认窗口撑大。
        Map<String, Object> range = (POSTING_TREND.equals(metricCode) || JOB_HEAT.equals(metricCode))
                ? statMapper.findPostingDateRange(province, city)
                : statMapper.findDateRange(province, city);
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
        String caliberNote = caliberNote(metricCode, province, city);

        Long existingId = statMapper.findReadySnapshotId(metricCode, start, end, scopeJson, caliberNote);
        if (existingId != null) {
            return load(existingId.longValue());
        }

        StatSnapshotRow row = new StatSnapshotRow();
        row.setSnapshotNo(nextSnapshotNo());
        row.setMetricCode(metricCode);
        row.setScopeJson(scopeJson);
        row.setWindowStart(start);
        row.setWindowEnd(end);
        row.setCaliberNote(caliberNote);
        row.setOperatorId(operatorId);
        statMapper.insertSnapshot(row);

        List<StatValue> values = compute(metricCode, province, city, start, end);
        // 窗口与数据范围有交集却没有任何已复核技能 = 操作错误（提示去复核）；
        // 窗口完全落在数据范围之外 = 合法的空快照，页面显示 0 而不是报错（StatSnapshotTest / AC-12）。
        boolean overlapsData = !(windowEnd.isBefore(dataStart) || windowStart.isAfter(dataEnd));
        if (values.isEmpty() && overlapsData) {
            String message;
            if (POSTING_TREND.equals(metricCode)) {
                message = "窗口 " + start + " ~ " + end + " 内没有可统计的招聘需求（INV-09）；"
                        + "检查岗位/企业/需求状态，或留空窗口按可统计范围生成；数据集覆盖 "
                        + dataStart + " ~ " + dataEnd;
            } else if (JOB_HEAT.equals(metricCode)) {
                message = "窗口 " + start + " ~ " + end + " 内没有可统计的岗位（INV-09）；"
                        + "检查岗位/企业/需求状态，或留空窗口按可统计范围生成；数据集覆盖 "
                        + dataStart + " ~ " + dataEnd;
            } else {
                message = "窗口 " + start + " ~ " + end + " 内没有已复核的技能要求（INV-04）；"
                        + "先到「技能复核」通过 AI 抽取结果，或留空窗口按数据集范围生成；数据集覆盖 "
                        + dataStart + " ~ " + dataEnd;
            }
            throw new IllegalStateException(message);
        }
        for (StatValue value : values) {
            statMapper.insertResult(row.getId(), value.getEntityType(), value.getEntityId(),
                    value.getRegionCode(), value.getPeriod(), value.getMetricValue(), value.getRankNo());
        }
        statMapper.markReady(row.getId(), batchJson(metricCode, province, city, start, end));
        // 新口径快照就绪后，把同指标、同窗口、同范围的旧口径 READY 快照置为 SUPERSEDED：
        // 预测与报表只读 READY，避免新旧口径混在同一条趋势里（REQ-06）。
        statMapper.supersedeOtherCaliber(metricCode, start, end, scopeJson, caliberNote);
        return load(row.getId().longValue());
    }

    /** 页面用：列出已生成且未删除的快照，按 ID 倒序。 */
    public List<StatSnapshotSummary> list() {
        return statMapper.findSnapshotSummaries();
    }

    /**
     * 逻辑删除快照：保留快照与结果行供审计/历史引用（INV-06），列表不再展示；
     * 直接按 ID 加载已删除快照返回 NOT_FOUND。
     */
    @Transactional
    public void delete(Long id) {
        Map<String, Object> snapshot = statMapper.findSnapshot(id);
        if (snapshot == null) {
            throw new IllegalArgumentException(ErrorCode.NOT_FOUND.defaultMessage());
        }
        statMapper.markDeleted(id);
    }

    public StatSnapshotView load(Long id) {
        Map<String, Object> snapshot = statMapper.findSnapshot(id);
        if (snapshot == null || "DELETED".equals(String.valueOf(snapshot.get("status")))) {
            throw new IllegalArgumentException(ErrorCode.NOT_FOUND.defaultMessage());
        }
        StatSnapshotView view = new StatSnapshotView();
        view.setId(((Number) snapshot.get("id")).longValue());
        view.setSnapshotNo(String.valueOf(snapshot.get("snapshotNo")));
        String metricCode = String.valueOf(snapshot.get("metricCode"));
        view.setMetricCode(metricCode);
        view.setStatus(String.valueOf(snapshot.get("status")));
        view.setWindowStart(String.valueOf(snapshot.get("windowStart")));
        view.setWindowEnd(String.valueOf(snapshot.get("windowEnd")));
        view.setSourceBatchIds(parseBatches(String.valueOf(snapshot.get("sourceBatchIds"))));
        Map<String, String> scope = parseScope(String.valueOf(snapshot.get("scopeJson")));
        int quarantined = (POSTING_TREND.equals(metricCode) || JOB_HEAT.equals(metricCode))
                ? statMapper.countQuarantinedPostings(scope.get("province"), scope.get("city"),
                        view.getWindowStart(), view.getWindowEnd())
                : statMapper.countQuarantined(scope.get("province"), scope.get("city"),
                        view.getWindowStart(), view.getWindowEnd());
        view.setQuarantinedCount(quarantined);
        view.setValues(statMapper.findResults(id));
        return view;
    }

    private List<StatValue> compute(String metricCode, String province, String city, String start, String end) {
        if (POSTING_TREND.equals(metricCode)) {
            return computePostingTrend(province, city, start, end);
        }
        if (JOB_HEAT.equals(metricCode)) {
            return computeRanked(statMapper.aggregateJobMonthly(province, city, start, end),
                    "JOB", "jobId", city);
        }
        if (!"SKILL_HEAT".equals(metricCode) && !"SKILL_TREND".equals(metricCode)) {
            throw new IllegalArgumentException("暂只支持 SKILL_HEAT / SKILL_TREND / JOB_HEAT / POSTING_TREND 口径");
        }
        return computeRanked(statMapper.aggregateSkillMonthly(province, city, start, end),
                "SKILL", "skillId", city);
    }

    /**
     * 多对象指标（技能/岗位）的通用排名：按同一周期内计数降序，并列同名次。
     * 排名不能跨周期递增，否则月度多期时第二期会从 24 开始（REQ-06）。
     */
    private List<StatValue> computeRanked(List<Map<String, Object>> rows, String entityType,
                                          String idKey, String city) {
        List<StatValue> values = new ArrayList<StatValue>(rows.size());
        Map<String, Integer> nextRankByPeriod = new LinkedHashMap<String, Integer>();
        Map<String, Integer> lastRankByPeriod = new LinkedHashMap<String, Integer>();
        Map<String, Double> lastValueByPeriod = new LinkedHashMap<String, Double>();
        for (Map<String, Object> row : rows) {
            String period = String.valueOf(row.get("period"));
            double count = ((Number) row.get("cnt")).doubleValue();
            Integer nextRank = nextRankByPeriod.get(period);
            if (nextRank == null) {
                nextRank = Integer.valueOf(1);
            }
            Double lastValue = lastValueByPeriod.get(period);
            int rank = lastValue != null && Double.compare(lastValue.doubleValue(), count) == 0
                    ? lastRankByPeriod.get(period).intValue()
                    : nextRank.intValue();
            lastRankByPeriod.put(period, Integer.valueOf(rank));
            lastValueByPeriod.put(period, Double.valueOf(count));
            nextRankByPeriod.put(period, Integer.valueOf(nextRank.intValue() + 1));
            values.add(new StatValue(entityType, ((Number) row.get(idKey)).longValue(), city,
                    period, count, Integer.valueOf(rank)));
        }
        return values;
    }

    /**
     * 招聘需求趋势：按月统计 ACTIVE 招聘需求条数。与技能口径分开，避免把“技能已复核”
     * 的门槛套到招聘需求上；每期只有一个区域汇总对象，rank 固定 1。
     */
    private List<StatValue> computePostingTrend(String province, String city, String start, String end) {
        List<Map<String, Object>> rows = statMapper.aggregatePostingMonthly(province, city, start, end);
        // 市级为空表示省级汇总，结果仍需挂到省级 region_code 上，预测页才能按省读取。
        String regionCode = (city == null || city.trim().isEmpty()) ? province : city;
        List<StatValue> values = new ArrayList<StatValue>(rows.size());
        for (Map<String, Object> row : rows) {
            String period = String.valueOf(row.get("period"));
            double count = ((Number) row.get("cnt")).doubleValue();
            values.add(new StatValue("REGION", Long.valueOf(0L), regionCode, period, count, Integer.valueOf(1)));
        }
        return values;
    }

    private String caliberNote(String metricCode, String province, String city) {
        if (POSTING_TREND.equals(metricCode)) {
            return POSTING_CALIBER_VERSION
                    + "|只统计 ACTIVE 岗位/企业下的 ACTIVE 招聘需求；按招聘需求条数计数；按发布月份聚合；区域="
                    + province + "/" + city;
        }
        if (JOB_HEAT.equals(metricCode)) {
            return JOB_CALIBER_VERSION
                    + "|只统计 ACTIVE 岗位/企业下的 ACTIVE 招聘需求；按岗位去重计数；按发布月份聚合；区域="
                    + province + "/" + city;
        }
        return SKILL_CALIBER_VERSION + "|只统计已复核或自动通过的技能要求；按岗位去重；按招聘发布月份聚合；区域="
                + province + "/" + city;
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

    private String batchJson(String metricCode, String province, String city, String start, String end) {
        List<Long> ids = (POSTING_TREND.equals(metricCode) || JOB_HEAT.equals(metricCode))
                ? statMapper.findPostingSourceBatchIds(province, city, start, end)
                : statMapper.findSourceBatchIds(province, city, start, end);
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
