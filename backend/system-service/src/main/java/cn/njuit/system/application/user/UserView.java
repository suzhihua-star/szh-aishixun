package cn.njuit.system.application.user;

import java.time.LocalDateTime;
import java.util.List;

/** 用户视图（用户与角色页，AC-21）。 */
public class UserView {

    private final long id;
    private final String username;
    private final String displayName;
    private final String status;
    private final List<String> roles;
    private final LocalDateTime lastLoginAt;

    public UserView(long id, String username, String displayName, String status,
            List<String> roles, LocalDateTime lastLoginAt) {
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.status = status;
        this.roles = roles;
        this.lastLoginAt = lastLoginAt;
    }

    public long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getStatus() {
        return status;
    }

    public List<String> getRoles() {
        return roles;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }
}
