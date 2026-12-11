package cn.njuit.curriculum.application.curriculum;

import cn.njuit.curriculum.persistence.CourseMapper;
import cn.njuit.curriculum.persistence.CourseRow;
import cn.njuit.curriculum.persistence.CoveredKpRow;
import cn.njuit.curriculum.persistence.GapKpRow;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 课程覆盖查询：课程 → 知识点 → 技能；未被覆盖但被技能需要的知识点列为缺口（AC-17、REQ-10）。
 *
 * <p>实现来源：T036。
 */
@Service
public class CourseService {

    /** 课程号：字母开头，允许字母/数字/连字符，2–32 位；入库统一大写。 */
    private static final Pattern COURSE_CODE_PATTERN = Pattern.compile("[A-Za-z][A-Za-z0-9-]{1,31}");
    private static final BigDecimal MAX_CREDIT = new BigDecimal("99.9");
    private static final int MAX_HOURS = 999;
    private static final int MAX_DESCRIPTION = 1000;

    private final CourseMapper courseMapper;

    public CourseService(CourseMapper courseMapper) {
        this.courseMapper = courseMapper;
    }

    /**
     * 增设课程：课程号唯一、格式受控；可同时登记初始知识点，创建后立刻进入课程覆盖选择器。
     */
    @Transactional
    public CourseRow create(CourseCreateCommand command, Long operatorId) {
        if (command == null) {
            throw new IllegalArgumentException("课程信息不能为空");
        }
        String code = trim(command.getCourseCode());
        if (code == null || !COURSE_CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException("课程号格式应为字母开头、2–32 位字母/数字/连字符，例如 SE401");
        }
        code = code.toUpperCase(Locale.ROOT);
        String name = trim(command.getCourseName());
        if (name == null) {
            throw new IllegalArgumentException("课程名称不能为空");
        }
        if (name.length() > 200) {
            throw new IllegalArgumentException("课程名称不能超过 200 个字符");
        }
        if (courseMapper.findByCode(code) != null) {
            throw new DuplicateCourseException("课程号已存在：" + code);
        }
        if (command.getCredit() != null
                && (command.getCredit().compareTo(BigDecimal.ZERO) < 0
                || command.getCredit().compareTo(MAX_CREDIT) > 0)) {
            throw new IllegalArgumentException("学分应在 0–99.9 之间");
        }
        if (command.getHours() != null && (command.getHours() < 0 || command.getHours() > MAX_HOURS)) {
            throw new IllegalArgumentException("学时应在 0–999 之间");
        }
        String description = trim(command.getDescription());
        if (description != null && description.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("课程简介不能超过 " + MAX_DESCRIPTION + " 个字符");
        }

        CourseRow course = new CourseRow();
        course.setCourseCode(code);
        course.setCourseName(name);
        course.setMajorCode("SOFTWARE_ENG");
        course.setCredit(command.getCredit());
        course.setHours(command.getHours());
        course.setDescription(description);
        course.setStatus("ACTIVE");
        try {
            courseMapper.insertCourse(course, operatorId);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateCourseException("课程号已存在：" + code);
        }

        Set<Long> kpIds = command.getKpIds() == null
                ? new LinkedHashSet<Long>()
                : new LinkedHashSet<Long>(command.getKpIds());
        for (Long kpId : kpIds) {
            if (kpId == null || courseMapper.findKp(kpId) == null) {
                throw new IllegalArgumentException("知识点不存在或已停用：" + kpId);
            }
        }
        for (Long kpId : kpIds) {
            courseMapper.insertCourseKp(course.getId(), kpId, "PARTIAL", operatorId);
        }
        return courseMapper.findCourse(course.getId());
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 已有课程补充知识点；重复提交幂等，不覆盖已有覆盖程度。
     */
    @Transactional
    public CourseCoverageView addKnowledgePoints(Long courseId, CourseKpAddCommand command, Long operatorId) {
        if (courseId == null) {
            throw new IllegalArgumentException("courseId 不能为空");
        }
        CourseRow course = courseMapper.findCourse(courseId);
        if (course == null) {
            throw new IllegalArgumentException("课程不存在：" + courseId);
        }
        if (!"ACTIVE".equals(course.getStatus())) {
            throw new IllegalArgumentException("课程已下线，不能补充知识点");
        }
        if (command == null || command.getKpIds() == null || command.getKpIds().isEmpty()) {
            throw new IllegalArgumentException("请选择要补充的知识点");
        }

        Set<Long> existing = new LinkedHashSet<>();
        for (CoveredKpRow row : courseMapper.findCoveredKps(courseId)) {
            existing.add(row.getKpId());
        }
        Set<Long> requested = new LinkedHashSet<>();
        for (Long kpId : command.getKpIds()) {
            if (kpId == null || courseMapper.findKp(kpId) == null) {
                throw new IllegalArgumentException("知识点不存在或已停用：" + kpId);
            }
            requested.add(kpId);
        }

        for (Long kpId : requested) {
            if (!existing.contains(kpId)) {
                courseMapper.insertCourseKpIfAbsent(courseId, kpId, "PARTIAL", operatorId);
            }
        }
        return coverage(courseId);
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
