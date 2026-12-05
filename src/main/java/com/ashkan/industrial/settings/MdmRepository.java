package com.ashkan.industrial.settings;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;

import java.sql.*;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Phase 74: enterprise data governance, quality rules and stewardship. */
public final class MdmRepository {
    private final SecurityContext security;
    public record Row(long id,String masterType,long sourceId,String code,String name,String normalizedName,String sourceTable,String status,Long companyId,Long branchId,Long unitId) {}
    public record Summary(String type,long total,long active,long missingCode,long missingName,long duplicates) {}
    public record Rule(long id,String code,String title,String severity,boolean active) {}
    public record Finding(long id,long masterId,String masterType,String masterName,String ruleCode,String ruleTitle,String severity,String status,String details,String createdAt,String resolvedAt,String resolutionNote) {}
    public record Governance(long total,long healthy,long openFindings,long critical,long high,long medium,int score) {}

    public MdmRepository(SecurityContext security){this.security=security;}

    public void ensure() throws SQLException {
        try(Connection c=Database.open(); Statement s=c.createStatement()){
            s.execute("CREATE TABLE IF NOT EXISTS mdm_master_records(id INTEGER PRIMARY KEY AUTOINCREMENT,master_type VARCHAR(50) NOT NULL,source_table VARCHAR(80) NOT NULL,source_id INTEGER NOT NULL,code VARCHAR(120),name VARCHAR(240),normalized_name VARCHAR(240),status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',company_id INTEGER,branch_id INTEGER,unit_id INTEGER,updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(master_type,source_table,source_id))");
            s.execute("CREATE TABLE IF NOT EXISTS mdm_aliases(id INTEGER PRIMARY KEY AUTOINCREMENT,master_record_id INTEGER NOT NULL,alias VARCHAR(240) NOT NULL,normalized_alias VARCHAR(240) NOT NULL,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(master_record_id,normalized_alias),FOREIGN KEY(master_record_id) REFERENCES mdm_master_records(id) ON DELETE CASCADE)");
            s.execute("CREATE TABLE IF NOT EXISTS mdm_quality_rules(id INTEGER PRIMARY KEY AUTOINCREMENT,code VARCHAR(80) NOT NULL UNIQUE,title VARCHAR(240) NOT NULL,severity VARCHAR(20) NOT NULL,active INTEGER NOT NULL DEFAULT 1,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            s.execute("CREATE TABLE IF NOT EXISTS mdm_quality_findings(id INTEGER PRIMARY KEY AUTOINCREMENT,master_record_id INTEGER NOT NULL,rule_id INTEGER NOT NULL,status VARCHAR(20) NOT NULL DEFAULT 'OPEN',details VARCHAR(1000),created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,resolved_at TIMESTAMP,resolution_note VARCHAR(1000),UNIQUE(master_record_id,rule_id),FOREIGN KEY(master_record_id) REFERENCES mdm_master_records(id) ON DELETE CASCADE,FOREIGN KEY(rule_id) REFERENCES mdm_quality_rules(id))");
            s.execute("CREATE INDEX IF NOT EXISTS idx_mdm_type_name ON mdm_master_records(master_type,normalized_name)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_mdm_code ON mdm_master_records(master_type,code)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_mdm_scope ON mdm_master_records(company_id,branch_id,unit_id)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_mdm_finding_status ON mdm_quality_findings(status,rule_id)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_mdm_finding_master ON mdm_quality_findings(master_record_id,status)");
            seedRules(c);
        }
    }

    private void seedRules(Connection c)throws SQLException{
        String[][] rules={{"MISSING_CODE","کد Master Data خالی است","HIGH"},{"MISSING_NAME","نام Master Data خالی است","CRITICAL"},{"DUPLICATE_NAME","نام نرمال‌شده تکراری است","HIGH"}};
        try(PreparedStatement p=c.prepareStatement("insert or ignore into mdm_quality_rules(code,title,severity,active) values(?,?,?,1)")){for(String[] r:rules){p.setString(1,r[0]);p.setString(2,r[1]);p.setString(3,r[2]);p.addBatch();}p.executeBatch();}
    }

    public int sync() throws SQLException {
        requireManage(); ensure(); int count=0;
        for(MasterDef d: defs()) count += syncDef(d);
        return count;
    }

    private int syncDef(MasterDef d) throws SQLException {
        int n=0;
        String sql="select id,"+d.code+","+d.name+",coalesce(active,1),company_id,branch_id,unit_id from "+d.table+" order by id";
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement(sql); ResultSet rs=ps.executeQuery(); PreparedStatement up=c.prepareStatement("insert into mdm_master_records(master_type,source_table,source_id,code,name,normalized_name,status,company_id,branch_id,unit_id,updated_at) values(?,?,?,?,?,?,?,?,?,?,CURRENT_TIMESTAMP) on conflict(master_type,source_table,source_id) do update set code=excluded.code,name=excluded.name,normalized_name=excluded.normalized_name,status=excluded.status,company_id=excluded.company_id,branch_id=excluded.branch_id,unit_id=excluded.unit_id,updated_at=CURRENT_TIMESTAMP")) {
            while(rs.next()){
                String code=rs.getString(2), name=rs.getString(3);
                up.setString(1,d.type);up.setString(2,d.table);up.setLong(3,rs.getLong(1));up.setString(4,code);up.setString(5,name);up.setString(6,normalize(name));up.setString(7,rs.getInt(4)==1?"ACTIVE":"INACTIVE");setObj(up,8,rs.getObject(5));setObj(up,9,rs.getObject(6));setObj(up,10,rs.getObject(7));up.addBatch();n++;
                if(n%200==0)up.executeBatch();
            }
            up.executeBatch();
        }
        return n;
    }

    public List<Row> list(String type,String query,String status,int limit) throws SQLException {
        ensure(); StringBuilder sql=new StringBuilder("select id,master_type,source_id,coalesce(code,''),coalesce(name,''),coalesce(normalized_name,''),source_table,status,company_id,branch_id,unit_id from mdm_master_records where 1=1");
        List<Object> args=new ArrayList<>(); appendScope(sql,args);
        if(type!=null&&!type.equals("همه")){sql.append(" and master_type=?");args.add(type);}
        if(status!=null&&!status.equals("همه")){sql.append(" and status=?");args.add(status);}
        if(query!=null&&!query.isBlank()){sql.append(" and (lower(coalesce(code,'')) like ? or lower(coalesce(name,'')) like ? or normalized_name like ?)");String q="%"+query.trim().toLowerCase(Locale.ROOT)+"%";args.add(q);args.add(q);args.add("%"+normalize(query)+"%");}
        sql.append(" order by master_type,name limit ?");args.add(Math.max(1,Math.min(limit,2000)));
        List<Row> out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql.toString())){bind(ps,args);try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Row(rs.getLong(1),rs.getString(2),rs.getLong(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),(Long)rs.getObject(9),(Long)rs.getObject(10),(Long)rs.getObject(11)));}}return out;
    }

    private void appendScope(StringBuilder sql,List<Object> args){if(security==null||security.isSuperAdmin()||security.companyId()==null)return;sql.append(" and company_id=? and (branch_id is null or branch_id=?) and (unit_id is null or unit_id=?)");args.add(security.companyId());args.add(security.branchId());args.add(security.unitId());}

    public List<Summary> summaries() throws SQLException {
        ensure(); List<Summary> out=new ArrayList<>();
        StringBuilder sql=new StringBuilder("select master_type,count(*),sum(case when status='ACTIVE' then 1 else 0 end),sum(case when trim(coalesce(code,''))='' then 1 else 0 end),sum(case when trim(coalesce(name,''))='' then 1 else 0 end) from mdm_master_records where 1=1");List<Object> args=new ArrayList<>();appendScope(sql,args);sql.append(" group by master_type order by master_type");
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql.toString())){bind(ps,args);try(ResultSet rs=ps.executeQuery()){while(rs.next()){String t=rs.getString(1);out.add(new Summary(t,rs.getLong(2),rs.getLong(3),rs.getLong(4),rs.getLong(5),duplicateCount(c,t)));}}}return out;
    }
    private long duplicateCount(Connection c,String type)throws SQLException{String scope="";if(security!=null&&!security.isSuperAdmin()&&security.companyId()!=null)scope=" and company_id="+security.companyId()+" and (branch_id is null or branch_id="+(security.branchId()==null?"-1":security.branchId())+") and (unit_id is null or unit_id="+(security.unitId()==null?"-1":security.unitId())+")";try(PreparedStatement p=c.prepareStatement("select coalesce(sum(x.cnt-1),0) from (select normalized_name,count(*) cnt from mdm_master_records where master_type=? and normalized_name<>''"+scope+" group by normalized_name having count(*)>1) x")){p.setString(1,type);try(ResultSet r=p.executeQuery()){return r.next()?r.getLong(1):0;}}}

    public int runQualityScan() throws SQLException {
        requireManage(); ensure(); int inserted=0;
        try(Connection c=Database.open()){
            c.setAutoCommit(false);
            try(PreparedStatement clear=c.prepareStatement("delete from mdm_quality_findings where status='OPEN'")){clear.executeUpdate();}
            String scope="";if(security!=null&&!security.isSuperAdmin()&&security.companyId()!=null)scope=" and m.company_id="+security.companyId()+" and (m.branch_id is null or m.branch_id="+(security.branchId()==null?"-1":security.branchId())+") and (m.unit_id is null or m.unit_id="+(security.unitId()==null?"-1":security.unitId())+")";
            inserted+=scanMissing(c,"MISSING_CODE","trim(coalesce(m.code,''))=''","کد Master Data ثبت نشده است",scope);
            inserted+=scanMissing(c,"MISSING_NAME","trim(coalesce(m.name,''))=''","نام Master Data ثبت نشده است",scope);
            String dup="insert or ignore into mdm_quality_findings(master_record_id,rule_id,details) select m.id,r.id,'نام نرمال‌شده با رکورد دیگری تکراری است' from mdm_master_records m join mdm_quality_rules r on r.code='DUPLICATE_NAME' and r.active=1 where trim(coalesce(m.normalized_name,''))<>'' and exists(select 1 from mdm_master_records x where x.id<>m.id and x.master_type=m.master_type and x.normalized_name=m.normalized_name"+scope.replace("m.","x.")+ ")"+scope;
            try(PreparedStatement p=c.prepareStatement(dup)){inserted+=p.executeUpdate();}
            c.commit();return inserted;
        }
    }
    private int scanMissing(Connection c,String code,String predicate,String detail,String scope)throws SQLException{String sql="insert or ignore into mdm_quality_findings(master_record_id,rule_id,details) select m.id,r.id,? from mdm_master_records m join mdm_quality_rules r on r.code=? and r.active=1 where "+predicate+scope;try(PreparedStatement p=c.prepareStatement(sql)){p.setString(1,detail);p.setString(2,code);return p.executeUpdate();}}

    public List<Rule> rules() throws SQLException {ensure();List<Rule> out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select id,code,title,severity,active from mdm_quality_rules order by id");ResultSet r=p.executeQuery()){while(r.next())out.add(new Rule(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)));}return out;}
    public List<Finding> findings(String status,String severity,String type,int limit)throws SQLException{ensure();StringBuilder sql=new StringBuilder("select f.id,m.id,m.master_type,coalesce(m.name,''),r.code,r.title,r.severity,f.status,coalesce(f.details,''),f.created_at,f.resolved_at,coalesce(f.resolution_note,'') from mdm_quality_findings f join mdm_master_records m on m.id=f.master_record_id join mdm_quality_rules r on r.id=f.rule_id where 1=1");List<Object> a=new ArrayList<>();appendScopeAlias(sql,a,"m");if(status!=null&&!status.equals("همه")){sql.append(" and f.status=?");a.add(status);}if(severity!=null&&!severity.equals("همه")){sql.append(" and r.severity=?");a.add(severity);}if(type!=null&&!type.equals("همه")){sql.append(" and m.master_type=?");a.add(type);}sql.append(" order by case r.severity when 'CRITICAL' then 1 when 'HIGH' then 2 else 3 end,f.id desc limit ?");a.add(Math.max(1,Math.min(limit,5000)));List<Finding> out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(sql.toString())){bind(p,a);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Finding(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8),r.getString(9),r.getString(10),r.getString(11),r.getString(12)));}}return out;}
    private void appendScopeAlias(StringBuilder sql,List<Object>a,String alias){if(security==null||security.isSuperAdmin()||security.companyId()==null)return;sql.append(" and "+alias+".company_id=? and ("+alias+".branch_id is null or "+alias+".branch_id=?) and ("+alias+".unit_id is null or "+alias+".unit_id=?)");a.add(security.companyId());a.add(security.branchId());a.add(security.unitId());}

    public void resolve(long findingId,String note)throws SQLException{requireManage();ensure();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update mdm_quality_findings set status='RESOLVED',resolved_at=CURRENT_TIMESTAMP,resolution_note=? where id=?")){p.setString(1,note==null?"":note.trim());p.setLong(2,findingId);if(p.executeUpdate()==0)throw new IllegalArgumentException("یافته کیفیت پیدا نشد");}}
    public void ignore(long findingId,String note)throws SQLException{requireManage();ensure();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update mdm_quality_findings set status='IGNORED',resolved_at=CURRENT_TIMESTAMP,resolution_note=? where id=?")){p.setString(1,note==null?"":note.trim());p.setLong(2,findingId);if(p.executeUpdate()==0)throw new IllegalArgumentException("یافته کیفیت پیدا نشد");}}
    public Governance governance() throws SQLException{ensure();StringBuilder sql=new StringBuilder("select count(*) from mdm_master_records where 1=1");List<Object>a=new ArrayList<>();appendScope(sql,a);long total=scalar(sql.toString(),a);StringBuilder open=new StringBuilder("select count(*) from mdm_quality_findings f join mdm_master_records m on m.id=f.master_record_id where f.status='OPEN'");a=new ArrayList<>();appendScopeAlias(open,a,"m");long openN=scalar(open.toString(),a);long critical=countSeverity("CRITICAL"),high=countSeverity("HIGH"),medium=countSeverity("MEDIUM");long healthy=Math.max(0,total-openN);int score=total==0?100:(int)Math.max(0,Math.min(100,Math.round((healthy*100.0)/total)));return new Governance(total,healthy,openN,critical,high,medium,score);}
    private long countSeverity(String s)throws SQLException{StringBuilder q=new StringBuilder("select count(*) from mdm_quality_findings f join mdm_master_records m on m.id=f.master_record_id where f.status='OPEN' and ");List<Object>a=new ArrayList<>();q.append("exists(select 1 from mdm_quality_rules r where r.id=f.rule_id and r.severity=?)");a.add(s);appendScopeAlias(q,a,"m");return scalar(q.toString(),a);}
    private long scalar(String q,List<Object>a)throws SQLException{try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q)){bind(p,a);try(ResultSet r=p.executeQuery()){return r.next()?r.getLong(1):0;}}}

    public void addAlias(long recordId,String alias)throws SQLException{requireManage();if(alias==null||alias.isBlank())throw new IllegalArgumentException("نام مستعار الزامی است");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into mdm_aliases(master_record_id,alias,normalized_alias) values(?,?,?)")){p.setLong(1,recordId);p.setString(2,alias.trim());p.setString(3,normalize(alias));p.executeUpdate();}}
    public List<String> aliases(long recordId)throws SQLException{List<String> out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select alias from mdm_aliases where master_record_id=? order by alias")){p.setLong(1,recordId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1));}}return out;}
    public String qualityLabel(Summary s){if(s.duplicates>0)return "DUPLICATE";if(s.missingCode>0||s.missingName>0)return "NEEDS_REVIEW";return "HEALTHY";}
    private void requireManage(){if(security==null||!security.can("MDM_MANAGE"))throw new SecurityException("Permission denied: MDM_MANAGE");}
    private static void setObj(PreparedStatement p,int i,Object v)throws SQLException{if(v==null)p.setNull(i,Types.INTEGER);else p.setLong(i,((Number)v).longValue());}
    private static void bind(PreparedStatement p,List<Object>a)throws SQLException{for(int i=0;i<a.size();i++){Object v=a.get(i);if(v==null)p.setNull(i+1,Types.INTEGER);else if(v instanceof Number n)p.setLong(i+1,n.longValue());else p.setString(i+1,String.valueOf(v));}}
    private static String normalize(String s){if(s==null)return "";String x=Normalizer.normalize(s.trim(),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);return x.replaceAll("[\\s\\u200c\\u200d_-]+"," ").replaceAll("[\\p{Punct}]","").trim();}
    private record MasterDef(String type,String table,String code,String name){}
    private static List<MasterDef> defs(){return List.of(
        new MasterDef("حساب","fin_accounts","code","title"),new MasterDef("کالا","inv_items","sku","name"),new MasterDef("انبار","inv_warehouses","code","name"),
        new MasterDef("تأمین‌کننده","proc_suppliers","code","name"),new MasterDef("مشتری","sales_customers","code","name"),new MasterDef("پرسنل","hr_employees","personnel_no","full_name"),
        new MasterDef("تجهیزات","maintenance_assets","asset_code","name"),new MasterDef("دارایی ثابت","fixed_assets","asset_no","name"),new MasterDef("پروژه","projects","project_no","name"),new MasterDef("مخاطب CRM","crm_contacts","id","full_name"));}
}
