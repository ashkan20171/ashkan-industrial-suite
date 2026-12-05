package com.ashkan.industrial.production;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Production cost sheet and accounting settlement for work orders. */
public final class ProductionCostRepository {
    public record CostSheet(long workOrderId,String orderNo,String product,double material,double labor,double overhead,double total,boolean posted){}
    public record Posting(long id,long workOrderId,String orderNo,double amount,long journalEntryId,String postedAt){}
    private final SecurityContext security;
    public ProductionCostRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p))throw new SecurityException("دسترسی مجاز نیست: "+p);}

    public List<CostSheet> sheets() throws SQLException {
        require("PRODUCTION_VIEW");
        List<CostSheet> out=new ArrayList<>();
        String sql="select w.id,w.order_no,i.sku||' — '||i.name,coalesce((select sum(t.quantity*t.unit_cost) from prod_transactions t where t.work_order_id=w.id and t.transaction_type='ISSUE'),0),coalesce(s.labor_cost,0),coalesce(s.overhead_cost,0),coalesce(s.total_cost,0),exists(select 1 from prod_cost_postings p where p.work_order_id=w.id) from prod_work_orders w join inv_items i on i.id=w.product_item_id left join prod_cost_sheets s on s.work_order_id=w.id order by w.id desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(sql);ResultSet r=p.executeQuery()){while(r.next())out.add(new CostSheet(r.getLong(1),r.getString(2),r.getString(3),r.getDouble(4),r.getDouble(5),r.getDouble(6),r.getDouble(7),r.getBoolean(8)));}
        return out;
    }

    public CostSheet calculate(long workOrderId) throws SQLException {
        require("PRODUCTION_VIEW");
        try(Connection c=Database.open()){
            String q="select w.id,w.order_no,i.sku||' — '||i.name,coalesce((select sum(t.quantity*t.unit_cost) from prod_transactions t where t.work_order_id=w.id and t.transaction_type='ISSUE'),0),coalesce(s.labor_cost,0),coalesce(s.overhead_cost,0),exists(select 1 from prod_cost_postings p where p.work_order_id=w.id) from prod_work_orders w join inv_items i on i.id=w.product_item_id left join prod_cost_sheets s on s.work_order_id=w.id where w.id=?";
            try(PreparedStatement p=c.prepareStatement(q)){p.setLong(1,workOrderId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("دستور تولید پیدا نشد");double m=r.getDouble(4),l=r.getDouble(5),o=r.getDouble(6);return new CostSheet(r.getLong(1),r.getString(2),r.getString(3),m,l,o,m+l+o,r.getBoolean(7));}}
        }
    }

    public void saveAdditionalCosts(long workOrderId,double labor,double overhead) throws SQLException {
        require("PRODUCTION_MANAGE");
        if(labor<0||overhead<0)throw new IllegalArgumentException("هزینه دستمزد و سربار نمی‌تواند منفی باشد");
        CostSheet current=calculate(workOrderId);
        if(current.posted())throw new IllegalStateException("بهای این دستور قبلاً به حسابداری منتقل شده است");
        double total=current.material()+labor+overhead;
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into prod_cost_sheets(work_order_id,material_cost,labor_cost,overhead_cost,total_cost,updated_at) values(?,?,?,?,?,CURRENT_TIMESTAMP) on conflict(work_order_id) do update set material_cost=excluded.material_cost,labor_cost=excluded.labor_cost,overhead_cost=excluded.overhead_cost,total_cost=excluded.total_cost,updated_at=CURRENT_TIMESTAMP")){p.setLong(1,workOrderId);p.setDouble(2,current.material());p.setDouble(3,labor);p.setDouble(4,overhead);p.setDouble(5,total);p.executeUpdate();}
    }

    public long postToFinance(long workOrderId,long finishedGoodsAccount,long wipAccount,String description) throws SQLException {
        require("PRODUCTION_MANAGE"); require("FINANCE_MANAGE");
        CostSheet sheet=calculate(workOrderId);
        if(sheet.posted())throw new IllegalStateException("این دستور تولید قبلاً سند حسابداری دارد");
        if(sheet.total()<=0)throw new IllegalArgumentException("بهای تمام‌شده باید بیشتر از صفر باشد");
        if(finishedGoodsAccount==wipAccount)throw new IllegalArgumentException("حساب محصول و WIP نباید یکسان باشد");
        try(Connection c=Database.open()){c.setAutoCommit(false);try{
            String no="PROD-"+sheet.orderNo()+"-"+System.currentTimeMillis();
            long journalId;
            try(PreparedStatement p=c.prepareStatement("insert into fin_journal_entries(entry_no,entry_date,description,status) values(?,?,?,'POSTED')",Statement.RETURN_GENERATED_KEYS)){p.setString(1,no);p.setDate(2,Date.valueOf(LocalDate.now()));p.setString(3,description==null||description.isBlank()?"ثبت بهای تولید "+sheet.orderNo():description.trim());p.executeUpdate();try(ResultSet keys=p.getGeneratedKeys()){keys.next();journalId=keys.getLong(1);}}
            String desc=description==null||description.isBlank()?"بهای تولید "+sheet.orderNo():description.trim();
            try(PreparedStatement p=c.prepareStatement("insert into fin_journal_lines(entry_id,account_id,debit,credit,description) values(?,?,?,?,?)")){p.setLong(1,journalId);p.setLong(2,finishedGoodsAccount);p.setDouble(3,sheet.total());p.setDouble(4,0);p.setString(5,desc);p.addBatch();p.setLong(1,journalId);p.setLong(2,wipAccount);p.setDouble(3,0);p.setDouble(4,sheet.total());p.setString(5,desc);p.addBatch();p.executeBatch();}
            try(PreparedStatement p=c.prepareStatement("insert into prod_cost_postings(work_order_id,journal_entry_id,amount) values(?,?,?)")){p.setLong(1,workOrderId);p.setLong(2,journalId);p.setDouble(3,sheet.total());p.executeUpdate();}
            c.commit();return journalId;
        }catch(Exception e){try{c.rollback();}catch(SQLException ignored){}if(e instanceof SQLException se)throw se;if(e instanceof RuntimeException re)throw re;throw new SQLException(e);}finally{c.setAutoCommit(true);}}
    }

    public List<Posting> postings() throws SQLException {
        require("FINANCE_VIEW");List<Posting> out=new ArrayList<>();String q="select p.id,p.work_order_id,w.order_no,p.amount,p.journal_entry_id,p.posted_at from prod_cost_postings p join prod_work_orders w on w.id=p.work_order_id order by p.id desc";try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(q);ResultSet r=ps.executeQuery()){while(r.next())out.add(new Posting(r.getLong(1),r.getLong(2),r.getString(3),r.getDouble(4),r.getLong(5),r.getString(6)));}return out;
    }
}
