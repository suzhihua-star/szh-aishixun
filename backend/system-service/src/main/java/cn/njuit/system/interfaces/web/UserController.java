package cn.njuit.system.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.system.application.user.CreateUserCommand;
import cn.njuit.system.application.user.RoleView;
import cn.njuit.system.application.user.UserAdminService;
import cn.njuit.system.application.user.UserView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户与角色接口（AC-21、AC-28）。
 *
 * <p>实现来源：T057、T080。新增与停用账号仅系统管理员可执行，角色由网关注入的
 * X-User-Roles 判定（网关已剥离客户端伪造值）。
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

    @PostMapping("/users")
    public ApiResponse<UserView> createUser(@RequestBody CreateUserRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Name", required = false) String username,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        return ApiResponse.ok(userService.createUser(request.toCommand(),
                userId == null ? 0L : userId,
                username == null ? "unknown" : username,
                splitRoles(roles)));
    }

    @DeleteMapping("/users/{id}")
    public ApiResponse<UserView> deleteUser(@PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Name", required = false) String username,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        return ApiResponse.ok(userService.deleteUser(id,
                userId == null ? 0L : userId,
                username == null ? "unknown" : username,
                splitRoles(roles)));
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

    private static List<String> splitRoles(String roles) {
        if (roles == null || roles.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> codes = new ArrayList<>();
        for (String code : Arrays.asList(roles.split(","))) {
            if (!code.trim().isEmpty()) {
                codes.add(code.trim());
            }
        }
        return codes;
    }

    /** 新增账号请求体。 */
    public static class CreateUserRequest {

        private String username;
        private String displayName;
        private String password;
        private List<String> roleCodes = new ArrayList<>();

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public List<String> getRoleCodes() {
            return roleCodes;
        }

        public void setRoleCodes(List<String> roleCodes) {
            this.roleCodes = roleCodes == null ? new ArrayList<>() : roleCodes;
        }

        CreateUserCommand toCommand() {
            CreateUserCommand command = new CreateUserCommand();
            command.setUsername(username);
            command.setDisplayName(displayName);
            command.setPassword(password);
            command.setRoleCodes(roleCodes);
            return command;
        }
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
