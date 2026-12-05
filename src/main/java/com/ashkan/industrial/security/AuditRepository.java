package com.ashkan.industrial.security;

import com.ashkan.industrial.persistence.Database;
import java.sql.*;
import java.util.*;

public final class AuditRepository {
    public record Row(long id,String createdAt,String actor,String action,String entity,Long entityId,String details,Long companyId,Long branchId,Long unitId,String workstation,String requestId,String reason,String beforeJson,String afterJson) {}

    public List<Row> search(SecurityContext ctx,String actor,String action,String entity,String text,int limit) throws SQLException {
        StringBuilder sql=new StringBuilder("select id,created_at,coalesce(actor,'SYSTEM'),action,entity,entity_id,coalesce(details,''),scope_company_id,scope_branch_id,scope_unit_id,coalesce(workstation,''),coalesce(request_id,''),coalesce(reason,''),before_json,after_json from app_audit where 1=1");
        List<Object> args=new ArrayList<>();
        if(ctx!=null && !ctx.isSuperAdmin()){
            if(ctx.companyId()==null) sql.append(" and 1=0"); else { sql.append(" and scope_company_id=?"); args.add(ctx.companyId()); if(ctx.branchId()!=null){sql.append(" and scope_branch_id=?");args.add(ctx.branchId());} if(ctx.unitId()!=null){sql.append(" and scope_unit_id=?");args.add(ctx.unitId());} }
        }
        if(actor!=null&&!actor.isBlank()){sql.append(" and actor like ?");args.add("%"+actor.trim()+"%");}
        if(action!=null&&!action.isBlank()){sql.append(" and action=?");args.add(action.trim());}
        if(entity!=null&&!entity.isBlank()){sql.append(" and entity like ?");args.add("%"+entity.trim()+"%");}
        if(text!=null&&!text.isBlank()){sql.append(" and (details like ? or reason like ? or before_json like ? or after_json like ? or request_id like ?)");String q="%"+text.trim()+"%";for(int i=0;i<5;i++)args.add(q);}
        sql.append(" order by id desc limit ").append(Math.max(1,Math.min(limit,2000)));
        List<Row> out=new ArrayList<>();
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql.toString())){for(int i=0;i<args.size();i++){Object a=args.get(i);if(a instanceof Long l)ps.setLong(i+1,l);else ps.setString(i+1,String.valueOf(a));}try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Row(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),(Long)rs.getObject(6),rs.getString(7),(Long)rs.getObject(8),(Long)rs.getObject(9),(Long)rs.getObject(10),rs.getString(11),rs.getString(12),rs.getString(13),rs.getString(14),rs.getString(15)));}}
        return out;
    }

    public long count(SecurityContext ctx) throws SQLException {
        String sql="select count(*) from app_audit";
        if(ctx!=null&&!ctx.isSuperAdmin()){if(ctx.companyId()==null)return 0;sql+=" where scope_company_id="+ctx.companyId();if(ctx.branchId()!=null)sql+=" and scope_branch_id="+ctx.branchId();if(ctx.unitId()!=null)sql+=" and scope_unit_id="+ctx.unitId();}
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql);ResultSet rs=ps.executeQuery()){rs.next();return rs.getLong(1);}
    }
}
