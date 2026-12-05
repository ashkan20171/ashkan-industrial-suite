package com.ashkan.industrial.security;

import com.ashkan.industrial.persistence.Database;
import org.mindrot.jbcrypt.BCrypt;
import java.sql.*;
import java.util.*;

/** Phase 75: security dashboard, password management and MFA enrollment foundation. */
public final class SecurityRepository {
    public record Metrics(long failed24h, long lockedUsers, long activeSessions, long criticalEvents24h, long mfaEnabledUsers) {}
    public record Event(long id, String username, String type, String severity, boolean success, String details, String createdAt) {}

    public Metrics metrics() throws SQLException {
        try (Connection c=Database.open()) {
            long failed=count(c,"select count(*) from iam_security_events where success=0 and created_at >= datetime('now','-1 day')");
            long locked=count(c,"select count(*) from iam_users where locked_until>CURRENT_TIMESTAMP");
            long sessions=count(c,"select count(*) from iam_sessions where revoked=0 and expires_at>CURRENT_TIMESTAMP and last_seen_at >= datetime('now','-30 minutes')");
            long critical=count(c,"select count(*) from iam_security_events where severity='CRITICAL' and created_at >= datetime('now','-1 day')");
            long mfa=count(c,"select count(*) from iam_mfa_settings where enabled=1");
            return new Metrics(failed,locked,sessions,critical,mfa);
        }
    }
    public List<Event> events(int limit) throws SQLException {
        List<Event> out=new ArrayList<>();
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select id,coalesce(username,''),event_type,severity,success,coalesce(details,''),created_at from iam_security_events order by id desc limit ?")){
            ps.setInt(1,Math.max(1,Math.min(limit,500)));
            try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Event(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5),rs.getString(6),rs.getString(7)));}
        } return out;
    }
    public void changePassword(long userId,String current,String next) throws SQLException {
        SecurityPolicy.validatePassword(next);
        if(Objects.equals(current,next)) throw new IllegalArgumentException("رمز جدید باید با رمز قبلی متفاوت باشد");
        try(Connection c=Database.open()){
            String hash;
            try(PreparedStatement ps=c.prepareStatement("select password_hash from iam_users where id=?")){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){if(!rs.next())throw new SecurityException("کاربر یافت نشد");hash=rs.getString(1);}}
            if(!BCrypt.checkpw(current,hash)) throw new SecurityException("رمز فعلی نادرست است");
            try(PreparedStatement ps=c.prepareStatement("update iam_users set password_hash=?,password_changed_at=CURRENT_TIMESTAMP,failed_login_count=0,locked_until=NULL where id=?")){ps.setString(1,BCrypt.hashpw(next,BCrypt.gensalt(12)));ps.setLong(2,userId);ps.executeUpdate();}
            try(PreparedStatement ps=c.prepareStatement("insert into iam_security_events(username,event_type,severity,success,details) select username,'PASSWORD_CHANGED','INFO',1,'کاربر رمز عبور خود را تغییر داد' from iam_users where id=?")){ps.setLong(1,userId);ps.executeUpdate();}
        }
    }
    public void setMfaEnabled(long userId, boolean enabled) throws SQLException {
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("insert into iam_mfa_settings(user_id,enabled,enrolled_at) values(?,?,case when ?=1 then CURRENT_TIMESTAMP else NULL end) on conflict(user_id) do update set enabled=excluded.enabled,enrolled_at=case when excluded.enabled=1 then coalesce(iam_mfa_settings.enrolled_at,CURRENT_TIMESTAMP) else NULL end")){ps.setLong(1,userId);ps.setInt(2,enabled?1:0);ps.setInt(3,enabled?1:0);ps.executeUpdate();}
    }
    public boolean mfaEnabled(long userId) throws SQLException {try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select enabled from iam_mfa_settings where user_id=?")){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){return rs.next()&&rs.getInt(1)==1;}}}
    private long count(Connection c,String sql)throws SQLException{try(Statement s=c.createStatement();ResultSet rs=s.executeQuery(sql)){rs.next();return rs.getLong(1);}}
}
