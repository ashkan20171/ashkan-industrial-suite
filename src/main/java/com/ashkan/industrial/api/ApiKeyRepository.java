package com.ashkan.industrial.api;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.util.*;

/** Phase 76: persistent API credentials. Raw secrets are never stored. */
public final class ApiKeyRepository {
    public record Key(long id, String name, String prefix, String username, boolean active, String lastUsedAt, String createdAt) {}
    public record Principal(long keyId, long userId, String username, Set<String> permissions, boolean superAdmin, Long companyId, Long branchId, Long unitId) {
        public SecurityContext context(){return new SecurityContext(username,permissions,superAdmin,companyId,branchId,unitId,"api:"+keyId);}
    }
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SecurityContext admin;
    public ApiKeyRepository(SecurityContext admin){this.admin=admin;}
    private void requireManage(){if(admin!=null&&!admin.can("API_KEY_MANAGE"))throw new SecurityException("Permission denied: API_KEY_MANAGE");}
    public String create(String name) throws SQLException {
        requireManage();
        if(name==null||name.isBlank())throw new IllegalArgumentException("نام API Key الزامی است");
        byte[] bytes=new byte[32];RANDOM.nextBytes(bytes);String secret="ask_live_"+hex(bytes);String prefix=secret.substring(0,16);String hash=hash(secret);
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("insert into api_keys(name,key_prefix,key_hash,user_id,active) values(?,?,?,?,1)")){ps.setString(1,name.trim());ps.setString(2,prefix);ps.setString(3,hash);ps.setLong(4,userId());ps.executeUpdate();}
        return secret;
    }
    public List<Key> list() throws SQLException {
        requireManage(); List<Key> out=new ArrayList<>();
        String sql="select k.id,k.name,k.key_prefix,u.username,k.active,k.last_used_at,k.created_at from api_keys k join iam_users u on u.id=k.user_id order by k.id desc";
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql);ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Key(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getBoolean(5),rs.getString(6),rs.getString(7)));}return out;
    }
    public void revoke(long id) throws SQLException {requireManage();try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("update api_keys set active=0 where id=?")){ps.setLong(1,id);ps.executeUpdate();}}
    public Principal authenticate(String secret) throws SQLException {
        if(secret==null||secret.isBlank())return null;String hash=hash(secret);
        try(Connection c=Database.open()){
            long keyId,userId;String username;
            try(PreparedStatement ps=c.prepareStatement("select k.id,u.id,u.username from api_keys k join iam_users u on u.id=k.user_id where k.key_hash=? and k.active=1 and u.active=1")){ps.setString(1,hash);try(ResultSet rs=ps.executeQuery()){if(!rs.next())return null;keyId=rs.getLong(1);userId=rs.getLong(2);username=rs.getString(3);}}
            try(PreparedStatement ps=c.prepareStatement("update api_keys set last_used_at=CURRENT_TIMESTAMP where id=?")){ps.setLong(1,keyId);ps.executeUpdate();}
            Set<String> perms=new HashSet<>();
            try(PreparedStatement ps=c.prepareStatement("select distinct p.code from iam_user_roles ur join iam_roles r on r.id=ur.role_id join iam_role_permissions rp on rp.role_id=r.id join iam_permissions p on p.id=rp.permission_id where ur.user_id=? and r.active=1")){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){while(rs.next())perms.add(rs.getString(1));}}
            boolean superAdmin=false;try(PreparedStatement ps=c.prepareStatement("select 1 from iam_user_roles ur join iam_roles r on r.id=ur.role_id where ur.user_id=? and r.name='SUPER_ADMIN' and r.active=1")){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){superAdmin=rs.next();}}
            Long company=null,branch=null,unit=null;try(PreparedStatement ps=c.prepareStatement("select company_id,branch_id,unit_id from iam_user_scope where user_id=?")){ps.setLong(1,userId);try(ResultSet rs=ps.executeQuery()){if(rs.next()){company=(Long)rs.getObject(1);branch=(Long)rs.getObject(2);unit=(Long)rs.getObject(3);}}}
            return new Principal(keyId,userId,username,Set.copyOf(perms),superAdmin,company,branch,unit);
        }
    }
    private long userId() throws SQLException {if(admin==null)throw new SecurityException("No security context");try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select id from iam_users where username=?")){ps.setString(1,admin.username());try(ResultSet rs=ps.executeQuery()){if(rs.next())return rs.getLong(1);throw new SQLException("Current user not found");}}}
    private static String hash(String value){try{MessageDigest md=MessageDigest.getInstance("SHA-256");return hex(md.digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder(b.length*2);for(byte x:b)s.append(String.format("%02x",x));return s.toString();}
}
