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

    CourseRow findByCode(@Param("courseCode") String courseCode);

    /** 新增课程；useGeneratedKeys 回填 id。 */
    int insertCourse(@Param("course") CourseRow course, @Param("updatedBy") Long updatedBy);

    /** 课程覆盖页可选的 ACTIVE 知识点。 */
    List<KpRow> findAllKps();

    KpRow findKp(@Param("id") Long id);

    /** 课程创建时登记初始覆盖点，默认 PARTIAL。 */
    int insertCourseKp(@Param("courseId") Long courseId, @Param("kpId") Long kpId,
            @Param("coverageLevel") String coverageLevel, @Param("updatedBy") Long updatedBy);

    /** 已有课程补充知识点：重复映射保留原覆盖程度。 */
    int insertCourseKpIfAbsent(@Param("courseId") Long courseId, @Param("kpId") Long kpId,
            @Param("coverageLevel") String coverageLevel, @Param("updatedBy") Long updatedBy);

    List<CoveredKpRow> findCoveredKps(@Param("courseId") Long courseId);

    List<Long> findSkillIdsByKp(@Param("kpId") Long kpId);

    /** 被技能需要（skill_kp）但该课程未覆盖的 ACTIVE 知识点。 */
    List<GapKpRow> findGapKps(@Param("courseId") Long courseId);
}
