package com.ashkan.industrial.finance;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Phase 81: advanced financial management: fiscal periods, AR/AP, cash and cost centers. */
public final class FinanceAdvancedRepository {
    private final SecurityContext security;
    public FinanceAdvancedRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(security!=null&&!security.can(p))throw new SecurityException("Permission denied: "+p);}
    public record Period(long id,String code,String title,LocalDate start,LocalDate end,String status){}
    public record Cash(long id,String code,String title,String kind,double opening,boolean active){}
    public record CostCenter(long id,String code,String title,boolean active){}
    public record Balance(long id,String party,String reference,LocalDate due,double amount,String status){}
    public record CashTxn(long id,long cashId,LocalDate date,String type,double amount,String description){}

    public List<Period> periods() throws SQLException {require("FINANCE_VIEW");List<Period> out=new ArrayList<>();String q="select id,code,title,start_date,end_date,status from fin_fiscal_periods order by start_date desc";try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new Period(r.getLong(1),r.getString(2),r.getString(3),r.getDate(4).toLocalDate(),r.getDate(5).toLocalDate(),r.getString(6)));}return out;}
    public long createPeriod(String code,String title,LocalDate start,LocalDate end)throws SQLException{require("FINANCE_PERIOD_MANAGE");if(start==null||end==null||end.isBefore(start))throw new IllegalArgumentException("بازه مالی نامعتبر است");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into fin_fiscal_periods(code,title,start_date,end_date,status) values(?,?,?,?, 'OPEN')",Statement.RETURN_GENERATED_KEYS)){p.setString(1,code);p.setString(2,title);p.setDate(3,java.sql.Date.valueOf(start));p.setDate(4,java.sql.Date.valueOf(end));p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getLong(1);}}}
    public void closePeriod(long id)throws SQLException{require("FINANCE_CLOSE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update fin_fiscal_periods set status='CLOSED' where id=?")){p.setLong(1,id);p.executeUpdate();}}

    public List<Cash> cashAccounts()throws SQLException{require("FINANCE_VIEW");List<Cash>out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select id,code,title,account_kind,opening_balance,active from fin_cash_accounts order by code");ResultSet r=p.executeQuery()){while(r.next())out.add(new Cash(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getDouble(5),r.getBoolean(6)));}return out;}
    public long createCash(String code,String title,String kind,double opening)throws SQLException{require("FINANCE_CASH_MANAGE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into fin_cash_accounts(code,title,account_kind,opening_balance,active) values(?,?,?,?,1)",Statement.RETURN_GENERATED_KEYS)){p.setString(1,code);p.setString(2,title);p.setString(3,kind);p.setDouble(4,opening);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getLong(1);}}}
    public List<CashTxn> cashTransactions()throws SQLException{require("FINANCE_VIEW");List<CashTxn>out=new ArrayList<>();String q="select id,cash_account_id,txn_date,txn_type,amount,description from fin_cash_transactions order by txn_date desc,id desc";try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new CashTxn(r.getLong(1),r.getLong(2),r.getDate(3).toLocalDate(),r.getString(4),r.getDouble(5),r.getString(6)));}return out;}
    public long addCashTransaction(long cashId,LocalDate date,String type,double amount,String description)throws SQLException{require("FINANCE_CASH_MANAGE");if(amount<=0)throw new IllegalArgumentException("مبلغ باید بیشتر از صفر باشد");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into fin_cash_transactions(cash_account_id,txn_date,txn_type,amount,description) values(?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){p.setLong(1,cashId);p.setDate(2,java.sql.Date.valueOf(date));p.setString(3,type);p.setDouble(4,amount);p.setString(5,description);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getLong(1);}}}

    public List<CostCenter> costCenters()throws SQLException{require("FINANCE_VIEW");List<CostCenter>out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select id,code,title,active from fin_cost_centers order by code");ResultSet r=p.executeQuery()){while(r.next())out.add(new CostCenter(r.getLong(1),r.getString(2),r.getString(3),r.getBoolean(4)));}return out;}
    public long createCostCenter(String code,String title)throws SQLException{require("FINANCE_ARAP_MANAGE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into fin_cost_centers(code,title,active) values(?,?,1)",Statement.RETURN_GENERATED_KEYS)){p.setString(1,code);p.setString(2,title);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getLong(1);}}}

    public List<Balance> receivables()throws SQLException{return balances("fin_receivables");}
    public List<Balance> payables()throws SQLException{return balances("fin_payables");}
    private List<Balance> balances(String table)throws SQLException{require("FINANCE_VIEW");List<Balance>out=new ArrayList<>();String q="select id,party_name,reference,due_date,amount,status from "+table+" order by due_date asc,id desc";try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new Balance(r.getLong(1),r.getString(2),r.getString(3),r.getDate(4).toLocalDate(),r.getDouble(5),r.getString(6)));}return out;}
    public long addReceivable(String party,String ref,LocalDate due,double amount)throws SQLException{return addBalance("fin_receivables",party,ref,due,amount);}
    public long addPayable(String party,String ref,LocalDate due,double amount)throws SQLException{return addBalance("fin_payables",party,ref,due,amount);}
    private long addBalance(String table,String party,String ref,LocalDate due,double amount)throws SQLException{require("FINANCE_ARAP_MANAGE");if(amount<=0)throw new IllegalArgumentException("مبلغ باید بیشتر از صفر باشد");String q="insert into "+table+"(party_name,reference,due_date,amount,status) values(?,?,?,?, 'OPEN')";try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q,Statement.RETURN_GENERATED_KEYS)){p.setString(1,party);p.setString(2,ref);p.setDate(3,java.sql.Date.valueOf(due));p.setDouble(4,amount);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();return r.getLong(1);}}}
}
