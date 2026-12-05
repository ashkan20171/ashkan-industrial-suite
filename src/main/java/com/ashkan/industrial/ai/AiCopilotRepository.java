package com.ashkan.industrial.ai;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

/** Phase 80: explainable, local AI-style ERP intelligence. No external model/API is required. */
public final class AiCopilotRepository {
    private final SecurityContext security;
    public AiCopilotRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(security!=null&&!security.can(p))throw new SecurityException("Permission denied: "+p);}
    public record Insight(long id,String category,String severity,String title,String recommendation,double score,String createdAt,boolean resolved){}

    public List<Insight> insights() throws SQLException {
        require("AI_VIEW"); List<Insight> out=new ArrayList<>();
        try(Connection c=Database.open(); PreparedStatement p=c.prepareStatement("select id,category,severity,title,recommendation,score,created_at,resolved from ai_insights order by resolved asc,score desc,created_at desc"))
        {try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Insight(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getDouble(6),r.getString(7),r.getBoolean(8)));}}
        return out;
    }

    public List<Insight> analyze() throws SQLException {
        require("AI_ANALYZE");
        try(Connection c=Database.open()) {
            c.setAutoCommit(false);
            try {
                c.createStatement().executeUpdate("delete from ai_insights where resolved=0");
                lowStock(c); financeBalance(c); overdueProduction(c); salesConcentration(c); procurementExposure(c);
                c.commit();
            } catch(SQLException e){c.rollback();throw e;} finally{c.setAutoCommit(true);}
        }
        return insights();
    }

    private void add(Connection c,String cat,String sev,String title,String rec,double score) throws SQLException {
        try(PreparedStatement p=c.prepareStatement("insert into ai_insights(category,severity,title,recommendation,score,resolved,created_at) values(?,?,?,?,?,0,CURRENT_TIMESTAMP)")){
            p.setString(1,cat);p.setString(2,sev);p.setString(3,title);p.setString(4,rec);p.setDouble(5,Math.max(0,Math.min(100,score)));p.executeUpdate();
        }
    }
    private void lowStock(Connection c)throws SQLException{
        String q="select i.name,coalesce(sum(b.quantity),0),i.min_stock from inv_items i left join inv_stock_balances b on b.item_id=i.id where i.active=1 group by i.id,i.name,i.min_stock having coalesce(sum(b.quantity),0)<i.min_stock order by (i.min_stock-coalesce(sum(b.quantity),0)) desc limit 12";
        try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next()){double on=r.getDouble(2),min=r.getDouble(3);double gap=min-on;add(c,"INVENTORY","HIGH","موجودی بحرانی: "+r.getString(1),"پیشنهاد: بررسی Reorder Policy و ایجاد تأمین برای جبران حداقل موجودی. کسری: "+String.format("%.2f",gap),Math.min(100,55+gap*5));}}
    }
    private void financeBalance(Connection c)throws SQLException{
        String q="select e.entry_no,abs(coalesce(sum(l.debit),0)-coalesce(sum(l.credit),0)) diff from fin_journal_entries e join fin_journal_lines l on l.entry_id=e.id where e.status='POSTED' group by e.id,e.entry_no having abs(coalesce(sum(l.debit),0)-coalesce(sum(l.credit),0))>0.01 order by diff desc limit 10";
        try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())add(c,"FINANCE","CRITICAL","عدم توازن سند حسابداری: "+r.getString(1),"سند باید قبل از گزارش‌گیری مالی بررسی و اصلاح شود. اختلاف بدهکار/بستانکار: "+String.format("%,.2f",r.getDouble(2)),95);}
    }
    private void overdueProduction(Connection c)throws SQLException{
        String q="select order_no,planned_date,planned_qty,produced_qty from prod_work_orders where status not in ('COMPLETED','CLOSED','CANCELLED') and planned_date is not null and date(planned_date)<date('now') and produced_qty<planned_qty order by planned_date limit 10";
        try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())add(c,"PRODUCTION","HIGH","تأخیر سفارش تولید: "+r.getString(1),"پیشنهاد: بررسی ظرفیت، مواد رزرو‌شده و وضعیت عملیات. تاریخ برنامه: "+r.getString(2),85);}
    }
    private void salesConcentration(Connection c)throws SQLException{
        String q="select count(*),coalesce(sum(total_amount),0),coalesce(max(total_amount),0) from sales_invoices where status not in ('CANCELLED','VOID')";
        try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){if(r.next()&&r.getLong(1)>3){double total=r.getDouble(2),max=r.getDouble(3);double share=total<=0?0:max/total;if(share>=0.5)add(c,"SALES","MEDIUM","تمرکز بالای ارزش فاکتورها","بیش از 50٪ ارزش فاکتورهای فعال در یک فاکتور متمرکز است؛ ریسک تمرکز مشتری/سفارش را بررسی کنید.",65+share*30);}}
    }
    private void procurementExposure(Connection c)throws SQLException{
        String q="select count(*),coalesce(sum(total_amount),0) from proc_purchase_orders where status not in ('CANCELLED','CLOSED')";
        try(PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){if(r.next()&&r.getLong(1)>0&&r.getDouble(2)>0)add(c,"PROCUREMENT","MEDIUM","تعهد خرید باز شناسایی شد","سفارش‌های خرید باز را با Forecast و موجودی مقایسه کنید تا خرید مازاد ایجاد نشود. مبلغ تعهد باز: "+String.format("%,.2f",r.getDouble(2)),55);}
    }

    public String ask(String prompt) throws SQLException {
        require("AI_VIEW"); String q=prompt==null?"":prompt.trim().toLowerCase(Locale.ROOT);
        if(q.isBlank())return "سؤال خود را وارد کنید. مثال: موجودی بحرانی، وضعیت حسابداری، سفارش‌های تولید عقب‌افتاده، ریسک خرید یا تحلیل کلی.";
        List<Insight> all=insights();
        if(q.contains("موجودی")||q.contains("انبار")||q.contains("inventory"))return summarize(all,"INVENTORY","تحلیل هوشمند انبار: ");
        if(q.contains("حساب")||q.contains("مالی")||q.contains("finance"))return summarize(all,"FINANCE","تحلیل هوشمند مالی: ");
        if(q.contains("تولید")||q.contains("production"))return summarize(all,"PRODUCTION","تحلیل هوشمند تولید: ");
        if(q.contains("خرید")||q.contains("تدارک")||q.contains("procurement"))return summarize(all,"PROCUREMENT","تحلیل هوشمند خرید: ");
        if(q.contains("فروش")||q.contains("sales"))return summarize(all,"SALES","تحلیل هوشمند فروش: ");
        return "Copilot محلی بر اساس داده‌های فعلی ERP تحلیل می‌کند. برای تحلیل کامل، «تحلیل مجدد» را اجرا کنید؛ سپس درباره انبار، حسابداری، خرید، فروش یا تولید سؤال بپرسید. تعداد یافته‌های فعلی: "+all.size();
    }
    private String summarize(List<Insight> list,String cat,String prefix){var x=list.stream().filter(i->cat.equals(i.category())&&!i.resolved()).toList();if(x.isEmpty())return prefix+"مورد پرریسک فعالی در داده‌های فعلی شناسایی نشد.";StringBuilder s=new StringBuilder(prefix);for(int i=0;i<Math.min(5,x.size());i++){Insight a=x.get(i);s.append("\n• ").append(a.title()).append(" — ").append(a.recommendation());}return s.toString();}
    public void resolve(long id)throws SQLException{require("AI_MANAGE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update ai_insights set resolved=1 where id=?")){p.setLong(1,id);p.executeUpdate();}}
}
