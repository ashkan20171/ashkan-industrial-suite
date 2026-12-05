package com.ashkan.industrial.assets;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.YearMonth;
import java.util.*;

public final class AssetRepository {
    public record Asset(long id,String number,String name,String acquisitionDate,double acquisitionCost,int usefulLifeMonths,String status) {}
    public record Depreciation(long id,String asset,String period,double amount,double bookValue) {}
    private final SecurityContext security;
    public AssetRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p))throw new SecurityException("دسترسی مجاز نیست: "+p);}
    public List<Asset> assets() throws SQLException {require("ASSETS_VIEW");List<Asset> out=new ArrayList<>();String s="select id,asset_no,name,coalesce(acquisition_date,''),acquisition_cost,useful_life_months,status from fixed_assets order by id desc";try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(s);ResultSet r=p.executeQuery()){while(r.next())out.add(new Asset(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getDouble(5),r.getInt(6),r.getString(7)));}return out;}
    public void createAsset(String no,String name,String date,double cost,int life) throws SQLException {require("ASSETS_MANAGE");if(no==null||no.isBlank()||name==null||name.isBlank()||cost<0||life<=0)throw new IllegalArgumentException("اطلاعات دارایی نامعتبر است");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("insert into fixed_assets(asset_no,name,acquisition_date,acquisition_cost,useful_life_months,status) values(?,?,?,? ,?,'ACTIVE')")){p.setString(1,no.trim());p.setString(2,name.trim());p.setString(3,date);p.setDouble(4,cost);p.setInt(5,life);p.executeUpdate();}}
    public List<Depreciation> depreciation() throws SQLException {require("ASSETS_VIEW");List<Depreciation> out=new ArrayList<>();String s="select d.id,a.name,d.period,d.amount,d.book_value from asset_depreciation d join fixed_assets a on a.id=d.asset_id order by d.period desc,d.id desc";try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(s);ResultSet r=p.executeQuery()){while(r.next())out.add(new Depreciation(r.getLong(1),r.getString(2),r.getString(3),r.getDouble(4),r.getDouble(5)));}return out;}
    public void calculateDepreciation(String period) throws SQLException {
        require("ASSETS_MANAGE");
        if(period==null||!period.matches("\\d{4}-\\d{2}")) throw new IllegalArgumentException("دوره باید YYYY-MM باشد");
        YearMonth.parse(period);
        try(Connection c=Database.open()){
            c.setAutoCommit(false);
            try{
                String q="select id,acquisition_cost,useful_life_months from fixed_assets where status='ACTIVE'";
                try(PreparedStatement p=c.prepareStatement(q); ResultSet r=p.executeQuery()){
                    while(r.next()){
                        long id=r.getLong(1); double cost=r.getDouble(2); int life=r.getInt(3);
                        if(cost<=0||life<=0) continue;
                        double prior=0;
                        try(PreparedStatement x=c.prepareStatement("select coalesce(sum(amount),0) from asset_depreciation where asset_id=?")){
                            x.setLong(1,id);
                            try(ResultSet z=x.executeQuery()){ if(z.next()) prior=z.getDouble(1); }
                        }
                        double remaining=Math.max(0,cost-prior);
                        double applied=Math.min(cost/(double)life,remaining);
                        double book=Math.max(0,remaining-applied);
                        if(applied>0){
                            try(PreparedStatement ins=c.prepareStatement("insert or ignore into asset_depreciation(asset_id,period,amount,book_value) values(?,?,?,?)")){
                                ins.setLong(1,id); ins.setString(2,period); ins.setDouble(3,applied); ins.setDouble(4,book); ins.executeUpdate();
                            }
                        }
                    }
                }
                c.commit();
            }catch(Exception e){
                try{c.rollback();}catch(SQLException ignored){}
                if(e instanceof SQLException se) throw se;
                if(e instanceof RuntimeException re) throw re;
                throw new SQLException(e);
            }finally{c.setAutoCommit(true);}
        }
    }

}
