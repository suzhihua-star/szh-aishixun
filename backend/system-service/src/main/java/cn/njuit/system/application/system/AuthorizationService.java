package cn.njuit.system.application.system;

import cn.njuit.system.application.audit.AuditService;
import cn.njuit.system.security.PermissionCache;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * 方法级鉴权（AC-21）。
 *
 * <p>实现来源：T042。权限来源 sys_role_permission；拒绝时写审计（result=DENIED）再抛 403。
 * 三员分立在鉴权层显式表达：审计员任何写权限都被拒绝，即便误配了写权限。
 */
@Service
public class AuthorizationService {

    private final JdbcTemplate jdbc;
    private final PermissionCache cache;
    private final AuditService auditService;

    public AuthorizationService(JdbcTemplate jdbc, PermissionCache cache, AuditService auditService) {
        this.jdbc = jdbc;
        this.cache = cache;
        this.auditService = auditService;
    }

    /** 校验权限，失败抛 AccessDeniedException（由处理器转 403）并留痕。 */
    public void require(long userId, String permissionCode, String objectType, String objectId) {
        PermissionCache.Entry entry = cache.get(userId, () -> load(userId));
        boolean allowed = entry.getPermissions().contains(permissionCode);
        if (allowed && isAuditorWrite(entry, permissionCode)) {
            allowed = false;
        }
        if (!allowed) {
            auditService.recordDenied(userId, lookupUsername(userId), permissionCode, objectType, objectId);
            throw new AccessDeniedException("FORBIDDEN：缺少权限 " + permissionCode);
        }
    }

    /** 当前用户权限集合（缓存）。 */
    public List<String> permissions(long userId) {
        return cache.get(userId, () -> load(userId)).getPermissions();
    }

    public List<String> roles(long userId) {
        return cache.get(userId, () -> load(userId)).getRoles();
    }

    private boolean isAuditorWrite(PermissionCache.Entry entry, String permissionCode) {
        // 审计员只读：VIEW / EXPORT 放行，其余动作一律拒绝（AC-20、AC-22）。
        // 权限码是种子数据里的小写 module_action（如 audit_view、audit_export），
        // 早期实现按大写后缀判断，导致审计员连 audit_view 都被当成写权限拒绝。
        if (!entry.getRoles().contains("AUDITOR")) {
            return false;
        }
        String code = permissionCode == null ? "" : permissionCode.toUpperCase(Locale.ROOT);
        return !(code.endsWith("_VIEW") || code.endsWith("_EXPORT"));
    }

    private PermissionCache.Entry load(long userId) {
        List<String> roles = jdbc.queryForList(
                "SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id"
                        + " WHERE ur.user_id = ? AND ur.status = 'ACTIVE'", String.class, userId);
        List<String> perms = new ArrayList<>();
        if (!roles.isEmpty()) {
            perms.addAll(jdbc.queryForList(
                    "SELECT DISTINCT p.perm_code FROM sys_user_role ur"
                            + " JOIN sys_role_permission rp ON rp.role_id = ur.role_id"
                            + " JOIN sys_permission p ON p.id = rp.perm_id"
                            + " WHERE ur.user_id = ? AND ur.status = 'ACTIVE'", String.class, userId));
        }
        Collections.sort(perms);
        return new PermissionCache.Entry(roles, perms, java.time.Instant.now());
    }

    private String lookupUsername(long userId) {
        List<String> names = jdbc.queryForList("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return names.isEmpty() ? null : names.get(0);
    }
}
