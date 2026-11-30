package cn.njuit.common.domain;

/**
 * 学年值对象：以起始年标识，展示为「2024-2025」。
 *
 * <p>实现来源：T021 / spec.md REQ-11（年度滚动调整）。
 */
public final class AcademicYear {

    private static final int MIN_YEAR = 2000;
    private static final int MAX_YEAR = 2100;

    private final int startYear;

    private AcademicYear(int startYear) {
        this.startYear = startYear;
    }

    public static AcademicYear of(int startYear) {
        if (startYear < MIN_YEAR || startYear > MAX_YEAR) {
            throw new IllegalArgumentException("学年起始年必须在 " + MIN_YEAR + "–" + MAX_YEAR + " 之间，实际 " + startYear);
        }
        return new AcademicYear(startYear);
    }

    public int startYear() {
        return startYear;
    }

    public int endYear() {
        return startYear + 1;
    }

    public AcademicYear next() {
        return new AcademicYear(startYear + 1);
    }

    public String label() {
        return startYear + "-" + endYear();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof AcademicYear && ((AcademicYear) o).startYear == startYear;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(startYear);
    }

    @Override
    public String toString() {
        return label();
    }
}
