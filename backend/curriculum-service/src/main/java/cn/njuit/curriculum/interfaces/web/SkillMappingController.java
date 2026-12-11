package cn.njuit.curriculum.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.curriculum.application.curriculum.KnowledgePointService;
import cn.njuit.curriculum.application.curriculum.SkillMappingCommand;
import cn.njuit.curriculum.application.curriculum.SkillMappingView;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 技能—知识点映射接口（AC-29）。
 *
 * <p>新增知识点时可直接带初始技能；建立后的映射也可在知识点目录页单独增删。
 * 删除按「技能 + 知识点」幂等处理，不物理删除知识点本身。
 */
@RestController
@RequestMapping("/api/v1/mappings")
public class SkillMappingController {

    private static final String[] MAINTAINER_ROLES = {"SYSTEM_ADMIN", "MAJOR_LEAD", "TEACHER"};

    private final KnowledgePointService service;

    public SkillMappingController(KnowledgePointService service) {
        this.service = service;
    }

    @PostMapping("/skill-kp")
    public ApiResponse<SkillMappingView> add(@RequestBody SkillMappingCommand command,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        RoleGuard.requireAny(roles, "仅系统管理员、专业负责人或教师可维护技能映射", MAINTAINER_ROLES);
        return ApiResponse.ok(service.addSkillMapping(command));
    }

    @DeleteMapping("/skill-kp")
    public ResponseEntity<Void> remove(@RequestParam(value = "skillId", required = false) Long skillId,
            @RequestParam(value = "kpId", required = false) Long kpId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        RoleGuard.requireAny(roles, "仅系统管理员、专业负责人或教师可维护技能映射", MAINTAINER_ROLES);
        service.removeSkillMapping(skillId, kpId);
        return ResponseEntity.noContent().build();
    }
}
