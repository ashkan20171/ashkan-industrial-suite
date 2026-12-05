package com.ashkan.industrial.persistence;

import com.ashkan.industrial.domain.EntityValidator; import com.ashkan.industrial.security.AuditService; import com.ashkan.industrial.event.DomainEvent; import com.ashkan.industrial.event.DomainEventBus; import com.ashkan.industrial.security.SecurityContext;
import java.sql.*; import java.util.*;

public final class ErpRecordRepository {
    public record Row(long id,String entityType,String name,long version,boolean active){ }
    private final SecurityContext ctx;
    public ErpRecordRepository(SecurityContext ctx){this.ctx=ctx;}
    public List<Row> findVisible(String entityType) throws SQLException {
        if(!ctx.can("ERP_RECORD_VIEW")) throw new SecurityException("دسترسی مشاهده مجاز نیست");
        StringBuilder q=new StringBuilder("select id,entity_type,name,version,active from erp_records where entity_type=? and active=true");
        List<Object> args=new ArrayList<>(); args.add(entityType);
        if(!ctx.isSuperAdmin()) { if(ctx.companyId()==null) return List.of(); q.append(" and company_id=?"); args.add(ctx.companyId()); if(ctx.branchId()!=null){q.append(" and branch_id=?");args.add(ctx.branchId());} if(ctx.unitId()!=null){q.append(" and unit_id=?");args.add(ctx.unitId());} }
        q.append(" order by id desc");
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(q.toString())){for(int i=0;i<args.size();i++) ps.setObject(i+1,args.get(i)); try(ResultSet rs=ps.executeQuery()){List<Row> out=new ArrayList<>();while(rs.next())out.add(new Row(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getBoolean(5)));return out;}}
    }
    public long create(String entityType,String name,Long companyId,Long branchId,Long unitId) throws SQLException {
        if(!ctx.can("ERP_RECORD_CREATE")) throw new SecurityException("دسترسی ایجاد مجاز نیست");
        var v=EntityValidator.validateRecord(entityType,name); if(!v.valid()) throw new IllegalArgumentException(String.join("، ",v.errors()));
        if(!ctx.isSuperAdmin() && !ctx.canAccess(companyId,branchId,unitId)) throw new SecurityException("Scope شرکت/شعبه/واحد مجاز نیست");
        return TransactionService.execute(c->{
            try(PreparedStatement ps=c.prepareStatement("insert into erp_records(entity_type,name,company_id,branch_id,unit_id) values(?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)){
                ps.setString(1,entityType); ps.setString(2,name);
                if(companyId==null) ps.setNull(3,Types.BIGINT); else ps.setLong(3,companyId);
                if(branchId==null) ps.setNull(4,Types.BIGINT); else ps.setLong(4,branchId);
                if(unitId==null) ps.setNull(5,Types.BIGINT); else ps.setLong(5,unitId);
                ps.executeUpdate();
                try(ResultSet rs=ps.getGeneratedKeys()){
                    if(!rs.next()) throw new SQLException("SQLite did not return generated record id");
                    long id=rs.getLong(1);
                    AuditService.record(c,ctx,"CREATE","erp_records",id,name);
                    DomainEventBus.publish(DomainEvent.of("ERP_RECORD_CREATED","erp_records",id,ctx.username()));
                    return id;
                }
            } catch(SQLException e){ throw new RuntimeException(e); }
        });
    }
    public List<Row> list(String entityType, String search) throws SQLException {
        if(!ctx.can("ERP_RECORD_VIEW")) throw new SecurityException("دسترسی مشاهده مجاز نیست");
        StringBuilder q=new StringBuilder("select id,entity_type,name,version,active from erp_records where entity_type=? and active=true");
        List<Object> args=new ArrayList<>(); args.add(entityType);
        if(search!=null && !search.isBlank()){ q.append(" and lower(name) like ?"); args.add("%"+search.toLowerCase()+"%"); }
        if(!ctx.isSuperAdmin()){ if(ctx.companyId()==null) return List.of(); q.append(" and company_id=?"); args.add(ctx.companyId()); if(ctx.branchId()!=null){q.append(" and branch_id=?");args.add(ctx.branchId());} if(ctx.unitId()!=null){q.append(" and unit_id=?");args.add(ctx.unitId());} }
        q.append(" order by id desc");
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement(q.toString())){ for(int i=0;i<args.size();i++) ps.setObject(i+1,args.get(i)); try(ResultSet rs=ps.executeQuery()){ List<Row> out=new ArrayList<>(); while(rs.next()) out.add(new Row(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getBoolean(5))); return out; } }
    }

    public long count(String entityType, boolean activeOnly) throws SQLException {
        if(!ctx.can("ERP_RECORD_VIEW")) throw new SecurityException("دسترسی مشاهده مجاز نیست");
        StringBuilder q=new StringBuilder("select count(*) from erp_records where entity_type=?"); List<Object> args=new ArrayList<>(); args.add(entityType);
        if(activeOnly) q.append(" and active=true");
        if(!ctx.isSuperAdmin()){ if(ctx.companyId()==null) return 0; q.append(" and company_id=?"); args.add(ctx.companyId()); if(ctx.branchId()!=null){q.append(" and branch_id=?");args.add(ctx.branchId());} if(ctx.unitId()!=null){q.append(" and unit_id=?");args.add(ctx.unitId());} }
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement(q.toString())){ for(int i=0;i<args.size();i++) ps.setObject(i+1,args.get(i)); try(ResultSet rs=ps.executeQuery()){rs.next(); return rs.getLong(1);} }
    }

    public boolean updateName(long id,String name,long expectedVersion) throws SQLException {
        if(!ctx.can("ERP_RECORD_EDIT")) throw new SecurityException("دسترسی ویرایش مجاز نیست");
        var v=EntityValidator.validateRecord("record",name); if(!v.valid()) throw new IllegalArgumentException(String.join("، ",v.errors()));
        return TransactionService.execute(c->{try{
            String before=null;
            try(PreparedStatement q=c.prepareStatement("select name from erp_records where id=?")){q.setLong(1,id);try(ResultSet rs=q.executeQuery()){if(rs.next()) before=rs.getString(1);}}
            try(PreparedStatement ps=c.prepareStatement("update erp_records set name=?,version=version+1,updated_at=current_timestamp where id=? and version=? and active=true")){
                ps.setString(1,name);ps.setLong(2,id);ps.setLong(3,expectedVersion);int n=ps.executeUpdate();
                if(n==1){DomainEventBus.publish(DomainEvent.of("ERP_RECORD_UPDATED","erp_records",id,ctx.username()));String beforeJson="{\"name\":\""+json(before)+"\"}";String afterJson="{\"name\":\""+json(name)+"\"}";AuditService.recordChange(c,ctx,"UPDATE","erp_records",id,"name changed",beforeJson,afterJson);return true;}return false;
            }
        }catch(SQLException e){throw new RuntimeException(e);}});
    }
    private static String json(String value){return value==null?"":value.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n");}
    public boolean deactivate(long id,long expectedVersion) throws SQLException {
        if(!ctx.can("ERP_RECORD_DEACTIVATE")) throw new SecurityException("دسترسی غیرفعال‌سازی مجاز نیست");
        return TransactionService.execute(c->{try(PreparedStatement ps=c.prepareStatement("update erp_records set active=false,version=version+1,updated_at=current_timestamp where id=? and version=? and active=true")){ps.setLong(1,id);ps.setLong(2,expectedVersion);int n=ps.executeUpdate();if(n==1){AuditService.record(c,ctx,"DEACTIVATE","erp_records",id,"logical delete");DomainEventBus.publish(DomainEvent.of("ERP_RECORD_DEACTIVATED","erp_records",id,ctx.username()));return true;}return false;}catch(SQLException e){throw new RuntimeException(e);}});
    }
}
