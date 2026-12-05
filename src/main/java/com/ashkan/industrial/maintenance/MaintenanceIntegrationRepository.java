package com.ashkan.industrial.maintenance;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Phase 54 integration: maintenance parts, fixed-asset links and finance settlement. */
public final class MaintenanceIntegrationRepository {
    public record PartUsage(long id,long workOrderId,String workOrder,String warehouse,String item,double quantity,double unitCost,double total,String note) {}
    public record Link(long maintenanceAssetId,String maintenanceAsset,long fixedAssetId,String fixedAsset) {}
    public record CostSummary(long workOrderId,String orderNo,double serviceCost,double partsCost,double total,boolean posted) {}
    public record Posting(long id,long workOrderId,String orderNo,double amount,long journalEntryId,String postedAt) {}
    private final SecurityContext security;
    public MaintenanceIntegrationRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p))throw new SecurityException("دسترسی مجاز نیست: "+p);}

    public List<PartUsage> partUsages() throws SQLException {
        require("MAINTENANCE_VIEW");
        List<PartUsage> out=new ArrayList<>();
        String q="select u.id,u.work_order_id,w.work_order_no,wh.name,i.name,u.quantity,u.unit_cost,u.total_cost,coalesce(u.note,'') from maintenance_part_usage u join maintenance_work_orders w on w.id=u.work_order_id join inv_warehouses wh on wh.id=u.warehouse_id join inv_items i on i.id=u.item_id order by u.id desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){
            while(r.next())out.add(new PartUsage(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4),r.getString(5),r.getDouble(6),r.getDouble(7),r.getDouble(8),r.getString(9)));
        }
        return out;
    }

    public void issuePart(long workOrderId,long warehouseId,long itemId,double quantity,double unitCost,String note) throws SQLException {
        require("MAINTENANCE_MANAGE");
        if(quantity<=0||unitCost<0)throw new IllegalArgumentException("مقدار باید مثبت و بهای واحد غیرمنفی باشد");
        try(Connection c=Database.open()){
            c.setAutoCommit(false);
            try{
                double current=0;
                try(PreparedStatement p=c.prepareStatement("select quantity from inv_stock_balances where warehouse_id=? and item_id=?")){
                    p.setLong(1,warehouseId);p.setLong(2,itemId);try(ResultSet r=p.executeQuery()){if(r.next())current=r.getDouble(1);}
                }
                double next=current-quantity;
                if(next<0)throw new IllegalArgumentException("موجودی کافی نیست");
                try(PreparedStatement p=c.prepareStatement("insert into inv_stock_movements(warehouse_id,item_id,movement_type,quantity,note) values(?,?,?,?,?)")){
                    p.setLong(1,warehouseId);p.setLong(2,itemId);p.setString(3,"ISSUE");p.setDouble(4,quantity);p.setString(5,"MAINTENANCE:"+workOrderId+" "+(note==null?"":note.trim()));p.executeUpdate();
                }
                try(PreparedStatement p=c.prepareStatement("insert into inv_stock_balances(warehouse_id,item_id,quantity) values(?,?,?) on conflict(warehouse_id,item_id) do update set quantity=excluded.quantity")){
                    p.setLong(1,warehouseId);p.setLong(2,itemId);p.setDouble(3,next);p.executeUpdate();
                }
                try(PreparedStatement p=c.prepareStatement("insert into maintenance_part_usage(work_order_id,warehouse_id,item_id,quantity,unit_cost,total_cost,note) values(?,?,?,?,?,?,?)")){
                    p.setLong(1,workOrderId);p.setLong(2,warehouseId);p.setLong(3,itemId);p.setDouble(4,quantity);p.setDouble(5,unitCost);p.setDouble(6,quantity*unitCost);p.setString(7,note==null?"":note.trim());p.executeUpdate();
                }
                c.commit();
            }catch(Exception e){try{c.rollback();}catch(SQLException ignored){}if(e instanceof SQLException se)throw se;if(e instanceof RuntimeException re)throw re;throw new SQLException(e);}finally{c.setAutoCommit(true);}
        }
    }

    public CostSummary costSummary(long workOrderId) throws SQLException {
        require("MAINTENANCE_VIEW");
        String q="select w.id,w.work_order_no,coalesce(w.actual_cost,0),coalesce((select sum(total_cost) from maintenance_part_usage u where u.work_order_id=w.id),0),exists(select 1 from maintenance_cost_postings p where p.work_order_id=w.id) from maintenance_work_orders w where w.id=?";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,workOrderId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("دستورکار پیدا نشد");double service=r.getDouble(3),parts=r.getDouble(4);return new CostSummary(r.getLong(1),r.getString(2),service,parts,service+parts,r.getBoolean(5));}}
    }

    public long postToFinance(long workOrderId,long expenseAccount,long inventoryAccount,long payableAccount,String description) throws SQLException {
        require("MAINTENANCE_MANAGE");require("FINANCE_MANAGE");
        CostSummary s=costSummary(workOrderId);
        if(s.posted())throw new IllegalStateException("هزینه این دستورکار قبلاً به حسابداری منتقل شده است");
        if(s.total()<=0)throw new IllegalArgumentException("هزینه تعمیرات باید بیشتر از صفر باشد");
        if(expenseAccount==inventoryAccount||expenseAccount==payableAccount||inventoryAccount==payableAccount)throw new IllegalArgumentException("حساب‌های سند باید متفاوت باشند");
        try(Connection c=Database.open()){
            c.setAutoCommit(false);
            try{
                String no="MAINT-"+s.orderNo()+"-"+System.currentTimeMillis();
                long journalId;
                try(PreparedStatement p=c.prepareStatement("insert into fin_journal_entries(entry_no,entry_date,description,status) values(?,?,?,'POSTED')",Statement.RETURN_GENERATED_KEYS)){
                    p.setString(1,no);p.setDate(2,Date.valueOf(LocalDate.now()));p.setString(3,description==null||description.isBlank()?"هزینه تعمیرات "+s.orderNo():description.trim());p.executeUpdate();try(ResultSet k=p.getGeneratedKeys()){k.next();journalId=k.getLong(1);}
                }
                String d=description==null||description.isBlank()?"هزینه تعمیرات "+s.orderNo():description.trim();
                try(PreparedStatement p=c.prepareStatement("insert into fin_journal_lines(entry_id,account_id,debit,credit,description) values(?,?,?,?,?)")){
                    p.setLong(1,journalId);p.setLong(2,expenseAccount);p.setDouble(3,s.total());p.setDouble(4,0);p.setString(5,d);p.addBatch();
                    if(s.partsCost()>0){p.setLong(1,journalId);p.setLong(2,inventoryAccount);p.setDouble(3,0);p.setDouble(4,s.partsCost());p.setString(5,d);p.addBatch();}
                    if(s.serviceCost()>0){p.setLong(1,journalId);p.setLong(2,payableAccount);p.setDouble(3,0);p.setDouble(4,s.serviceCost());p.setString(5,d);p.addBatch();}
                    p.executeBatch();
                }
                try(PreparedStatement p=c.prepareStatement("insert into maintenance_cost_postings(work_order_id,journal_entry_id,amount) values(?,?,?)")){p.setLong(1,workOrderId);p.setLong(2,journalId);p.setDouble(3,s.total());p.executeUpdate();}
                c.commit();return journalId;
            }catch(Exception e){try{c.rollback();}catch(SQLException ignored){};if(e instanceof SQLException se)throw se;if(e instanceof RuntimeException re)throw re;throw new SQLException(e);}finally{c.setAutoCommit(true);}
        }
    }

    public List<Posting> postings() throws SQLException {
        require("FINANCE_VIEW");List<Posting> out=new ArrayList<>();String q="select p.id,p.work_order_id,w.work_order_no,p.amount,p.journal_entry_id,p.posted_at from maintenance_cost_postings p join maintenance_work_orders w on w.id=p.work_order_id order by p.id desc";
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(q);ResultSet r=ps.executeQuery()){while(r.next())out.add(new Posting(r.getLong(1),r.getLong(2),r.getString(3),r.getDouble(4),r.getLong(5),r.getString(6)));}return out;
    }

    public List<Link> links() throws SQLException {
        require("MAINTENANCE_VIEW");List<Link> out=new ArrayList<>();String q="select l.maintenance_asset_id,m.name,l.fixed_asset_id,f.name from maintenance_asset_fixed_links l join maintenance_assets m on m.id=l.maintenance_asset_id join fixed_assets f on f.id=l.fixed_asset_id order by l.id desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new Link(r.getLong(1),r.getString(2),r.getLong(3),r.getString(4)));}return out;
    }
    public void linkFixedAsset(long maintenanceAssetId,long fixedAssetId) throws SQLException {
        require("MAINTENANCE_MANAGE");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into maintenance_asset_fixed_links(maintenance_asset_id,fixed_asset_id) values(?,?) on conflict(maintenance_asset_id) do update set fixed_asset_id=excluded.fixed_asset_id")){p.setLong(1,maintenanceAssetId);p.setLong(2,fixedAssetId);p.executeUpdate();}
    }
}
