package com.ashkan.industrial.security;

import com.ashkan.industrial.persistence.Database;
import java.net.InetAddress;
import java.sql.*;
import java.util.UUID;

/** Central audit writer. Audit rows are append-only and carry security scope/session metadata. */
public final class AuditService {
    private AuditService() {}

    public static void record(Connection c, SecurityContext ctx, String action, String entity, Long entityId, String details) throws SQLException {
        record(c, ctx, action, entity, entityId, details, null, null, null);
    }

    public static void recordChange(Connection c, SecurityContext ctx, String action, String entity, Long entityId, String reason, String beforeJson, String afterJson) throws SQLException {
        record(c, ctx, action, entity, entityId, reason, beforeJson, afterJson, reason);
    }

    public static void record(Connection c, SecurityContext ctx, String action, String entity, Long entityId, String details, String beforeJson, String afterJson, String reason) throws SQLException {
        SecurityContext current = ctx != null ? ctx : SecurityContext.get();
        String workstation = workstation();
        String requestId = UUID.randomUUID().toString();
        String sql = "insert into app_audit(actor,action,entity,entity_id,details,scope_company_id,scope_branch_id,scope_unit_id,session_token,workstation,before_json,after_json,request_id,reason) values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps=c.prepareStatement(sql)) {
            ps.setString(1, current==null ? actorFromDetails(details) : current.username());
            ps.setString(2, action); ps.setString(3, entity);
            if(entityId==null) ps.setNull(4, Types.BIGINT); else ps.setLong(4, entityId);
            ps.setString(5, details);
            setLong(ps,6,current==null?null:current.companyId()); setLong(ps,7,current==null?null:current.branchId()); setLong(ps,8,current==null?null:current.unitId());
            ps.setString(9, current==null?null:current.sessionToken()); ps.setString(10, workstation);
            ps.setString(11,beforeJson); ps.setString(12,afterJson); ps.setString(13,requestId); ps.setString(14,reason);
            ps.executeUpdate();
        }
    }

    private static String actorFromDetails(String details){ if(details!=null){int i=details.indexOf("username="); if(i>=0){String v=details.substring(i+9);int end=v.indexOf(',');return end>0?v.substring(0,end):v;}} return "SYSTEM"; }
    private static void setLong(PreparedStatement ps,int index,Long value)throws SQLException{ if(value==null) ps.setNull(index,Types.BIGINT); else ps.setLong(index,value); }
    private static String workstation(){ try{return InetAddress.getLocalHost().getHostName();}catch(Exception e){return "UNKNOWN";} }
}
