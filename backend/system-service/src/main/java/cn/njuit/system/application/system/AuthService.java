package cn.njuit.system.application.system;

import cn.njuit.system.application.audit.AuditService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 登录、JWT 签发与校验（AC-21）。
 *
 * <p>实现来源：T042。口令支持 BCrypt（$2a$/$2b$）与种子数据用的 {plain} 标记；
 * 登录成功/失败均写审计；token 8 小时有效，claims 带 roles 供 gateway 与各服务鉴权。
 */
@Service
public class AuthService {

    private static final long TOKEN_TTL_MILLIS = 8L * 60 * 60 * 1000;

    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final byte[] secret;

    public AuthService(JdbcTemplate jdbc, AuditService auditService,
            @Value("${app.jwt.secret:dev-only-secret-key-please-change-0123456789}") String secret) {
        this.jdbc = jdbc;
        this.auditService = auditService;
        this.secret = normalize(secret).getBytes(StandardCharsets.UTF_8);
    }

    public LoginResult login(String username, String rawPassword) {
        return login(username, rawPassword, null);
    }

    /** 带客户端 IP 的登录：IP 写入审计明细（AC-22 报表需要）。 */
    public LoginResult login(String username, String rawPassword, String clientIp) {
        String detail = "{\"ip\":\"" + (clientIp == null ? "" : clientIp) + "\"}";
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, username, display_name, password_hash, status FROM sys_user WHERE username = ?",
                username);
        if (rows.isEmpty() || !"ACTIVE".equals(rows.get(0).get("status"))) {
            auditService.record("LOGIN_FAIL", "DENIED", null, username, "USER", username, detail);
            throw new IllegalArgumentException("用户名或口令错误");
        }
        Map<String, Object> user = rows.get(0);
        long userId = ((Number) user.get("id")).longValue();
        if (!matches(rawPassword, String.valueOf(user.get("password_hash")))) {
            auditService.record("LOGIN_FAIL", "DENIED", userId, username, "USER", username, detail);
            throw new IllegalArgumentException("用户名或口令错误");
        }

        List<String> roles = jdbc.queryForList(
                "SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id"
                        + " WHERE ur.user_id = ? AND ur.status = 'ACTIVE'", String.class, userId);
        String token = Jwts.builder()
                .setSubject(String.valueOf(userId))
                .claim("username", username)
                .claim("roles", roles)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + TOKEN_TTL_MILLIS))
                .signWith(Keys.hmacShaKeyFor(secret), SignatureAlgorithm.HS256)
                .compact();
        jdbc.update("UPDATE sys_user SET last_login_at = CURRENT_TIMESTAMP(3), failed_login_count = 0 WHERE id = ?",
                userId);
        auditService.record("LOGIN", "SUCCESS", userId, username, "USER", username, detail);
        return new LoginResult(token, userId, username, String.valueOf(user.get("display_name")));
    }

    public CurrentUser verify(String token) {
        Claims claims;
        try {
            claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(secret)).build()
                    .parseClaimsJws(token).getBody();
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("令牌无效或已过期");
        }
        Long userId = Long.valueOf(claims.getSubject());
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) claims.get("roles");
        return new CurrentUser(userId, String.valueOf(claims.get("username")), roles);
    }

    private boolean matches(String raw, String stored) {
        if (stored == null) {
            return false;
        }
        if (stored.startsWith("$2a$") || stored.startsWith("$2b$")) {
            return encoder.matches(raw, stored);
        }
        String plain = stored.startsWith("{plain}") ? stored.substring(7) : stored;
        return MessageDigest.isEqual(plain.getBytes(StandardCharsets.UTF_8),
                (raw == null ? "" : raw).getBytes(StandardCharsets.UTF_8));
    }

    private static String normalize(String secret) {
        if (secret.length() >= 32) {
            return secret;
        }
        StringBuilder builder = new StringBuilder(secret);
        while (builder.length() < 32) {
            builder.append("0");
        }
        return builder.toString();
    }
}
