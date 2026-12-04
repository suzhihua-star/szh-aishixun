package cn.njuit.system.application.user;

import cn.njuit.system.application.audit.AuditService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户与角色维护（AC-21）。
 *
 * <p>角色只能从既有角色集中选择；变更写审计（PERM_GRANT），并清空该用户的权限缓存由调用方负责。
 */
@Service
public class UserAdminService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public UserAdminService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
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

    /** 替换用户角色集合；空集合表示收回全部角色。 */
    @Transactional
    public UserView updateRoles(long userId, List<String> roleCodes, long operatorId,
            String operatorName) {
        Map<String, Object> user = jdbc.query("SELECT id, username FROM sys_user WHERE id = ?",
                rs -> rs.next() ? map(rs) : null, userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在：" + userId);
        }
        List<String> codes = roleCodes == null ? Collections.emptyList() : roleCodes;
        List<Long> roleIds = new ArrayList<>();
        for (String code : codes) {
            List<Long> ids = jdbc.queryForList("SELECT id FROM sys_role WHERE role_code = ?", Long.class, code);
            if (ids.isEmpty()) {
                throw new IllegalArgumentException("角色不存在：" + code);
            }
            roleIds.add(ids.get(0));
        }

        jdbc.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        for (Long roleId : roleIds) {
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id, granted_by) VALUES (?, ?, ?)",
                    userId, roleId, operatorId);
        }
        audit.record("PERM_GRANT", "SUCCESS", operatorId, operatorName, "USER", String.valueOf(userId),
                "{\"roleCodes\":\"" + String.join(",", codes) + "\"}");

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

    private static List<String> splitRoles(String joined) {
        if (joined == null || joined.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(Arrays.asList(joined.split(",")));
    }

    private static Map<String, Object> map(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        row.put("username", rs.getString("username"));
        return row;
    }
}
