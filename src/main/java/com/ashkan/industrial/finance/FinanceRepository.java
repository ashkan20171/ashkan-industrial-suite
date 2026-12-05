package com.ashkan.industrial.finance;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class FinanceRepository {
    public record Account(long id,String code,String title,String type,Long parentId,boolean active){}
    public record Journal(long id,String no,LocalDate date,String description,String status,double debit,double credit){}
    public record Trial(String code,String title,double debit,double credit){}
    private final SecurityContext security;
    public FinanceRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p)) throw new SecurityException("دسترسی مجاز نیست: "+p);}

    public List<Account> accounts() throws SQLException { require("FINANCE_VIEW"); List<Account> out=new ArrayList<>(); String sql="select id,code,title,account_type,parent_id,active from fin_accounts order by code"; try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql);ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Account(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),(Long)rs.getObject(5),rs.getBoolean(6)));} return out; }
    public long createAccount(String code,String title,String type,Long parentId) throws SQLException { require("FINANCE_MANAGE"); if(code==null||code.isBlank()||title==null||title.isBlank()) throw new IllegalArgumentException("کد و عنوان حساب الزامی است"); try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("insert into fin_accounts(code,title,account_type,parent_id,active) values(?,?,?,?,1)",Statement.RETURN_GENERATED_KEYS)){ps.setString(1,code.trim());ps.setString(2,title.trim());ps.setString(3,type==null||type.isBlank()?"GENERAL":type.trim().toUpperCase());if(parentId==null)ps.setNull(4,Types.BIGINT);else ps.setLong(4,parentId);ps.executeUpdate();try(ResultSet rs=ps.getGeneratedKeys()){rs.next();return rs.getLong(1);}} }

    public List<Journal> journals() throws SQLException { require("FINANCE_VIEW"); List<Journal> out=new ArrayList<>(); String sql="select e.id,e.entry_no,e.entry_date,coalesce(e.description,''),e.status,coalesce(sum(l.debit),0),coalesce(sum(l.credit),0) from fin_journal_entries e left join fin_journal_lines l on l.entry_id=e.id group by e.id,e.entry_no,e.entry_date,e.description,e.status order by e.entry_date desc,e.id desc"; try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql);ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Journal(rs.getLong(1),rs.getString(2),rs.getDate(3).toLocalDate(),rs.getString(4),rs.getString(5),rs.getDouble(6),rs.getDouble(7)));} return out; }

    public long createTwoLineJournal(String no,LocalDate date,String description,long debitAccount,long creditAccount,double amount) throws SQLException { require("FINANCE_MANAGE"); if(amount<=0)throw new IllegalArgumentException("مبلغ باید بیشتر از صفر باشد"); if(debitAccount==creditAccount)throw new IllegalArgumentException("حساب بدهکار و بستانکار نباید یکسان باشد"); return executeJournal(no,date,description,debitAccount,creditAccount,amount); }
    private long executeJournal(String no,LocalDate date,String description,long debitAccount,long creditAccount,double amount) throws SQLException { if(no==null||no.isBlank()||date==null)throw new IllegalArgumentException("شماره سند و تاریخ الزامی است"); try(Connection c=Database.open()){c.setAutoCommit(false);try{try(PreparedStatement p=c.prepareStatement("insert into fin_journal_entries(entry_no,entry_date,description,status) values(?,?,?,'POSTED')",Statement.RETURN_GENERATED_KEYS)){p.setString(1,no.trim());p.setDate(2,Date.valueOf(date));p.setString(3,description==null?"":description.trim());p.executeUpdate();try(ResultSet keys=p.getGeneratedKeys()){keys.next();long id=keys.getLong(1);try(PreparedStatement l=c.prepareStatement("insert into fin_journal_lines(entry_id,account_id,debit,credit,description) values(?,?,?,?,?)")){l.setLong(1,id);l.setLong(2,debitAccount);l.setDouble(3,amount);l.setDouble(4,0);l.setString(5,description);l.addBatch();l.setLong(1,id);l.setLong(2,creditAccount);l.setDouble(3,0);l.setDouble(4,amount);l.setString(5,description);l.addBatch();l.executeBatch();}c.commit();return id;}}}catch(SQLException|RuntimeException e){try{c.rollback();}catch(SQLException ignored){}throw e;}finally{c.setAutoCommit(true);}} }

    public List<Trial> trialBalance() throws SQLException { require("FINANCE_VIEW"); List<Trial> out=new ArrayList<>(); String sql="select a.code,a.title,coalesce(sum(l.debit),0),coalesce(sum(l.credit),0) from fin_accounts a left join fin_journal_lines l on l.account_id=a.id group by a.id,a.code,a.title order by a.code"; try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement(sql);ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new Trial(rs.getString(1),rs.getString(2),rs.getDouble(3),rs.getDouble(4)));}return out; }
    public double totalDebit() throws SQLException {return total("debit");}
    public double totalCredit() throws SQLException {return total("credit");}
    private double total(String col)throws SQLException{require("FINANCE_VIEW");try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select coalesce(sum("+col+"),0) from fin_journal_lines");ResultSet rs=ps.executeQuery()){rs.next();return rs.getDouble(1);}}
}
