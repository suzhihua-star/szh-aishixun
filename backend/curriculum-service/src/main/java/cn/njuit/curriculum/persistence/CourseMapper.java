package cn.njuit.curriculum.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 课程覆盖查询（AC-17）。
 *
 * <p>实现来源：T036。
 */
public interface CourseMapper {

    /** 启用状态的课程（选择器用）。 */
    List<CourseRow> findAll();

    CourseRow findCourse(@Param("id") Long id);

    List<CoveredKpRow> findCoveredKps(@Param("courseId") Long courseId);

    List<Long> findSkillIdsByKp(@Param("kpId") Long kpId);

    /** 被技能需要（skill_kp）但该课程未覆盖的 ACTIVE 知识点。 */
    List<GapKpRow> findGapKps(@Param("courseId") Long courseId);
}
