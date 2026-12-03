package cn.njuit.ai.forecast;

import cn.njuit.ai.application.forecast.AlertService;
import cn.njuit.ai.persistence.ForecastMapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 预警清单与关闭的规则（T054 / AC-15）：
 * 状态白名单、关闭原因必填、重复关闭返回冲突。
 */
class AlertServiceTest {

    private final ForecastMapper mapper = mock(ForecastMapper.class);
    private final AlertService service = new AlertService(mapper);

    private static Map<String, Object> alert(Long id, String status) {
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", id);
        row.put("status", status);
        row.put("basis", "预测增速 34%，阈值 20%");
        return row;
    }

    @Test
    void listRejectsUnknownStatus() {
        assertThatThrownBy(() -> service.list("DELETED", 10))
                .isInstanceOf(IllegalArgumentException.class);
        verify(mapper, never()).findAlerts(any(), anyInt());
    }

    @Test
    void listClampsLimitToUpperBound() {
        when(mapper.findAlerts("OPEN", 200)).thenReturn(Arrays.asList(alert(1L, "OPEN")));

        List<Map<String, Object>> rows = service.list("OPEN", 5000);

        assertThat(rows).hasSize(1);
        verify(mapper).findAlerts(eq("OPEN"), eq(200));
    }

    @Test
    void closeRequiresReason() {
        assertThatThrownBy(() -> service.close(1L, 7L, "   "))
                .isInstanceOf(IllegalArgumentException.class);
        verify(mapper, never()).closeAlert(any(), any(), any(), any());
    }

    @Test
    void closeMissingAlertIsNotFound() {
        when(mapper.findAlert(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.close(9L, 7L, "已处理"))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void closeAlreadyClosedIsConflict() {
        when(mapper.findAlert(9L)).thenReturn(alert(9L, "CLOSED"));
        when(mapper.closeAlert(9L, "CLOSED", 7L, "已处理")).thenReturn(0);

        assertThatThrownBy(() -> service.close(9L, 7L, "已处理"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ALREADY_CLOSED");
    }

    @Test
    void closeRecordsOperatorAndTrimmedReason() {
        Map<String, Object> closed = alert(9L, "CLOSED");
        closed.put("close_reason", "已处理");
        when(mapper.findAlert(9L)).thenReturn(alert(9L, "OPEN"), closed);
        when(mapper.closeAlert(9L, "CLOSED", 7L, "已处理")).thenReturn(1);

        Map<String, Object> result = service.close(9L, 7L, "  已处理 ");

        assertThat(result.get("status")).isEqualTo("CLOSED");
        verify(mapper).closeAlert(9L, "CLOSED", 7L, "已处理");
    }
}
