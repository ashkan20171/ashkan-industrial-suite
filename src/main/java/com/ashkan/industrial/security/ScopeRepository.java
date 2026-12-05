package com.ashkan.industrial.security;

import com.ashkan.industrial.persistence.Database;
import java.sql.*;
import java.util.*;

/** Phase 66: centralized scope coverage, assignment and enforcement helpers. */
public final class ScopeRepository {
    private final SecurityContext security;
    private static final List<String> TABLES = List.of(
        "fin_accounts","inv_items","inv_warehouses","proc_suppliers","sales_customers",
        "hr_employees","prod_boms","prod_work_orders","maintenance_assets","maintenance_work_orders",
        "quality_inspections","quality_ncr","crm_leads","crm_opportunities","projects","project_contracts"
    );
    public record Coverage(String table,long total,long scoped,long unscoped){}
    public ScopeRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(security!=null&&!security.can(p))throw new SecurityException("Permission denied: "+p);}
    public List<Coverage> coverage() throws SQLException{
        require("SCOPE_VIEW"); List<Coverage> out=new ArrayList<>();
        try(Connection c=Database.open()){
            for(String table:TABLES){
                String q="select count(*),sum(case when company_id is not null then 1 else 0 end) from "+table;
                try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){r.next();long total=r.getLong(1),scoped=r.getLong(2);out.add(new Coverage(table,total,scoped,total-scoped));}
            }
        } return out;
    }
    public int assignMissingToCurrentScope() throws SQLException{
        require("SCOPE_MANAGE"); if(security==null||security.isSuperAdmin()||security.companyId()==null)throw new IllegalArgumentException("برای تخصیص خودکار، Scope کاربر باید مشخص باشد و SUPER_ADMIN نباشد");
        int changed=0;
        try(Connection c=Database.open()){
            for(String table:TABLES){
                String sql="update "+table+" set company_id=?,branch_id=?,unit_id=? where company_id is null";
                try(PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,security.companyId()); if(security.branchId()==null)p.setNull(2,Types.BIGINT);else p.setLong(2,security.branchId()); if(security.unitId()==null)p.setNull(3,Types.BIGINT);else p.setLong(3,security.unitId()); changed+=p.executeUpdate();}
            }
        } return changed;
    }
    public boolean canAccess(Long company,Long branch,Long unit){return security==null||security.canAccess(company,branch,unit);}
}
