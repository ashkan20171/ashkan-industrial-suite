package com.ashkan.industrial.security;

import com.ashkan.industrial.persistence.Database;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Central authentication service: BCrypt verification, lockout, sessions and audit. */
public final class AuthenticationService {
    public record AuthenticatedUser(long id, String username, String fullName, boolean superAdmin,
                                    Set<String> permissions, Long companyId, Long branchId, Long unitId,
                                    String sessionToken, Instant expiresAt) {}

    private static final int MAX_FAILED_ATTEMPTS = SecurityPolicy.MAX_FAILED_ATTEMPTS;
    private static final int LOCK_MINUTES = SecurityPolicy.LOCK_MINUTES;
    private static final int SESSION_HOURS = SecurityPolicy.SESSION_HOURS;

    public AuthenticatedUser authenticate(String username, String password) throws SQLException {
        String normalized = username == null ? "" : username.trim();
        if (normalized.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("نام کاربری و رمز عبور الزامی است");
        }
        try (Connection c = Database.open()) {
            c.setAutoCommit(false);
            try {
                UserRow user = findUser(c, normalized);
                if (user == null) {
                    recordAttempt(c, normalized, false, "کاربر نامعتبر");
                    securityEvent(c, normalized, "LOGIN_UNKNOWN_USER", "HIGH", false, "کاربر نامعتبر");
                    c.commit();
                    throw new SecurityException("نام کاربری یا رمز عبور نادرست است.");
                }
                if (!user.active) {
                    recordAttempt(c, normalized, false, "کاربر غیرفعال");
                    securityEvent(c, normalized, "LOGIN_DISABLED_USER", "HIGH", false, "حساب غیرفعال");
                    c.commit();
                    throw new SecurityException("این حساب کاربری غیرفعال است.");
                }
                if (user.lockedUntil != null && user.lockedUntil.isAfter(Instant.now())) {
                    recordAttempt(c, normalized, false, "حساب موقتاً قفل است");
                    securityEvent(c, normalized, "LOGIN_BLOCKED_LOCKED", "HIGH", false, "حساب قفل است");
                    c.commit();
                    throw new SecurityException("حساب کاربری به‌صورت موقت قفل است. چند دقیقه دیگر دوباره تلاش کنید.");
                }
                if (!BCrypt.checkpw(password, user.passwordHash)) {
                    int next = user.failedAttempts + 1;
                    if (next >= MAX_FAILED_ATTEMPTS) {
                        Instant until = Instant.now().plusSeconds(LOCK_MINUTES * 60L);
                        updateFailure(c, user.id, next, Timestamp.from(until));
                        recordAttempt(c, normalized, false, "رسیدن به حد مجاز تلاش ناموفق؛ قفل ۱۵ دقیقه‌ای");
                        AuditService.record(c, null, "LOGIN_LOCKED", "iam_users", user.id, "username=" + normalized);
                        securityEvent(c, normalized, "ACCOUNT_LOCKED", "CRITICAL", false, "قفل ۱۵ دقیقه‌ای پس از تلاش ناموفق");
                        c.commit();
                        throw new SecurityException("به‌دلیل چند تلاش ناموفق، حساب برای ۱۵ دقیقه قفل شد.");
                    }
                    updateFailure(c, user.id, next, null);
                    recordAttempt(c, normalized, false, "رمز عبور نادرست");
                    AuditService.record(c, null, "LOGIN_FAILED", "iam_users", user.id, "username=" + normalized);
                    securityEvent(c, normalized, "LOGIN_FAILED", "HIGH", false, "رمز عبور نادرست");
                    c.commit();
                    throw new SecurityException("نام کاربری یا رمز عبور نادرست است.");
                }

                updateSuccess(c, user.id);
                Set<String> permissions = permissions(c, user.id);
                ScopeRow scope = scope(c, user.id);
                boolean superAdmin = hasRole(c, user.id, "SUPER_ADMIN");
                Instant expires = Instant.now().plusSeconds(SESSION_HOURS * 3600L);
                String token = UUID.randomUUID().toString();
                try (PreparedStatement ps = c.prepareStatement("insert into iam_sessions(user_id,session_token,expires_at) values(?,?,?)")) {
                    ps.setLong(1, user.id); ps.setString(2, token); ps.setTimestamp(3, Timestamp.from(expires)); ps.executeUpdate();
                }
                recordAttempt(c, normalized, true, "ورود موفق");
                AuditService.record(c, null, "LOGIN_SUCCESS", "iam_users", user.id, "username=" + normalized);
                securityEvent(c, normalized, "LOGIN_SUCCESS", "INFO", true, "ورود موفق");
                c.commit();
                return new AuthenticatedUser(user.id, user.username, user.fullName, superAdmin,
                        permissions, scope.companyId, scope.branchId, scope.unitId, token, expires);
            } catch (SQLException | RuntimeException e) {
                try { c.rollback(); } catch (SQLException ignored) {}
                throw e;
            } finally { c.setAutoCommit(true); }
        }
    }

    public void logout(String token) throws SQLException {
        if (token == null || token.isBlank()) return;
        try (Connection c = Database.open()) {
            Long userId = null;
            try (PreparedStatement ps = c.prepareStatement("select user_id from iam_sessions where session_token=?")) {
                ps.setString(1, token);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) userId = rs.getLong(1); }
            }
            try (PreparedStatement ps = c.prepareStatement("update iam_sessions set revoked=1,last_seen_at=CURRENT_TIMESTAMP where session_token=?")) {
                ps.setString(1, token); ps.executeUpdate();
            }
            AuditService.record(c, null, "LOGOUT", "iam_sessions", userId, "session revoked");
            securityEvent(c, null, "LOGOUT", "INFO", true, "session revoked");
        }
    }

    public void revokeAllSessions(long userId) throws SQLException {
        try (Connection c = Database.open(); PreparedStatement ps = c.prepareStatement("update iam_sessions set revoked=1,last_seen_at=CURRENT_TIMESTAMP where user_id=? and revoked=0")) {
            ps.setLong(1, userId); ps.executeUpdate();
            AuditService.record(c, null, "SESSIONS_REVOKED", "iam_users", userId, "all active sessions revoked");
        }
    }

    public boolean isSessionValid(String token) throws SQLException {
        if (token == null || token.isBlank()) return false;
        try (Connection c = Database.open()) {
            long userId;
            try (PreparedStatement ps = c.prepareStatement("select user_id from iam_sessions where session_token=? and revoked=0 and expires_at>CURRENT_TIMESTAMP and last_seen_at >= datetime('now','-30 minutes')")) {
                ps.setString(1, token); try(ResultSet rs=ps.executeQuery()){if(!rs.next()) return false; userId=rs.getLong(1);}
            }
            try(PreparedStatement ps=c.prepareStatement("update iam_sessions set last_seen_at=CURRENT_TIMESTAMP where session_token=?")){ps.setString(1,token);ps.executeUpdate();}
            return userId>0;
        }
    }

    public int activeSessions(long userId) throws SQLException {
        try (Connection c = Database.open(); PreparedStatement ps = c.prepareStatement("select count(*) from iam_sessions where user_id=? and revoked=0 and expires_at>CURRENT_TIMESTAMP")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }

    private UserRow findUser(Connection c, String username) throws SQLException {
        String sql="select id,username,full_name,password_hash,active,failed_login_count,locked_until from iam_users where username=?";
        try (PreparedStatement ps=c.prepareStatement(sql)) { ps.setString(1,username); try(ResultSet rs=ps.executeQuery()) {
            if(!rs.next()) return null;
            Timestamp locked=rs.getTimestamp(7);
            return new UserRow(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5),rs.getInt(6),locked==null?null:locked.toInstant());
        }}
    }
    private void updateFailure(Connection c,long id,int count,Timestamp lockedUntil)throws SQLException{
        try(PreparedStatement ps=c.prepareStatement("update iam_users set failed_login_count=?,locked_until=? where id=?")){ps.setInt(1,count);if(lockedUntil==null)ps.setNull(2,Types.TIMESTAMP);else ps.setTimestamp(2,lockedUntil);ps.setLong(3,id);ps.executeUpdate();}
    }
    private void updateSuccess(Connection c,long id)throws SQLException{
        try(PreparedStatement ps=c.prepareStatement("update iam_users set failed_login_count=0,locked_until=NULL,last_login_at=CURRENT_TIMESTAMP where id=?")){ps.setLong(1,id);ps.executeUpdate();}
    }
    private void securityEvent(Connection c,String username,String type,String severity,boolean success,String details)throws SQLException{
        try(PreparedStatement ps=c.prepareStatement("insert into iam_security_events(username,event_type,severity,success,details) values(?,?,?,?,?)")){ps.setString(1,username);ps.setString(2,type);ps.setString(3,severity);ps.setInt(4,success?1:0);ps.setString(5,details);ps.executeUpdate();}
    }
    private void recordAttempt(Connection c,String username,boolean success,String details)throws SQLException{
        try(PreparedStatement ps=c.prepareStatement("insert into iam_login_attempts(username,success,details) values(?,?,?)")){ps.setString(1,username);ps.setInt(2,success?1:0);ps.setString(3,details);ps.executeUpdate();}
    }
    private boolean hasRole(Connection c,long userId,String role)throws SQLException{
        try(PreparedStatement ps=c.prepareStatement("select 1 from iam_user_roles ur join iam_roles r on r.id=ur.role_id where ur.user_id=? and r.name=? and r.active=1")){ps.setLong(1,userId);ps.setString(2,role);try(ResultSet rs=ps.executeQuery()){return rs.next();}}
    }
    private Set<String> permissions(Connection c,long userId)throws SQLException{
        Set<String> out=new HashSet<>();
        String sql="select distinct p.code from iam_user_roles ur join iam_roles r on r.id=ur.role_id join iam_role_permissions rp on rp.role_id=r.id join iam_permissions p on p.id=rp.permission_id where ur.user_id=? and r.active=1";
        try(PreparedStatement ps=c.prepareStatement(sql)){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(rs.getString(1));}}
        return Set.copyOf(out);
    }
    private ScopeRow scope(Connection c,long userId)throws SQLException{
        String sql="select company_id,branch_id,unit_id from iam_user_scope where user_id=?";
        try(PreparedStatement ps=c.prepareStatement(sql)){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){if(rs.next())return new ScopeRow((Long)rs.getObject(1),(Long)rs.getObject(2),(Long)rs.getObject(3));}}
        return new ScopeRow(null,null,null);
    }
    private record ScopeRow(Long companyId,Long branchId,Long unitId){}
    private record UserRow(long id,String username,String fullName,String passwordHash,boolean active,int failedAttempts,Instant lockedUntil){}
}
