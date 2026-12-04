package cn.njuit.system.application.user;

/** 角色视图（含权限数量，AC-21）。 */
public class RoleView {

    private final long id;
    private final String roleCode;
    private final String roleName;
    private final String roleType;
    private final String description;
    private final int permissionCount;

    public RoleView(long id, String roleCode, String roleName, String roleType,
            String description, int permissionCount) {
        this.id = id;
        this.roleCode = roleCode;
        this.roleName = roleName;
        this.roleType = roleType;
        this.description = description;
        this.permissionCount = permissionCount;
    }

    public long getId() {
        return id;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public String getRoleName() {
        return roleName;
    }

    public String getRoleType() {
        return roleType;
    }

    public String getDescription() {
        return description;
    }

    public int getPermissionCount() {
        return permissionCount;
    }
}
