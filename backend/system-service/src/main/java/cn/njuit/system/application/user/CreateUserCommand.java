package cn.njuit.system.application.user;

import java.util.ArrayList;
import java.util.List;

/**
 * 新增账号入参（AC-28）。
 *
 * <p>只承载表单字段；账号格式、口令强度与角色有效性由 {@link UserAdminService} 校验。
 */
public class CreateUserCommand {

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
}
