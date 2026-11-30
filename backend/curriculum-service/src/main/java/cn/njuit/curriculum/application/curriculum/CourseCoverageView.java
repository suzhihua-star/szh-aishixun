package cn.njuit.curriculum.application.curriculum;

import java.util.ArrayList;
import java.util.List;

/**
 * 课程覆盖视图：覆盖知识点、对应岗位技能、未覆盖缺口（AC-17）。
 *
 * <p>实现来源：T036。
 */
public class CourseCoverageView {

    private final Long courseId;
    private final String courseName;
    private final List<CoverageItem> covered;
    private final List<Long> skillIds;
    private final List<CoverageGap> gaps;

    public CourseCoverageView(Long courseId, String courseName, List<CoverageItem> covered,
            List<Long> skillIds, List<CoverageGap> gaps) {
        this.courseId = courseId;
        this.courseName = courseName;
        this.covered = covered == null ? new ArrayList<>() : new ArrayList<>(covered);
        this.skillIds = skillIds == null ? new ArrayList<>() : new ArrayList<>(skillIds);
        this.gaps = gaps == null ? new ArrayList<>() : new ArrayList<>(gaps);
    }

    public Long getCourseId() {
        return courseId;
    }

    public String getCourseName() {
        return courseName;
    }

    public List<CoverageItem> getCovered() {
        return new ArrayList<>(covered);
    }

    public List<Long> getSkillIds() {
        return new ArrayList<>(skillIds);
    }

    public List<CoverageGap> getGaps() {
        return new ArrayList<>(gaps);
    }
}
