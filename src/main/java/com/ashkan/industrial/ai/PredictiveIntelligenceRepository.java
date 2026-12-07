package com.ashkan.industrial.ai;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Phase 84: local, explainable predictive intelligence for demand, cash, inventory and production risk. */
public final class PredictiveIntelligenceRepository {
    private final SecurityContext security;
    public PredictiveIntelligenceRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(security!=null&&!security.can(p))throw new SecurityException("Permission denied: "+p);}
    public record Forecast(long id,String category,String metric,String period,double actual,double predicted,double lower,double upper,double confidence,String method,String createdAt){}
    public record Anomaly(long id,String category,String title,String detail,double score,String severity,String createdAt,boolean resolved){}

    public List<Forecast> forecasts() throws SQLException { require("AI_FORECAST_VIEW"); List<Forecast> out=new ArrayList<>();
        String q="select id,category,metric,period,actual,predicted,lower_bound,upper_bound,confidence,method,created_at from ai_forecasts order by period desc,id desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new Forecast(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getDouble(5),r.getDouble(6),r.getDouble(7),r.getDouble(8),r.getDouble(9),r.getString(10),r.getString(11)));} return out; }
    public List<Anomaly> anomalies() throws SQLException { require("AI_ANOMALY_VIEW"); List<Anomaly> out=new ArrayList<>();
        String q="select id,category,title,detail,score,severity,created_at,resolved from ai_anomalies order by resolved asc,score desc,created_at desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new Anomaly(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getDouble(5),r.getString(6),r.getString(7),r.getBoolean(8)));} return out; }

    public int runForecasts() throws SQLException { require("AI_FORECAST_RUN");
        try(Connection c=Database.open()){c.setAutoCommit(false);try{c.createStatement().executeUpdate("delete from ai_forecasts");int n=0;n+=salesForecast(c);n+=inventoryForecast(c);n+=productionForecast(c);n+=cashForecast(c);c.commit();return n;}catch(Exception e){try{c.rollback();}catch(SQLException ignored){}if(e instanceof SQLException s)throw s;throw new SQLException(e);}finally{c.setAutoCommit(true);}}
    }
    public int detectAnomalies() throws SQLException { require("AI_FORECAST_RUN");
        try(Connection c=Database.open()){c.setAutoCommit(false);try{c.createStatement().executeUpdate("delete from ai_anomalies where resolved=0");int n=0;n+=inventoryAnomalies(c);n+=salesAnomalies(c);n+=productionAnomalies(c);n+=financeAnomalies(c);c.commit();return n;}catch(Exception e){try{c.rollback();}catch(SQLException ignored){}if(e instanceof SQLException s)throw s;throw new SQLException(e);}finally{c.setAutoCommit(true);}}
    }

    private int salesForecast(Connection c)throws SQLException{
        List<Double> values=monthlySales(c);if(values.isEmpty())return 0;double pred=forecast(values);double sd=std(values);double lower=Math.max(0,pred-1.28*sd),upper=pred+1.28*sd;
        insertForecast(c,"SALES","Monthly Revenue","NEXT_MONTH",values.get(values.size()-1),pred,lower,upper,confidence(values),"MovingAverage+Trend");return 1;
    }
    private int inventoryForecast(Connection c)throws SQLException{int n=0;String q="select i.sku||' — '||i.name,coalesce(sum(b.quantity),0),i.min_stock from inv_items i left join inv_stock_balances b on b.item_id=i.id where i.active=1 group by i.id,i.sku,i.name,i.min_stock order by i.sku limit 200";
        try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next()){double on=r.getDouble(2),min=r.getDouble(3);double predicted=Math.max(0,on-Math.max(0,min-on)*0.35);double lower=Math.max(0,predicted-(min*0.25));double upper=predicted+Math.max(1,min*0.25);if(on<min||predicted<min) {insertForecast(c,"INVENTORY",r.getString(1),"NEXT_30_DAYS",on,predicted,lower,upper,Math.min(0.99,0.65+Math.min(0.3,(min==0?0:(on/min)))),"StockRiskModel");n++;}}}return n; }
    private int productionForecast(Connection c)throws SQLException{String q="select count(*),coalesce(sum(planned_qty-produced_qty),0) from prod_work_orders where status not in ('COMPLETED','CLOSED','CANCELLED')";try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){if(r.next()){double open=r.getDouble(1),gap=r.getDouble(2);if(open>0){double pred=Math.max(0,gap*1.08);insertForecast(c,"PRODUCTION","Open Production Gap","NEXT_30_DAYS",gap,pred,Math.max(0,pred-gap*0.35),pred+gap*0.35,0.78,"BacklogTrend");return 1;}}}return 0;}
    private int cashForecast(Connection c)throws SQLException{double ar=scalar(c,"select coalesce(sum(amount),0) from fin_receivables where status='OPEN'"),ap=scalar(c,"select coalesce(sum(amount),0) from fin_payables where status='OPEN'");double net=ar-ap;insertForecast(c,"FINANCE","Net Open Receivables vs Payables","NEXT_30_DAYS",net,net*0.92,net*0.70,net*1.08,0.72,"OpenARAPTrend");return 1;}

    private int inventoryAnomalies(Connection c)throws SQLException{int n=0;String q="select i.name,coalesce(sum(b.quantity),0),i.min_stock from inv_items i left join inv_stock_balances b on b.item_id=i.id where i.active=1 group by i.id,i.name,i.min_stock having coalesce(sum(b.quantity),0)<i.min_stock*0.5 limit 20";try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next()){double on=r.getDouble(2),min=r.getDouble(3);addAnomaly(c,"INVENTORY","افت شدید موجودی: "+r.getString(1),"موجودی فعلی کمتر از 50٪ حداقل موجودی است. مقدار فعلی: "+on+" / حداقل: "+min,Math.min(100,70+(min==0?0:(1-on/min)*30)),"HIGH");n++;}}return n;}
    private int salesAnomalies(Connection c)throws SQLException{List<Double> v=monthlySales(c);if(v.size()<4)return 0;double avg=v.subList(0,v.size()-1).stream().mapToDouble(x->x).average().orElse(0),last=v.get(v.size()-1);if(avg>0&&Math.abs(last-avg)/avg>0.35){addAnomaly(c,"SALES","ناهنجاری فروش ماهانه","فروش ماه اخیر نسبت به میانگین ماه‌های قبل بیش از 35٪ تغییر کرده است. تغییر: "+String.format("%.1f%%",(last-avg)/avg*100),Math.min(100,60+Math.abs(last-avg)/avg*100),"MEDIUM");return 1;}return 0;}
    private int productionAnomalies(Connection c)throws SQLException{long overdue=count(c,"select count(*) from prod_work_orders where status not in ('COMPLETED','CLOSED','CANCELLED') and planned_date is not null and date(planned_date)<date('now') and produced_qty<planned_qty");if(overdue>0){addAnomaly(c,"PRODUCTION","تجمع سفارش‌های تولید عقب‌افتاده","تعداد سفارش‌های تولید عقب‌افتاده: "+overdue,Math.min(100,55+overdue*5),overdue>5?"HIGH":"MEDIUM");return 1;}return 0;}
    private int financeAnomalies(Connection c)throws SQLException{double ar=scalar(c,"select coalesce(sum(amount),0) from fin_receivables where status='OPEN'"),ap=scalar(c,"select coalesce(sum(amount),0) from fin_payables where status='OPEN'");if(ar>0&&ap>ar*1.5){addAnomaly(c,"FINANCE","فشار نقدینگی احتمالی","پرداختنی‌های باز بیش از 1.5 برابر دریافتنی‌های باز است.",82,"HIGH");return 1;}return 0;}

    private void insertForecast(Connection c,String cat,String metric,String period,double actual,double predicted,double lower,double upper,double confidence,String method)throws SQLException{try(PreparedStatement p=c.prepareStatement("insert into ai_forecasts(category,metric,period,actual,predicted,lower_bound,upper_bound,confidence,method) values(?,?,?,?,?,?,?,?,?)")){p.setString(1,cat);p.setString(2,metric);p.setString(3,period);p.setDouble(4,actual);p.setDouble(5,predicted);p.setDouble(6,lower);p.setDouble(7,upper);p.setDouble(8,confidence);p.setString(9,method);p.executeUpdate();}}
    private void addAnomaly(Connection c,String cat,String title,String detail,double score,String severity)throws SQLException{try(PreparedStatement p=c.prepareStatement("insert into ai_anomalies(category,title,detail,score,severity,resolved) values(?,?,?,?,?,0)")){p.setString(1,cat);p.setString(2,title);p.setString(3,detail);p.setDouble(4,Math.min(100,score));p.setString(5,severity);p.executeUpdate();}}
    private List<Double> monthlySales(Connection c)throws SQLException{List<Double> out=new ArrayList<>();String q="select strftime('%Y-%m',invoice_date),coalesce(sum(total_amount),0) from sales_invoices where status not in ('CANCELLED','VOID') group by strftime('%Y-%m',invoice_date) order by 1 desc limit 12";try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(r.getDouble(2));}Collections.reverse(out);return out;}
    private double forecast(List<Double> v){if(v.size()==1)return v.get(0);int n=Math.min(6,v.size());double sum=0;for(int i=v.size()-n;i<v.size();i++)sum+=v.get(i);double ma=sum/n;double first=v.get(Math.max(0,v.size()-n)),last=v.get(v.size()-1);double trend=(last-first)/Math.max(1,n-1);return Math.max(0,ma+trend);}
    private double std(List<Double> v){if(v.size()<2)return Math.max(1,Math.abs(v.isEmpty()?1:v.get(0))*0.1);double a=v.stream().mapToDouble(x->x).average().orElse(0);return Math.sqrt(v.stream().mapToDouble(x->(x-a)*(x-a)).sum()/Math.max(1,v.size()-1));}
    private double confidence(List<Double> v){return Math.min(0.98,0.55+Math.min(0.4,v.size()*0.04));}
    private double scalar(Connection c,String q)throws SQLException{try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){return r.next()?r.getDouble(1):0;}}
    private long count(Connection c,String q)throws SQLException{return Math.round(scalar(c,q));}
    public void resolveAnomaly(long id)throws SQLException{require("AI_PREDICTIVE_MANAGE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update ai_anomalies set resolved=1 where id=?")){p.setLong(1,id);p.executeUpdate();}}
}
