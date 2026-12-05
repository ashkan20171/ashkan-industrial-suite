package com.ashkan.industrial.reports;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Read-only management reporting facade. All report queries are scoped by the REPORTS_VIEW permission. */
public final class ReportRepository {
    public record Row(String category, String metric, double value, String detail) {}
    public record Dashboard(long customers,long suppliers,long salesOrders,long purchaseOrders,long productionOrders,
                            long employees,long openMaintenance,long qualityIssues,long crmOpportunities,long projects,
                            double salesValue,double purchaseValue,double payrollValue,double inventoryMovements,double pipelineValue) {}
    public record Trend(String period, double sales, double purchases, double payroll, double stockMovement) {}
    public record Executive(String label, double value, double previous, double deltaPercent, String note) {}

    private final SecurityContext security;
    public ReportRepository(SecurityContext security){this.security=security;}
    private void require(){if(!security.can("REPORTS_VIEW")) throw new SecurityException("دسترسی گزارشات مجاز نیست");}
    private String dateWhere(String column, LocalDate from, LocalDate to){
        if(from==null && to==null) return "";
        if(from!=null && to!=null) return " where date("+column+") between ? and ?";
        return from!=null ? " where date("+column+") >= ?" : " where date("+column+") <= ?";
    }
    private void bind(PreparedStatement ps, LocalDate from, LocalDate to) throws SQLException{
        int i=1; if(from!=null) ps.setDate(i++,Date.valueOf(from)); if(to!=null) ps.setDate(i,Date.valueOf(to));
    }
    private double scalar(Connection c,String sql,LocalDate from,LocalDate to) throws SQLException{
        try(PreparedStatement ps=c.prepareStatement(sql)){bind(ps,from,to);try(ResultSet rs=ps.executeQuery()){rs.next();return rs.getDouble(1);}}
    }
    private long count(Connection c,String table,String dateColumn,LocalDate from,LocalDate to) throws SQLException{
        String w=dateWhere(dateColumn,from,to); return Math.round(scalar(c,"select count(*) from "+table+w,from,to));
    }

    public Dashboard dashboard(LocalDate from, LocalDate to) throws SQLException{
        require();
        try(Connection c=Database.open()){
            long customers=count(c,"sales_customers","id",null,null);
            long suppliers=count(c,"proc_suppliers","id",null,null);
            long salesOrders=count(c,"sales_orders","order_date",from,to);
            long purchaseOrders=count(c,"proc_purchase_orders","order_date",from,to);
            long productionOrders=count(c,"prod_work_orders","planned_date",from,to);
            long employees=count(c,"hr_employees","hire_date",from,to);
            long openMaintenance=Math.round(scalar(c,"select count(*) from maintenance_work_orders where status not in ('COMPLETED','CLOSED')",null,null));
            long qualityIssues=count(c,"quality_nonconformances","opened_at",from,to);
            long opportunities=count(c,"crm_opportunities","expected_date",from,to);
            long projects=count(c,"projects","start_date",from,to);
            double sales=scalar(c,"select coalesce(sum(total_amount),0) from sales_orders"+dateWhere("order_date",from,to),from,to);
            double purchase=scalar(c,"select coalesce(sum(total_amount),0) from proc_purchase_orders"+dateWhere("order_date",from,to),from,to);
            double payroll=scalar(c,"select coalesce(sum(net_salary),0) from hr_payroll"+dateWhere("created_at",from,to),from,to);
            double movements=scalar(c,"select coalesce(sum(quantity),0) from inv_stock_movements"+dateWhere("created_at",from,to),from,to);
            double pipeline=scalar(c,"select coalesce(sum(amount),0) from crm_opportunities where stage not in ('WON','LOST')"+dateWhere("expected_date",from,to),from,to);
            return new Dashboard(customers,suppliers,salesOrders,purchaseOrders,productionOrders,employees,openMaintenance,qualityIssues,opportunities,projects,sales,purchase,payroll,movements,pipeline);
        }
    }

    public List<Row> finance(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("e.entry_date",from,to);String q="select e.status,coalesce(sum(l.debit),0),coalesce(sum(l.credit),0) from fin_journal_entries e left join fin_journal_lines l on l.entry_id=e.id"+w+" group by e.status order by e.status";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next()){o.add(new Row("Finance","Debit",r.getDouble(2),r.getString(1)));o.add(new Row("Finance","Credit",r.getDouble(3),r.getString(1)));}}}return o;}}
    public List<Row> sales(LocalDate from,LocalDate to)throws SQLException{return totals("Sales","sales_orders","order_date","total_amount",from,to,"Order value");}
    public List<Row> procurement(LocalDate from,LocalDate to)throws SQLException{return totals("Procurement","proc_purchase_orders","order_date","total_amount",from,to,"Purchase value");}
    public List<Row> inventory(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("created_at",from,to);String q="select movement_type,coalesce(sum(quantity),0) from inv_stock_movements"+w+" group by movement_type order by movement_type";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("Inventory",r.getString(1),r.getDouble(2),"Stock movement quantity"));}}return o;}}
    public List<Row> production(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("planned_date",from,to);String q="select status,count(*),coalesce(sum(planned_qty),0) from prod_work_orders"+w+" group by status order by status";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("Production",r.getString(1),r.getDouble(3),"Work orders: "+r.getLong(2)));}}return o;}}
    public List<Row> hr(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("created_at",from,to);String q="select status,coalesce(sum(net_salary),0),count(*) from hr_payroll"+w+" group by status order by status";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("HR","Payroll "+r.getString(1),r.getDouble(2),"Records: "+r.getLong(3)));}}return o;}}
    public List<Row> quality(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("inspected_at",from,to);String q="select result,count(*) from quality_inspections"+w+" group by result order by result";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("Quality",r.getString(1),r.getLong(2),"Inspection count"));}}return o;}}
    public List<Row> maintenance(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("scheduled_date",from,to);String q="select status,count(*),0 from maintenance_work_orders"+w+" group by status order by status";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("Maintenance",r.getString(1),r.getDouble(3),"Work orders: "+r.getLong(2)));}}return o;}}
    public List<Row> crm(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("expected_date",from,to);String q="select stage,count(*),coalesce(sum(amount),0) from crm_opportunities"+w+" group by stage order by stage";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("CRM",r.getString(1),r.getDouble(3),"Opportunities: "+r.getLong(2)));}}return o;}}
    public List<Row> projects(LocalDate from,LocalDate to)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere("start_date",from,to);String q="select status,count(*),coalesce(sum(coalesce(pf.budget,0)),0),coalesce(sum(coalesce(pf.actual_cost,0)),0) from projects p left join project_financials pf on pf.project_id=p.id"+w+" group by status order by status";try(PreparedStatement p=c.prepareStatement(q)){bind(p,from,to);try(ResultSet r=p.executeQuery()){while(r.next())o.add(new Row("Projects",r.getString(1),r.getDouble(3),"Projects: "+r.getLong(2)+" | Actual: "+String.format(java.util.Locale.US,"%.2f",r.getDouble(4))));}}return o;}}
    public List<Trend> monthlyTrend(LocalDate from, LocalDate to) throws SQLException {
        require();
        LocalDate f=from==null?LocalDate.now().minusMonths(5).withDayOfMonth(1):from.withDayOfMonth(1);
        LocalDate t=to==null?LocalDate.now():to;
        List<Trend> out=new ArrayList<>();
        try(Connection c=Database.open()){
            String q="select substr(order_date,1,7) period,coalesce(sum(total_amount),0) value,count(*) cnt from sales_orders where date(order_date) between ? and ? group by substr(order_date,1,7) order by period";
            java.util.Map<String,double[]> m=new java.util.LinkedHashMap<>();
            for(LocalDate d=f;!d.isAfter(t.withDayOfMonth(1));d=d.plusMonths(1)) m.put(d.toString().substring(0,7),new double[4]);
            try(PreparedStatement p=c.prepareStatement(q)){p.setDate(1,Date.valueOf(f));p.setDate(2,Date.valueOf(t));try(ResultSet r=p.executeQuery()){while(r.next())m.computeIfAbsent(r.getString(1),k->new double[4])[0]=r.getDouble(2);}}
            q="select substr(order_date,1,7),coalesce(sum(total_amount),0) from proc_purchase_orders where date(order_date) between ? and ? group by substr(order_date,1,7)";
            try(PreparedStatement p=c.prepareStatement(q)){p.setDate(1,Date.valueOf(f));p.setDate(2,Date.valueOf(t));try(ResultSet r=p.executeQuery()){while(r.next())m.computeIfAbsent(r.getString(1),k->new double[4])[1]=r.getDouble(2);}}
            q="select substr(created_at,1,7),coalesce(sum(net_salary),0) from hr_payroll where date(created_at) between ? and ? group by substr(created_at,1,7)";
            try(PreparedStatement p=c.prepareStatement(q)){p.setDate(1,Date.valueOf(f));p.setDate(2,Date.valueOf(t));try(ResultSet r=p.executeQuery()){while(r.next())m.computeIfAbsent(r.getString(1),k->new double[4])[2]=r.getDouble(2);}}
            q="select substr(created_at,1,7),coalesce(sum(quantity),0) from inv_stock_movements where date(created_at) between ? and ? group by substr(created_at,1,7)";
            try(PreparedStatement p=c.prepareStatement(q)){p.setDate(1,Date.valueOf(f));p.setDate(2,Date.valueOf(t));try(ResultSet r=p.executeQuery()){while(r.next())m.computeIfAbsent(r.getString(1),k->new double[4])[3]=r.getDouble(2);}}
            for(var e:m.entrySet()) out.add(new Trend(e.getKey(),e.getValue()[0],e.getValue()[1],e.getValue()[2],e.getValue()[3]));
        }
        return out;
    }

    public List<Executive> executiveKpis(LocalDate from, LocalDate to) throws SQLException {
        require();
        LocalDate t=to==null?LocalDate.now():to; LocalDate f=from==null?t.withDayOfMonth(1):from;
        long days=Math.max(1,java.time.temporal.ChronoUnit.DAYS.between(f,t)+1);
        LocalDate pf=f.minusDays(days), pt=f.minusDays(1);
        List<Executive> out=new ArrayList<>();
        try(Connection c=Database.open()){
            double sales=scalar(c,"select coalesce(sum(total_amount),0) from sales_orders"+dateWhere("order_date",f,t),f,t);
            double ps=scalar(c,"select coalesce(sum(total_amount),0) from sales_orders"+dateWhere("order_date",pf,pt),pf,pt);
            double purchases=scalar(c,"select coalesce(sum(total_amount),0) from proc_purchase_orders"+dateWhere("order_date",f,t),f,t);
            double pp=scalar(c,"select coalesce(sum(total_amount),0) from proc_purchase_orders"+dateWhere("order_date",pf,pt),pf,pt);
            double pipeline=scalar(c,"select coalesce(sum(amount),0) from crm_opportunities where stage not in ('WON','LOST')"+dateWhere("expected_date",f,t),f,t);
            double ppipeline=scalar(c,"select coalesce(sum(amount),0) from crm_opportunities where stage not in ('WON','LOST')"+dateWhere("expected_date",pf,pt),pf,pt);
            long open= Math.round(scalar(c,"select count(*) from maintenance_work_orders where status not in ('COMPLETED','CLOSED')",null,null));
            long ncr=Math.round(scalar(c,"select count(*) from quality_nonconformances where status not in ('CLOSED','RESOLVED')",null,null));
            out.add(exec("فروش",sales,ps,"مبلغ سفارش‌های فروش")); out.add(exec("خرید",purchases,pp,"مبلغ سفارش‌های خرید"));
            out.add(exec("Pipeline CRM",pipeline,ppipeline,"فرصت‌های باز بر اساس تاریخ مورد انتظار"));
            out.add(new Executive("تعمیرات باز",open,open,0,"تعداد دستورکار باز"));
            out.add(new Executive("NCR باز",ncr,ncr,0,"عدم انطباق حل‌نشده"));
        }
        return out;
    }
    private Executive exec(String label,double v,double p,String note){double d=p==0?(v==0?0:100):((v-p)/Math.abs(p))*100;return new Executive(label,v,p,d,note);}

    private List<Row> totals(String category,String table,String dateColumn,String amount,LocalDate from,LocalDate to,String detail)throws SQLException{require();List<Row>o=new ArrayList<>();try(Connection c=Database.open()){String w=dateWhere(dateColumn,from,to);double total=scalar(c,"select coalesce(sum("+amount+"),0) from "+table+w,from,to);long count=Math.round(scalar(c,"select count(*) from "+table+w,from,to));o.add(new Row(category,"Total",total,detail+" | Count: "+count));return o;}}
}
