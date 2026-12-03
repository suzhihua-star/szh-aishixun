package cn.njuit.ai.application.forecast;

import cn.njuit.ai.persistence.ForecastMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * 预警清单与关闭（实现来源：T054，对应 AC-15）。
 *
 * <p>关闭只允许 OPEN / ACKED；重复关闭或已标记误报返回冲突，由 Controller 转 409。
 */
@Service
public class AlertService {

    private static final Set<String> STATUSES =
            new HashSet<String>(Arrays.asList("OPEN", "ACKED", "CLOSED", "FALSE_POSITIVE"));

    private final ForecastMapper forecastMapper;

    public AlertService(ForecastMapper forecastMapper) {
        this.forecastMapper = forecastMapper;
    }

    public List<Map<String, Object>> list(String status, int limit) {
        if (status != null && !status.trim().isEmpty() && !STATUSES.contains(status)) {
            throw new IllegalArgumentException("未知的预警状态：" + status);
        }
        int size = Math.min(Math.max(limit, 1), 200);
        String filter = status == null || status.trim().isEmpty() ? null : status;
        return forecastMapper.findAlerts(filter, size);
    }

    @Transactional
    public Map<String, Object> close(Long id, Long operatorId, String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("关闭原因不能为空");
        }
        Map<String, Object> alert = forecastMapper.findAlert(id);
        if (alert == null) {
            throw new NoSuchElementException("预警不存在：" + id);
        }
        int updated = forecastMapper.closeAlert(id, "CLOSED", operatorId, reason.trim());
        if (updated == 0) {
            throw new IllegalStateException("ALREADY_CLOSED：该预警已关闭或已标记误报");
        }
        return forecastMapper.findAlert(id);
    }
}
