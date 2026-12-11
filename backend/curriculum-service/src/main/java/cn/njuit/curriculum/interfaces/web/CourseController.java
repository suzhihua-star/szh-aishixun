package cn.njuit.curriculum.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.curriculum.application.curriculum.CourseCoverageView;
import cn.njuit.curriculum.application.curriculum.CourseCreateCommand;
import cn.njuit.curriculum.application.curriculum.CourseKpAddCommand;
import cn.njuit.curriculum.application.curriculum.CourseService;
import cn.njuit.curriculum.persistence.CourseRow;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程与覆盖查询接口（AC-17）。
 *
 * <p>实现来源：T055。
 */
@RestController
@RequestMapping("/api/v1/courses")
public class CourseController {

    private final CourseService courseService;
    private final cn.njuit.curriculum.persistence.CourseMapper courseMapper;

    public CourseController(CourseService courseService,
            cn.njuit.curriculum.persistence.CourseMapper courseMapper) {
        this.courseService = courseService;
        this.courseMapper = courseMapper;
    }

    @GetMapping
    public ApiResponse<List<CourseRow>> list() {
        return ApiResponse.ok(courseMapper.findAll());
    }

    @PostMapping
    public ApiResponse<CourseRow> create(@RequestBody CourseCreateCommand command,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        return ApiResponse.ok(courseService.create(command, userId));
    }

    @PostMapping("/{id}/kps")
    public ApiResponse<CourseCoverageView> addKnowledgePoints(@PathVariable Long id,
            @RequestBody CourseKpAddCommand command,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        return ApiResponse.ok(courseService.addKnowledgePoints(id, command, userId));
    }

    @GetMapping("/{id}/coverage")
    public ApiResponse<CourseCoverageView> coverage(@PathVariable Long id) {
        return ApiResponse.ok(courseService.coverage(id));
    }
}
