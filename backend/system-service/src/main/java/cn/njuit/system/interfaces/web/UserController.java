package cn.njuit.system.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.system.application.user.RoleView;
import cn.njuit.system.application.user.UserAdminService;
import cn.njuit.system.application.user.UserView;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户与角色接口（AC-21）。
 *
 * <p>实现来源：T057。
 */
@RestController
@RequestMapping("/api/v1")
public class UserController {

    private final UserAdminService userService;

    public UserController(UserAdminService userService) {
        this.userService = userService;
    }

    @GetMapping("/users")
    public ApiResponse<List<UserView>> users() {
        return ApiResponse.ok(userService.listUsers());
    }

    @GetMapping("/roles")
    public ApiResponse<List<RoleView>> roles() {
        return ApiResponse.ok(userService.listRoles());
    }

    @PutMapping("/users/{id}/roles")
    public ApiResponse<UserView> updateRoles(@PathVariable Long id,
            @RequestBody RoleUpdateRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Name", required = false) String username) {
        return ApiResponse.ok(userService.updateRoles(id,
                request.getRoleCodes() == null ? new ArrayList<>() : request.getRoleCodes(),
                userId == null ? 0L : userId, username == null ? "user-" + userId : username));
    }

    /** 角色替换请求体。 */
    public static class RoleUpdateRequest {

        private List<String> roleCodes = new ArrayList<>();

        public List<String> getRoleCodes() {
            return roleCodes;
        }

        public void setRoleCodes(List<String> roleCodes) {
            this.roleCodes = roleCodes == null ? new ArrayList<>() : roleCodes;
        }
    }
}
