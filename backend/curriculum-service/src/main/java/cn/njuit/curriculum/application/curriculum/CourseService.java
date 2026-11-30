package cn.njuit.curriculum.application.curriculum;

import cn.njuit.curriculum.persistence.CourseMapper;
import cn.njuit.curriculum.persistence.CourseRow;
import cn.njuit.curriculum.persistence.CoveredKpRow;
import cn.njuit.curriculum.persistence.GapKpRow;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 课程覆盖查询：课程 → 知识点 → 技能；未被覆盖但被技能需要的知识点列为缺口（AC-17、REQ-10）。
 *
 * <p>实现来源：T036。
 */
@Service
public class CourseService {

    private final CourseMapper courseMapper;

    public CourseService(CourseMapper courseMapper) {
        this.courseMapper = courseMapper;
    }

    public CourseCoverageView coverage(Long courseId) {
        if (courseId == null) {
            throw new IllegalArgumentException("courseId 不能为空");
        }
        CourseRow course = courseMapper.findCourse(courseId);
        if (course == null) {
            throw new IllegalArgumentException("课程不存在：" + courseId);
        }

        List<CoveredKpRow> coveredRows = courseMapper.findCoveredKps(courseId);
        List<CoverageItem> covered = new ArrayList<>();
        Set<Long> skills = new LinkedHashSet<>();
        for (CoveredKpRow row : coveredRows) {
            List<Long> kpSkills = courseMapper.findSkillIdsByKp(row.getKpId());
            skills.addAll(kpSkills);
            covered.add(new CoverageItem(row.getKpId(), row.getKpCode(), row.getKpName(),
                    row.getCoverageLevel(), kpSkills));
        }

        List<CoverageGap> gaps = new ArrayList<>();
        for (GapKpRow row : courseMapper.findGapKps(courseId)) {
            List<Long> gapSkills = courseMapper.findSkillIdsByKp(row.getKpId());
            if (!gapSkills.isEmpty()) {
                gaps.add(new CoverageGap(row.getKpId(), row.getKpCode(), row.getKpName(), gapSkills));
            }
        }

        return new CourseCoverageView(course.getId(), course.getCourseName(), covered,
                new ArrayList<>(skills), gaps);
    }
}
