package cn.njuit.system.application.system;

/**
 * 登录结果（AC-21）。
 *
 * <p>实现来源：T042。
 */
public class LoginResult {

    private final String token;
    private final Long userId;
    private final String username;
    private final String displayName;

    public LoginResult(String token, Long userId, String username, String displayName) {
        this.token = token;
        this.userId = userId;
        this.username = username;
        this.displayName = displayName;
    }

    public String getToken() {
        return token;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }
}
