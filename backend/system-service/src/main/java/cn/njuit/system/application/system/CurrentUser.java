package cn.njuit.system.application.system;

import java.util.Collections;
import java.util.List;

/**
 * 当前登录用户上下文（AC-21）。
 *
 * <p>实现来源：T042。
 */
public class CurrentUser {

    private final Long id;
    private final String username;
    private final List<String> roles;

    public CurrentUser(Long id, String username, List<String> roles) {
        this.id = id;
        this.username = username;
        this.roles = roles == null ? Collections.<String>emptyList() : roles;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public List<String> getRoles() {
        return roles;
    }

    /** 审计员角色只读，不允许任何写操作（三员分立）。 */
    public boolean isAuditor() {
        return roles.contains("AUDITOR");
    }

    /** 安全管理员：权限授予与复核，不参与业务数据维护。 */
    public boolean isSafetyAdmin() {
        return roles.contains("SAFETY_ADMIN");
    }

    /** 系统管理员。 */
    public boolean isSystemAdmin() {
        return roles.contains("SYSTEM_ADMIN");
    }
}
