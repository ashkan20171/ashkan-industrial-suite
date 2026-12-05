package com.ashkan.industrial.search;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.util.*;

/** Read-only cross-module search over safe, user-visible ERP fields. */
public final class GlobalSearchRepository {
    private final SecurityContext security;
    public GlobalSearchRepository(SecurityContext security){this.security=security;}
    public record Result(String module,String type,long id,String code,String title,String status,String detail){ }

    private void require(){ if(security!=null && !security.can("SEARCH_VIEW")) throw new SecurityException("Permission denied: SEARCH_VIEW"); }

    public List<Result> search(String keyword,String module,String type,int limit) throws SQLException {
        require();
        String q=keyword==null?"":keyword.trim();
        if(q.length()<2) return List.of();
        int max=Math.max(10,Math.min(limit,500));
        String like="%"+q+"%";
        List<Result> out=new ArrayList<>();
        try(Connection c=Database.open()){
            add(out,c,"INVENTORY","ITEM","select id,sku,name,category,active from inv_items where sku like ? or name like ? or coalesce(category,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("INVENTORY","ITEM",r.getLong(1),r.getString(2),r.getString(3),r.getInt(5)==1?"ACTIVE":"INACTIVE",r.getString(4)) ,module,type);
            add(out,c,"INVENTORY","WAREHOUSE","select id,code,name,active from inv_warehouses where code like ? or name like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("INVENTORY","WAREHOUSE",r.getLong(1),r.getString(2),r.getString(3),r.getInt(4)==1?"ACTIVE":"INACTIVE","انبار"),module,type);
            add(out,c,"PROCUREMENT","SUPPLIER","select id,code,name,phone,active from proc_suppliers where code like ? or name like ? or coalesce(phone,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("PROCUREMENT","SUPPLIER",r.getLong(1),r.getString(2),r.getString(3),r.getInt(5)==1?"ACTIVE":"INACTIVE",r.getString(4)),module,type);
            add(out,c,"PROCUREMENT","PURCHASE_ORDER","select id,order_no,status,total_amount from proc_purchase_orders where order_no like ? or status like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("PROCUREMENT","PURCHASE_ORDER",r.getLong(1),r.getString(2),"سفارش خرید",r.getString(3),String.valueOf(r.getDouble(4))),module,type);
            add(out,c,"SALES","CUSTOMER","select id,code,name,phone,active from sales_customers where code like ? or name like ? or coalesce(phone,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("SALES","CUSTOMER",r.getLong(1),r.getString(2),r.getString(3),r.getInt(5)==1?"ACTIVE":"INACTIVE",r.getString(4)),module,type);
            add(out,c,"SALES","ORDER","select id,order_no,status,total_amount from sales_orders where order_no like ? or status like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("SALES","ORDER",r.getLong(1),r.getString(2),"سفارش فروش",r.getString(3),String.valueOf(r.getDouble(4))),module,type);
            add(out,c,"SALES","INVOICE","select id,invoice_no,status,total_amount from sales_invoices where invoice_no like ? or status like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("SALES","INVOICE",r.getLong(1),r.getString(2),"فاکتور فروش",r.getString(3),String.valueOf(r.getDouble(4))),module,type);
            add(out,c,"PRODUCTION","BOM","select id,code,version,active from prod_boms where code like ? or version like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("PRODUCTION","BOM",r.getLong(1),r.getString(2),"BOM نسخه "+r.getString(3),r.getInt(4)==1?"ACTIVE":"INACTIVE","ساختار محصول"),module,type);
            add(out,c,"PRODUCTION","WORK_ORDER","select id,work_order_no,status,planned_qty from prod_work_orders where work_order_no like ? or status like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("PRODUCTION","WORK_ORDER",r.getLong(1),r.getString(2),"دستور تولید",r.getString(3),String.valueOf(r.getDouble(4))),module,type);
            add(out,c,"HR","EMPLOYEE","select id,personnel_no,full_name,department,active from hr_employees where personnel_no like ? or full_name like ? or coalesce(department,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("HR","EMPLOYEE",r.getLong(1),r.getString(2),r.getString(3),r.getInt(5)==1?"ACTIVE":"INACTIVE",r.getString(4)),module,type);
            add(out,c,"MAINTENANCE","EQUIPMENT","select id,asset_code,name,status from maintenance_assets where asset_code like ? or name like ? or status like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("MAINTENANCE","EQUIPMENT",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),"تجهیز صنعتی"),module,type);
            add(out,c,"QUALITY","INSPECTION","select id,inspection_no,inspection_type,result,inspector from quality_inspections where inspection_no like ? or inspection_type like ? or result like ? or coalesce(inspector,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("QUALITY","INSPECTION",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"CRM","LEAD","select id,lead_no,company,status,owner from crm_leads where lead_no like ? or company like ? or coalesce(contact_name,'') like ? or status like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("CRM","LEAD",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"CRM","OPPORTUNITY","select id,opportunity_no,title,stage,owner from crm_opportunities where opportunity_no like ? or title like ? or stage like ? or coalesce(owner,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("CRM","OPPORTUNITY",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"PROJECTS","PROJECT","select id,project_no,name,status,manager from projects where project_no like ? or name like ? or status like ? or coalesce(manager,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("PROJECTS","PROJECT",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"PROJECTS","CONTRACT","select id,contract_no,title,status,party_type from project_contracts where contract_no like ? or title like ? or status like ? or party_type like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("PROJECTS","CONTRACT",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"FINANCE","ACCOUNT","select id,code,title,account_type,active from fin_accounts where code like ? or title like ? or account_type like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("FINANCE","ACCOUNT",r.getLong(1),r.getString(2),r.getString(3),r.getInt(5)==1?"ACTIVE":"INACTIVE",r.getString(4)),module,type);
            add(out,c,"FINANCE","JOURNAL","select id,entry_no,entry_date,status,description from fin_journal_entries where entry_no like ? or status like ? or coalesce(description,'') like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setInt(4,max);},r->new Result("FINANCE","JOURNAL",r.getLong(1),r.getString(2),r.getString(5)==null?"سند حسابداری":r.getString(5),r.getString(4),r.getString(3)),module,type);
            add(out,c,"DOCUMENTS","DOCUMENT","select id,document_no,title,status,current_file_name from doc_documents where document_no like ? or title like ? or status like ? or current_file_name like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("DOCUMENTS","DOCUMENT",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"WORKFLOW","REQUEST","select id,request_no,title,status,requested_by from wf_requests where request_no like ? or title like ? or status like ? or requested_by like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setString(3,like);ps.setString(4,like);ps.setInt(5,max);},r->new Result("WORKFLOW","REQUEST",r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),module,type);
            add(out,c,"USERS","USER","select id,username,full_name,active,created_at from iam_users where username like ? or full_name like ? order by id desc limit ?",ps->{ps.setString(1,like);ps.setString(2,like);ps.setInt(3,max);},r->new Result("USERS","USER",r.getLong(1),r.getString(2),r.getString(3),r.getInt(4)==1?"ACTIVE":"INACTIVE",r.getString(5)),module,type);
        }
        out.sort(Comparator.comparing(Result::module).thenComparing(Result::type).thenComparing(Result::id).reversed());
        return out.size()>max?new ArrayList<>(out.subList(0,max)):out;
    }

    @FunctionalInterface private interface Binder { void bind(PreparedStatement p) throws SQLException; }
    @FunctionalInterface private interface Mapper { Result map(ResultSet r) throws SQLException; }
    private void add(List<Result> out,Connection c,String m,String t,String sql,Binder binder,Mapper mapper,String module,String type)throws SQLException{
        if(!"همه".equals(module)&&!m.equals(module)) return;
        if(!"همه".equals(type)&&!t.equals(type)) return;
        try(PreparedStatement p=c.prepareStatement(sql)){binder.bind(p);try(ResultSet r=p.executeQuery()){while(r.next())out.add(mapper.map(r));}}
    }
}
