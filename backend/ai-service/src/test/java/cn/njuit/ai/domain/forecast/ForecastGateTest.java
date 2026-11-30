package cn.njuit.ai.domain.forecast;

import cn.njuit.common.domain.ForecastHorizon;
import cn.njuit.common.web.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-13][AC-14][T016]
 */
class ForecastGateTest {

    private final ForecastGate gate = new ForecastGate(30);
    private final ForecastResultFactory factory = new ForecastResultFactory();

    @Test
    @DisplayName("样本充足且方法说明齐全时允许预测")
    void allowsForecastWhenSampleSufficient() {
        GateResult result = gate.evaluate(120, ForecastHorizon.of(1), "Holt 线性趋势，年度滚动");

        assertTrue(result.allowed());
        assertNull(result.errorCode());
    }

    @Test
    @DisplayName("样本不足返回 INSUFFICIENT_SAMPLE 且不产出点值")
    void rejectsWhenSampleInsufficient() {
        GateResult result = gate.evaluate(10, ForecastHorizon.of(2), "Holt 线性趋势，年度滚动");

        assertFalse(result.allowed());
        assertEquals(ErrorCode.INSUFFICIENT_SAMPLE, result.errorCode());
        assertFalse(result.hasPointEstimate());
    }

    @Test
    @DisplayName("区间必须包含点值，否则构造即失败")
    void rejectsIntervalNotContainingValue() {
        assertThrows(IllegalArgumentException.class, () -> factory.create(
                ForecastEntityType.JOB, 1L, "江苏/南京", 2025,
                130.0, 80.0, 120.0, "Holt 线性趋势", "holt-1.0"));
    }

    @Test
    @DisplayName("方法说明缺失时构造失败")
    void rejectsMissingMethodNote() {
        assertThrows(IllegalArgumentException.class, () -> factory.create(
                ForecastEntityType.SKILL, 2L, "江苏/南京", 2025,
                100.0, 80.0, 120.0, "  ", "holt-1.0"));
    }

    @Test
    @DisplayName("样本不足时给出仅供趋势参考的结果，数值与区间为空")
    void producesInsufficientResultWithoutPointValue() {
        ForecastResult result = factory.insufficient(
                ForecastEntityType.SKILL, 2L, "江苏/南京", 2025,
                "样本量低于阈值 30，仅给出趋势参考");

        assertTrue(result.insufficientFlag());
        assertNull(result.value());
        assertNull(result.lowerBound());
        assertNull(result.upperBound());
        assertTrue(result.methodNote().contains("趋势参考"));
    }
}
