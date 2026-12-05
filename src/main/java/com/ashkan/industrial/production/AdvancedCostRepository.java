package com.ashkan.industrial.production;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Advanced industrial accounting: standards, actual costs and production variances. */
public final class AdvancedCostRepository {
    public record CostAnalysis(long workOrderId,String orderNo,String product,double standardMaterial,double actualMaterial,double materialVariance,double standardLabor,double actualLabor,double laborVariance,double standardOverhead,double actualOverhead,double overheadVariance,double scrapCost,double standardTotal,double actualTotal,double totalVariance,double standardUnitCost,double actualUnitCost){}
    private final SecurityContext security;
    public AdvancedCostRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p))throw new SecurityException("دسترسی مجاز نیست: "+p);}

    public List<CostAnalysis> analyses() throws SQLException{
        require("PRODUCTION_VIEW");List<CostAnalysis> out=new ArrayList<>();
        String sql="select w.id,w.order_no,i.sku||' — '||i.name,\n"+
            "coalesce((select sum(l.quantity*(1+l.scrap_pct/100.0)*l.unit_cost)*w.planned_qty from prod_bom_lines l where l.bom_id=w.bom_id),0),\n"+
            "coalesce((select sum(t.quantity*t.unit_cost) from prod_transactions t where t.work_order_id=w.id and t.transaction_type='ISSUE'),0),\n"+
            "coalesce((select cs.labor_rate_per_minute*(coalesce((select sum(r.setup_minutes+r.run_minutes) from prod_routings r where r.bom_id=w.bom_id),0))*w.planned_qty from prod_cost_standards cs where cs.bom_id=w.bom_id),0),\n"+
            "coalesce((select sum(c.amount) from prod_cost_components c where c.work_order_id=w.id and c.component_type='LABOR'),(select labor_cost from prod_cost_sheets s where s.work_order_id=w.id),0),\n"+
            "coalesce((select cs.overhead_rate_per_minute*(coalesce((select sum(r.setup_minutes+r.run_minutes) from prod_routings r where r.bom_id=w.bom_id),0))*w.planned_qty from prod_cost_standards cs where cs.bom_id=w.bom_id),0),\n"+
            "coalesce((select sum(c.amount) from prod_cost_components c where c.work_order_id=w.id and c.component_type='OVERHEAD'),(select overhead_cost from prod_cost_sheets s where s.work_order_id=w.id),0),\n"+
            "coalesce((select sum(s.quantity*coalesce((select l.unit_cost from prod_bom_lines l where l.bom_id=w.bom_id and l.item_id=s.item_id limit 1),0)) from prod_scrap s where s.work_order_id=w.id),0),\n"+
            "w.produced_qty from prod_work_orders w join inv_items i on i.id=w.product_item_id order by w.id desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(sql);ResultSet r=p.executeQuery()){
            while(r.next()){
                double sm=r.getDouble(4),am=r.getDouble(5),sl=r.getDouble(6),al=r.getDouble(7),so=r.getDouble(8),ao=r.getDouble(9),scr=r.getDouble(10),produced=r.getDouble(11);
                double st=sm+sl+so,at=am+al+ao+scr,tv=at-st;double su=st/(produced>0?produced:1),au=at/(produced>0?produced:1);
                out.add(new CostAnalysis(r.getLong(1),r.getString(2),r.getString(3),sm,am,am-sm,sl,al,al-sl,so,ao,ao-so,scr,st,at,tv,su,au));
            }
        }return out;
    }

    public void addActualCost(long workOrderId,String type,String description,double amount)throws SQLException{
        require("PRODUCTION_MANAGE");if(amount<=0)throw new IllegalArgumentException("مبلغ هزینه باید بیشتر از صفر باشد");String t=type==null?"":type.trim().toUpperCase();if(!t.equals("LABOR")&&!t.equals("OVERHEAD"))throw new IllegalArgumentException("نوع هزینه نامعتبر است");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into prod_cost_components(work_order_id,component_type,description,amount) values(?,?,?,?)")){p.setLong(1,workOrderId);p.setString(2,t);p.setString(3,description==null?"":description.trim());p.setDouble(4,amount);p.executeUpdate();}
    }
    public void saveStandard(long bomId,double laborRate,double overheadRate)throws SQLException{
        require("PRODUCTION_MANAGE");if(laborRate<0||overheadRate<0)throw new IllegalArgumentException("نرخ استاندارد نمی‌تواند منفی باشد");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into prod_cost_standards(bom_id,labor_rate_per_minute,overhead_rate_per_minute) values(?,?,?) on conflict(bom_id) do update set labor_rate_per_minute=excluded.labor_rate_per_minute,overhead_rate_per_minute=excluded.overhead_rate_per_minute,updated_at=CURRENT_TIMESTAMP")){p.setLong(1,bomId);p.setDouble(2,laborRate);p.setDouble(3,overheadRate);p.executeUpdate();}
    }
}
