package cn.njuit.ai.domain.forecast;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-15][T020]
 */
class AlertFactoryTest {

    private final AlertFactory factory = new AlertFactory();

    private AlertDraft draft(String basis, Long statSnapshotId, Long forecastResultId) {
        return new AlertDraft(AlertType.SKILL_SURGE, AlertEntityType.SKILL, 10L, "江苏/南京",
                Direction.UP, 0.35, "{\"threshold\":0.20}", basis, statSnapshotId, forecastResultId);
    }

    @Test
    @DisplayName("预警包含对象、方向、幅度与判断依据")
    void alertCarriesFourElements() {
        Alert alert = factory.build(draft("近 30 天 Java 需求上升 35%", 99L, null));

        assertEquals(AlertEntityType.SKILL, alert.entityType());
        assertEquals(Direction.UP, alert.direction());
        assertEquals(0.35, alert.magnitude(), 1e-9);
        assertTrue(alert.basis().contains("35%"));
    }

    @Test
    @DisplayName("判断依据为空时拒绝生成预警")
    void alertWithoutBasisIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> factory.build(draft("  ", 99L, null)));
    }

    @Test
    @DisplayName("没有统计或预测来源时拒绝生成预警")
    void alertWithoutEvidenceIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> factory.build(draft("依据充分", null, null)));
    }
}
