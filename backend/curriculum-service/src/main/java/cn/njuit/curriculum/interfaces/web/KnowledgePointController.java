package cn.njuit.curriculum.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.curriculum.application.curriculum.CreateKnowledgePointCommand;
import cn.njuit.curriculum.application.curriculum.KnowledgePointService;
import cn.njuit.curriculum.application.curriculum.KnowledgePointView;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识点目录接口（AC-29）。
 *
 * <p>读对所有登录角色开放；写仅限系统管理员、专业负责人与教师，角色由网关透传。
 */
@RestController
@RequestMapping("/api/v1/knowledge-points")
public class KnowledgePointController {

    private static final String[] MAINTAINER_ROLES = {"SYSTEM_ADMIN", "MAJOR_LEAD", "TEACHER"};

    private final KnowledgePointService service;

    public KnowledgePointController(KnowledgePointService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<KnowledgePointView>> list(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return ApiResponse.ok(service.list(keyword));
    }

    @PostMapping
    public ApiResponse<KnowledgePointView> create(@RequestBody CreateKnowledgePointCommand command,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        RoleGuard.requireAny(roles, "仅系统管理员、专业负责人或教师可新增知识点", MAINTAINER_ROLES);
        return ApiResponse.ok(service.create(command));
    }
}
