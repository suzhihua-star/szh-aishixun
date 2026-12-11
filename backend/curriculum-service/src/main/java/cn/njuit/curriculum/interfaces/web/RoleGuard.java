package cn.njuit.curriculum.interfaces.web;

/**
 * 知识点维护的角色门（AC-29）。
 *
 * <p>网关把 JWT 中的角色以逗号串透传到 X-User-Roles；这里只做「是否具备任一允许角色」
 * 的判断，细粒度权限码仍归 system-service 管，避免 curriculum 反向依赖 system。
 */
public final class RoleGuard {

    private RoleGuard() {
    }

    public static boolean hasAny(String roles, String... allowed) {
        if (roles == null) {
            return false;
        }
        String[] parts = roles.split(",");
        for (String part : parts) {
            String role = part.trim();
            if (role.isEmpty()) {
                continue;
            }
            for (String allow : allowed) {
                if (allow.equals(role)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void requireAny(String roles, String message, String... allowed) {
        if (!hasAny(roles, allowed)) {
            throw new RoleDeniedException(message);
        }
    }
}
