package cn.njuit.system.application.user;

import cn.njuit.system.application.audit.AuditService;
import cn.njuit.system.security.PermissionCache;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户与角色维护（AC-21、AC-28）。
 *
 * <p>账号新增与停用仅系统管理员可执行；停用为逻辑删除（保留审计与授权历史），
 * 角色变更与账号变更都写审计并清理权限缓存。角色只能从既有角色集中选择。
 */
@Service
public class UserAdminService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{3,64}$");
    private static final int PASSWORD_MIN = 8;
    private static final int PASSWORD_MAX = 64;

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final PermissionCache permissionCache;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public UserAdminService(JdbcTemplate jdbc, AuditService audit, PermissionCache permissionCache) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.permissionCache = permissionCache;
    }

    public List<UserView> listUsers() {
        return jdbc.query(
                "SELECT u.id, u.username, u.display_name, u.status, u.last_login_at,"
                        + " GROUP_CONCAT(r.role_code ORDER BY r.role_code) AS roles"
                        + " FROM sys_user u LEFT JOIN sys_user_role ur ON ur.user_id = u.id AND ur.status = 'ACTIVE'"
                        + " LEFT JOIN sys_role r ON r.id = ur.role_id"
                        + " GROUP BY u.id, u.username, u.display_name, u.status, u.last_login_at"
                        + " ORDER BY u.id",
                (rs, rowNum) -> new UserView(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        rs.getString("status"),
                        splitRoles(rs.getString("roles")),
                        rs.getTimestamp("last_login_at") == null
                                ? null : rs.getTimestamp("last_login_at").toLocalDateTime()));
    }

    public List<RoleView> listRoles() {
        return jdbc.query(
                "SELECT r.id, r.role_code, r.role_name, r.role_type, r.description,"
                        + " (SELECT COUNT(*) FROM sys_role_permission rp WHERE rp.role_id = r.id) AS perm_count"
                        + " FROM sys_role r ORDER BY r.id",
                (rs, rowNum) -> new RoleView(
                        rs.getLong("id"), rs.getString("role_code"), rs.getString("role_name"),
                        rs.getString("role_type"), rs.getString("description"),
                        rs.getInt("perm_count")));
    }

    /**
     * 新增账号：口令以 BCrypt 入库，角色一次授予，操作写审计（AC-28）。
     *
     * <p>账号重复返回 409 DUPLICATE；角色为空或不存在、口令不合规返回 400。
     */
    @Transactional
    public UserView createUser(CreateUserCommand command, long operatorId, String operatorName,
            List<String> operatorRoles) {
        requireSystemAdmin(operatorId, operatorRoles);
        String username = command.getUsername() == null ? "" : command.getUsername().trim();
        String displayName = command.getDisplayName() == null ? "" : command.getDisplayName().trim();
        String password = command.getPassword() == null ? "" : command.getPassword();
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new IllegalArgumentException("账号需为 3–64 位字母、数字或 . _ -");
        }
        if (displayName.isEmpty() || displayName.length() > 64) {
            throw new IllegalArgumentException("姓名不能为空且不超过 64 字");
        }
        if (password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX) {
            throw new IllegalArgumentException("初始口令需为 8–64 位");
        }
        List<String> codes = command.getRoleCodes() == null
                ? Collections.<String>emptyList() : command.getRoleCodes();
        if (codes.isEmpty()) {
            throw new IllegalArgumentException("至少分配一个角色");
        }
        List<Long> roleIds = resolveRoleIds(codes);
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username);
        if (exists != null && exists > 0) {
            throw new DuplicateKeyException("账号已存在：" + username);
        }
        try {
            jdbc.update("INSERT INTO sys_user (username, display_name, password_hash, status)"
                    + " VALUES (?, ?, ?, 'ACTIVE')", username, displayName, encoder.encode(password));
        } catch (DuplicateKeyException ex) {
            // 并发创建时唯一键兜底，仍按「账号重复」返回
            throw new DuplicateKeyException("账号已存在：" + username);
        }
        Long userId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        for (Long roleId : roleIds) {
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id, granted_by) VALUES (?, ?, ?)",
                    userId, roleId, operatorId);
        }
        audit.record("PERM_GRANT", "SUCCESS", operatorId, operatorName, "USER", String.valueOf(userId),
                "{\"action\":\"CREATE_USER\",\"username\":\"" + username + "\",\"roleCodes\":\""
                        + String.join(",", codes) + "\"}");
        permissionCache.evict(userId);
        return loadUser(userId);
    }

    /**
     * 停用账号：逻辑删除，角色置 REVOKED，保留授权与审计历史（AC-28）。
     *
     * <p>不能停用当前登录账号；不能停用最后一个可用的系统管理员。
     * 重复停用视为幂等成功，不重复写审计。
     */
    @Transactional
    public UserView deleteUser(long userId, long operatorId, String operatorName,
            List<String> operatorRoles) {
        requireSystemAdmin(operatorId, operatorRoles);
        if (userId == operatorId) {
            throw new IllegalStateException("不能停用当前登录账号");
        }
        Map<String, Object> user = findUser(userId);
        if (user == null) {
            throw new NoSuchElementException("用户不存在：" + userId);
        }
        if ("DISABLED".equals(user.get("status"))) {
            return loadUser(userId);
        }
        if (hasRole(userId, "SYSTEM_ADMIN") && countActiveSystemAdmins(userId) == 0) {
            throw new IllegalStateException("系统至少保留一个可用的系统管理员");
        }
        jdbc.update("UPDATE sys_user SET status = 'DISABLED' WHERE id = ?", userId);
        jdbc.update("UPDATE sys_user_role SET status = 'REVOKED' WHERE user_id = ? AND status = 'ACTIVE'",
                userId);
        audit.record("PERM_REVOKE", "SUCCESS", operatorId, operatorName, "USER", String.valueOf(userId),
                "{\"action\":\"DELETE_USER\",\"username\":\"" + user.get("username") + "\"}");
        permissionCache.evict(userId);
        return loadUser(userId);
    }

    /** 替换用户角色集合；空集合表示收回全部角色。 */
    @Transactional
    public UserView updateRoles(long userId, List<String> roleCodes, long operatorId,
            String operatorName) {
        Map<String, Object> user = findUser(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在：" + userId);
        }
        List<String> codes = roleCodes == null ? Collections.<String>emptyList() : roleCodes;
        List<Long> roleIds = resolveRoleIds(codes);

        jdbc.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        for (Long roleId : roleIds) {
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id, granted_by) VALUES (?, ?, ?)",
                    userId, roleId, operatorId);
        }
        audit.record("PERM_GRANT", "SUCCESS", operatorId, operatorName, "USER", String.valueOf(userId),
                "{\"roleCodes\":\"" + String.join(",", codes) + "\"}");
        permissionCache.evict(userId);

        return loadUser(userId);
    }

    private UserView loadUser(long userId) {
        return jdbc.query(
                "SELECT u.id, u.username, u.display_name, u.status, u.last_login_at,"
                        + " GROUP_CONCAT(r.role_code ORDER BY r.role_code) AS roles"
                        + " FROM sys_user u LEFT JOIN sys_user_role ur ON ur.user_id = u.id AND ur.status = 'ACTIVE'"
                        + " LEFT JOIN sys_role r ON r.id = ur.role_id"
                        + " WHERE u.id = ? GROUP BY u.id, u.username, u.display_name, u.status, u.last_login_at",
                rs -> rs.next() ? new UserView(rs.getLong("id"), rs.getString("username"),
                        rs.getString("display_name"), rs.getString("status"),
                        splitRoles(rs.getString("roles")),
                        rs.getTimestamp("last_login_at") == null
                                ? null : rs.getTimestamp("last_login_at").toLocalDateTime()) : null,
                userId);
    }

    private List<Long> resolveRoleIds(List<String> codes) {
        List<Long> roleIds = new ArrayList<>();
        for (String code : codes) {
            List<Long> ids = jdbc.queryForList("SELECT id FROM sys_role WHERE role_code = ?", Long.class, code);
            if (ids.isEmpty()) {
                throw new IllegalArgumentException("角色不存在：" + code);
            }
            roleIds.add(ids.get(0));
        }
        return roleIds;
    }

    private Map<String, Object> findUser(long userId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, username, status FROM sys_user WHERE id = ?", userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean hasRole(long userId, String roleCode) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id"
                        + " WHERE ur.user_id = ? AND ur.status = 'ACTIVE' AND r.role_code = ?",
                Integer.class, userId, roleCode);
        return count != null && count > 0;
    }

    private int countActiveSystemAdmins(long excludingUserId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT u.id) FROM sys_user u"
                        + " JOIN sys_user_role ur ON ur.user_id = u.id AND ur.status = 'ACTIVE'"
                        + " JOIN sys_role r ON r.id = ur.role_id AND r.role_code = 'SYSTEM_ADMIN'"
                        + " WHERE u.status = 'ACTIVE' AND u.id <> ?",
                Integer.class, excludingUserId);
        return count == null ? 0 : count;
    }

    private void requireSystemAdmin(long operatorId, List<String> operatorRoles) {
        if (operatorId <= 0 || operatorRoles == null || !operatorRoles.contains("SYSTEM_ADMIN")) {
            throw new AccessDeniedException("FORBIDDEN：仅系统管理员可新增或停用账号");
        }
    }

    private static List<String> splitRoles(String joined) {
        if (joined == null || joined.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(Arrays.asList(joined.split(",")));
    }
}
