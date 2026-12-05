package com.ashkan.industrial.event;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/** Durable integration-event log / outbox. Events are append-only and retryable. */
public final class IntegrationRepository {
    public record Row(long id,String eventType,String entity,Long entityId,String actor,String occurredAt,String status,int attempts,String lastError,String processedAt,Long companyId,Long branchId,Long unitId,String correlationId) {}
    private final SecurityContext security;
    public IntegrationRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(security!=null&&!security.can(p))throw new SecurityException("Permission denied: "+p);}

    public long append(DomainEvent event) throws SQLException {
        String sql="insert into integration_events(event_type,entity,entity_id,actor,occurred_at,status,attempts,company_id,branch_id,unit_id,correlation_id) values(?,?,?,?,?,'PENDING',0,?,?,?,?,?)";
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS)){
            ps.setString(1,event.type());ps.setString(2,event.entity());
            if(event.entityId()==null)ps.setNull(3,Types.BIGINT);else ps.setLong(3,event.entityId());
            ps.setString(4,event.actor());ps.setString(5,event.occurredAt().toString());
            if(security==null||security.companyId()==null)ps.setNull(6,Types.BIGINT);else ps.setLong(6,security.companyId());
            if(security==null||security.branchId()==null)ps.setNull(7,Types.BIGINT);else ps.setLong(7,security.branchId());
            if(security==null||security.unitId()==null)ps.setNull(8,Types.BIGINT);else ps.setLong(8,security.unitId());
            ps.setString(9,UUID.randomUUID().toString());ps.executeUpdate();
            try(ResultSet rs=ps.getGeneratedKeys()){if(rs.next())return rs.getLong(1);} return -1;
        }
    }

    public List<Row> list(String status,int limit) throws SQLException {
        require("INTEGRATION_VIEW");
        StringBuilder q=new StringBuilder("select id,event_type,entity,entity_id,actor,occurred_at,status,attempts,coalesce(last_error,''),processed_at,company_id,branch_id,unit_id,correlation_id from integration_events where 1=1");
        List<Object> a=new ArrayList<>();
        if(security!=null&&!security.isSuperAdmin()){
            if(security.companyId()==null)q.append(" and 1=0"); else {q.append(" and company_id=?");a.add(security.companyId());if(security.branchId()!=null){q.append(" and branch_id=?");a.add(security.branchId());}if(security.unitId()!=null){q.append(" and unit_id=?");a.add(security.unitId());}}
        }
        if(status!=null&&!status.isBlank()&&!"همه".equals(status)){q.append(" and status=?");a.add(status);}
        q.append(" order by id desc limit ").append(Math.max(1,Math.min(limit,2000)));
        List<Row> out=new ArrayList<>();
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(q.toString())){for(int i=0;i<a.size();i++)ps.setObject(i+1,a.get(i));try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Row(rs.getLong(1),rs.getString(2),rs.getString(3),(Long)rs.getObject(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getInt(8),rs.getString(9),rs.getString(10),(Long)rs.getObject(11),(Long)rs.getObject(12),(Long)rs.getObject(13),rs.getString(14)));}}
        return out;
    }

    public Row find(long id) throws SQLException { require("INTEGRATION_VIEW"); for(Row r:list("همه",2000))if(r.id()==id)return r;return null; }
    public void markDelivered(long id) throws SQLException { update(id,"DELIVERED",null,true); }
    public void markFailed(long id,String error) throws SQLException { update(id,"FAILED",error,false); }
    private void update(long id,String status,String error,boolean delivered)throws SQLException{
        String sql="update integration_events set status=?,attempts=attempts+1,last_error=?,processed_at=? where id=?";
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql)){ps.setString(1,status);ps.setString(2,error);if(delivered)ps.setString(3,Instant.now().toString());else ps.setNull(3,Types.VARCHAR);ps.setLong(4,id);ps.executeUpdate();}
    }
    public void markPending(long id)throws SQLException{require("INTEGRATION_MANAGE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update integration_events set status='PENDING',last_error=null where id=?")){p.setLong(1,id);p.executeUpdate();}}
    public long count(String status)throws SQLException{require("INTEGRATION_VIEW");String q="select count(*) from integration_events"+(status==null||status.isBlank()||"همه".equals(status)?"":" where status=?");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q)){if(q.contains("?"))p.setString(1,status);try(ResultSet r=p.executeQuery()){r.next();return r.getLong(1);}}}
}
