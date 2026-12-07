package com.ashkan.industrial.security;

import com.ashkan.industrial.persistence.Database;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class IdentityRepository {
    public record User(long id, String username, String fullName, boolean active, String roleName, Long companyId, Long branchId, Long unitId) {}
    public record Role(long id, String name, String description, boolean active) {}
    public record Permission(long id, String code, String title) {}

    public void seed() throws SQLException {
        try (Connection c = Database.open()) {
            c.setAutoCommit(false);
            try {
                insertPermission(c, "ERP_RECORD_VIEW", "مشاهده رکوردهای ERP");
                insertPermission(c, "ERP_RECORD_CREATE", "ایجاد رکورد ERP");
                insertPermission(c, "ERP_RECORD_EDIT", "ویرایش رکورد ERP");
                insertPermission(c, "ERP_RECORD_DEACTIVATE", "غیرفعال‌سازی رکورد ERP");
                insertPermission(c, "USER_VIEW", "مشاهده کاربران");
                insertPermission(c, "USER_CREATE", "ایجاد کاربر");
                insertPermission(c, "USER_EDIT", "ویرایش کاربر");
                insertPermission(c, "USER_DISABLE", "غیرفعال‌سازی کاربر");
                insertPermission(c, "ROLE_MANAGE", "مدیریت نقش‌ها");
                insertPermission(c, "PERMISSION_MANAGE", "مدیریت مجوزها");
                insertPermission(c, "AUDIT_VIEW", "مشاهده Audit");
                insertPermission(c, "AUDIT_EXPORT", "خروجی Audit");
                insertPermission(c, "AUDIT_MANAGE", "مدیریت Audit و نگهداری سوابق");
                insertPermission(c, "MODULE_VIEW", "مشاهده مرکز ماژول‌ها");
                insertPermission(c, "FINANCE_VIEW", "مشاهده حسابداری و مالی");
                insertPermission(c, "FINANCE_MANAGE", "ثبت و مدیریت عملیات حسابداری");
                insertPermission(c, "INVENTORY_VIEW", "مشاهده انبار و موجودی");
                insertPermission(c, "INVENTORY_MANAGE", "ثبت و مدیریت عملیات انبار");
                insertPermission(c, "INVENTORY_BATCH_MANAGE", "مدیریت Batch و Serial کالاها");
                insertPermission(c, "INVENTORY_TRANSFER", "انتقال بین انبارها");
                insertPermission(c, "INVENTORY_COUNT", "مدیریت انبارگردانی");
                insertPermission(c, "INVENTORY_VALUATION", "گزارش ارزش‌گذاری موجودی");
                insertPermission(c, "PROCUREMENT_VIEW", "مشاهده خرید و تدارکات");
                insertPermission(c, "PROCUREMENT_MANAGE", "ثبت و مدیریت عملیات خرید");
                insertPermission(c, "SALES_VIEW", "مشاهده فروش و سفارشات");
                insertPermission(c, "SALES_MANAGE", "ثبت و مدیریت عملیات فروش");
                insertPermission(c, "PRODUCTION_VIEW", "مشاهده تولید و MRP");
                insertPermission(c, "PRODUCTION_MANAGE", "مدیریت تولید و MRP");
                insertPermission(c, "PRODUCTION_CAPACITY_VIEW", "مشاهده ظرفیت مراکز کاری");
                insertPermission(c, "PRODUCTION_CAPACITY_MANAGE", "مدیریت ظرفیت و برنامه تولید");
                insertPermission(c, "PRODUCTION_MRP_RUN", "اجرای MRP چندسطحی");
                insertPermission(c, "HR_VIEW", "مشاهده منابع انسانی");
                insertPermission(c, "HR_MANAGE", "مدیریت منابع انسانی و حقوق");
                insertPermission(c, "CRM_VIEW", "مشاهده CRM");
                insertPermission(c, "QUALITY_VIEW", "مشاهده کنترل کیفیت");
                insertPermission(c, "QUALITY_MANAGE", "مدیریت کنترل کیفیت");
                insertPermission(c, "CRM_MANAGE", "مدیریت CRM و ارتباط با مشتریان و تأمین‌کنندگان");
                insertPermission(c, "MAINTENANCE_VIEW", "مشاهده نگهداری و تعمیرات");
                insertPermission(c, "MAINTENANCE_MANAGE", "مدیریت نگهداری و تعمیرات");
                insertPermission(c, "ASSETS_VIEW", "مشاهده دارایی ثابت");
                insertPermission(c, "ASSETS_MANAGE", "مدیریت دارایی ثابت و استهلاک");
                insertPermission(c, "PROJECTS_VIEW", "مشاهده پروژه‌ها");
                insertPermission(c, "PROJECTS_MANAGE", "مدیریت پروژه‌ها و قراردادها");
                insertPermission(c, "REPORTS_VIEW", "مشاهده گزارشات");
                insertPermission(c, "BACKUP_VIEW", "مشاهده و اعتبارسنجی پشتیبان‌ها");
                insertPermission(c, "BACKUP_MANAGE", "ایجاد و بازیابی پشتیبان‌ها");
                insertPermission(c, "WORKFLOW_VIEW", "مشاهده گردش تأییدات");
                insertPermission(c, "WORKFLOW_MANAGE", "مدیریت Workflow و Approval Matrix");
                insertPermission(c, "WORKFLOW_APPROVE", "تأیید یا رد درخواست‌ها");
                insertPermission(c, "WORKFLOW_DELEGATE", "واگذاری و مدیریت Delegation درخواست‌ها");
                insertPermission(c, "WORKFLOW_ESCALATE", "مدیریت Escalation و SLA گردش تأییدات");
                insertPermission(c, "DOCUMENT_VIEW", "مشاهده آرشیو اسناد");
                insertPermission(c, "DOCUMENT_MANAGE", "مدیریت و نسخه‌بندی اسناد");
                insertPermission(c, "DOCUMENT_DELETE", "آرشیو اسناد");
                insertPermission(c, "NOTIFICATION_VIEW", "مشاهده اعلان‌ها و هشدارها");
                insertPermission(c, "INTEGRATION_VIEW", "مشاهده مرکز یکپارچه‌سازی و رویدادها");
                insertPermission(c, "INTEGRATION_MANAGE", "مدیریت Integration Hub و Retry رویدادها");
                insertPermission(c, "MDM_VIEW", "مشاهده Master Data Management");
                insertPermission(c, "MDM_MANAGE", "مدیریت Master Data و Aliasها");
                insertPermission(c, "MDM_GOVERN", "اجرای Data Quality Scan و حل یافته‌ها");
                insertPermission(c, "NOTIFICATION_MANAGE", "مدیریت و خواندن اعلان‌ها");
                insertPermission(c, "SECURITY_VIEW", "مشاهده داشبورد امنیتی");
                insertPermission(c, "SECURITY_MANAGE", "مدیریت سیاست‌های امنیتی و MFA");
                insertPermission(c, "API_ACCESS", "دسترسی به API Gateway");
                insertPermission(c, "API_KEY_MANAGE", "مدیریت API Keyهای یکپارچه‌سازی");
                insertPermission(c, "WEBHOOK_VIEW", "مشاهده Webhookها و Subscriptionها");
                insertPermission(c, "WEBHOOK_MANAGE", "مدیریت Webhookها و Partnerها");
                insertPermission(c, "WEBHOOK_DELIVER", "ارسال و Retry Webhookها");
                insertPermission(c, "WEBHOOK_PARTNER_MANAGE", "مدیریت Integration Partnerها");
                insertPermission(c, "WEBHOOK_SECRET_ROTATE", "تعویض Secret و سیاست امضای Webhook");
                insertPermission(c, "WEBHOOK_DEADLETTER", "مدیریت Dead Letter Deliveryها");
                insertPermission(c, "SCM_VIEW", "مشاهده برنامه‌ریزی زنجیره تأمین");
                insertPermission(c, "SCM_MANAGE", "مدیریت Forecast و سیاست‌های تأمین");
                insertPermission(c, "SCM_RUN", "اجرای Supply Planning و MRP");
                insertPermission(c, "AI_VIEW", "مشاهده AI Copilot و تحلیل‌های هوشمند");
                insertPermission(c, "AI_ANALYZE", "اجرای تحلیل و تشخیص ناهنجاری‌های ERP");
                insertPermission(c, "AI_MANAGE", "مدیریت یافته‌ها و پیشنهادهای AI");
                insertPermission(c, "AI_FORECAST_VIEW", "مشاهده پیش‌بینی‌های AI");
                insertPermission(c, "AI_FORECAST_RUN", "اجرای پیش‌بینی و تشخیص ناهنجاری AI");
                insertPermission(c, "AI_ANOMALY_VIEW", "مشاهده ناهنجاری‌های هوشمند");
                insertPermission(c, "AI_PREDICTIVE_MANAGE", "مدیریت ناهنجاری‌های پیش‌بینی‌شده");

                insertPermission(c, "FINANCE_PERIOD_MANAGE", "مدیریت دوره‌های مالی");
                insertPermission(c, "FINANCE_ARAP_MANAGE", "مدیریت دریافتنی و پرداختنی");
                insertPermission(c, "FINANCE_CASH_MANAGE", "مدیریت نقد و بانک");
                insertPermission(c, "FINANCE_REPORT_VIEW", "گزارش‌های مالی پیشرفته");
                insertPermission(c, "FINANCE_CLOSE", "بستن دوره مالی");
                insertPermission(c, "SEARCH_VIEW", "جستجوی یکپارچه ERP");
                insertPermission(c, "SETTINGS_VIEW", "مشاهده تنظیمات سازمان");
                insertPermission(c, "SETTINGS_MANAGE", "مدیریت تنظیمات سازمان");
                insertPermission(c, "SCOPE_VIEW", "مشاهده Scope کاربران");
                insertPermission(c, "SCOPE_DATA_MANAGE", "مدیریت پوشش Scope داده‌ها");
                insertPermission(c, "SCOPE_MANAGE", "مدیریت Scope کاربران");
                try (PreparedStatement ps = c.prepareStatement("select id from iam_roles where name=?")) {
                    ps.setString(1, "SUPER_ADMIN");
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            long roleId;
                            String roleSql = hasColumn(c, "iam_roles", "title_fa")
                                ? "insert into iam_roles(name,description,title_fa,active) values(?,?,?,1)"
                                : "insert into iam_roles(name,description,active) values(?,?,1)";
                            try (PreparedStatement ins = c.prepareStatement(roleSql, Statement.RETURN_GENERATED_KEYS)) {
                                ins.setString(1, "SUPER_ADMIN"); ins.setString(2, "دسترسی کامل مدیریتی");
                                if (hasColumn(c, "iam_roles", "title_fa")) ins.setString(3, "مدیر ارشد سیستم");
                                ins.executeUpdate();
                                try (ResultSet keys = ins.getGeneratedKeys()) { keys.next(); roleId = keys.getLong(1); }
                            }
                            try (PreparedStatement all = c.prepareStatement("insert into iam_role_permissions(role_id,permission_id) select ?,id from iam_permissions")) {
                                all.setLong(1, roleId); all.executeUpdate();
                            }
                        }
                    }
                }
                try (PreparedStatement grant = c.prepareStatement("insert or ignore into iam_role_permissions(role_id,permission_id) select r.id,p.id from iam_roles r cross join iam_permissions p where r.name='SUPER_ADMIN'")) {
                    grant.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("select id from iam_users where username=?")) {
                    ps.setString(1, "admin");
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            long userId;
                            String userSql = hasColumn(c, "iam_users", "name")
                                ? "insert into iam_users(username,full_name,name,password_hash,active) values(?,?,?,?,1)"
                                : "insert into iam_users(username,full_name,password_hash,active) values(?,?,?,1)";
                            try (PreparedStatement ins = c.prepareStatement(userSql, Statement.RETURN_GENERATED_KEYS)) {
                                ins.setString(1, "admin");
                                ins.setString(2, "مدیر سیستم");
                                int index = 3;
                                if (hasColumn(c, "iam_users", "name")) ins.setString(index++, "مدیر سیستم");
                                ins.setString(index, BCrypt.hashpw("admin123", BCrypt.gensalt(10)));
                                ins.executeUpdate();
                                try (ResultSet keys = ins.getGeneratedKeys()) { keys.next(); userId = keys.getLong(1); }
                            }
                            try (PreparedStatement role = c.prepareStatement("insert into iam_user_roles(user_id,role_id) select ?,id from iam_roles where name='SUPER_ADMIN'")) {
                                role.setLong(1, userId); role.executeUpdate();
                            }
                        }
                    }
                }
                c.commit();
            } catch (SQLException e) { c.rollback(); throw e; }
            finally { c.setAutoCommit(true); }
        }
    }

    private void insertPermission(Connection c, String code, String title) throws SQLException {
        if (hasColumn(c, "iam_permissions", "title_fa")) {
            try (PreparedStatement ps = c.prepareStatement("insert or ignore into iam_permissions(code,title,title_fa) values(?,?,?)")) {
                ps.setString(1, code); ps.setString(2, title); ps.setString(3, title); ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = c.prepareStatement("insert or ignore into iam_permissions(code,title) values(?,?)")) {
                ps.setString(1, code); ps.setString(2, title); ps.executeUpdate();
            }
        }
    }

    private static boolean hasColumn(Connection c, String table, String column) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("PRAGMA table_info(" + table + ")"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) if (column.equalsIgnoreCase(rs.getString("name"))) return true;
        }
        return false;
    }

    public List<User> users() throws SQLException {
        String sql="select u.id,u.username,u.full_name,u.active,coalesce(r.name,'بدون نقش'),s.company_id,s.branch_id,s.unit_id from iam_users u left join iam_user_roles ur on ur.user_id=u.id left join iam_roles r on r.id=ur.role_id left join iam_user_scope s on s.user_id=u.id order by u.id desc";
        List<User> out=new ArrayList<>();
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement(sql); ResultSet rs=ps.executeQuery()) {
            while(rs.next()) out.add(new User(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getBoolean(4),rs.getString(5),(Long)rs.getObject(6),(Long)rs.getObject(7),(Long)rs.getObject(8)));
        }
        return out;
    }

    public long createUser(String username,String fullName,String password) throws SQLException {
        if(username==null||username.isBlank()||fullName==null||fullName.isBlank()||password==null) throw new IllegalArgumentException("نام کاربری، نام کامل و رمز عبور الزامی است");
        SecurityPolicy.validatePassword(password);
        try(Connection c=Database.open()) {
            String userSql = hasColumn(c, "iam_users", "name")
                ? "insert into iam_users(username,full_name,name,password_hash,active) values(?,?,?,?,1)"
                : "insert into iam_users(username,full_name,password_hash,active) values(?,?,?,1)";
            try (PreparedStatement ps=c.prepareStatement(userSql,Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1,username.trim());
                ps.setString(2,fullName.trim());
                int index=3;
                if(hasColumn(c,"iam_users","name")) ps.setString(index++,fullName.trim());
                ps.setString(index,BCrypt.hashpw(password,BCrypt.gensalt(10)));
                ps.executeUpdate();
                try(ResultSet rs=ps.getGeneratedKeys()){rs.next();return rs.getLong(1);}
            }
        } catch(SQLException e) { if(e.getMessage()!=null && e.getMessage().toLowerCase().contains("unique")) throw new IllegalArgumentException("نام کاربری تکراری است"); throw e; }
    }

    public record Scope(Long companyId, Long branchId, Long unitId) {}
    public Scope userScope(long userId) throws SQLException {
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("select company_id,branch_id,unit_id from iam_user_scope where user_id=?")){
            ps.setLong(1,userId); try(ResultSet rs=ps.executeQuery()){ if(rs.next()) return new Scope((Long)rs.getObject(1),(Long)rs.getObject(2),(Long)rs.getObject(3)); return new Scope(null,null,null); }
        }
    }
    public void setUserScope(long userId, Long companyId, Long branchId, Long unitId) throws SQLException {
        if(companyId==null && (branchId!=null || unitId!=null)) throw new IllegalArgumentException("برای شعبه یا واحد، شرکت باید مشخص باشد");
        if(branchId!=null && companyId!=null){ try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("select 1 from org_branches where id=? and company_id=? and active=1")){ps.setLong(1,branchId);ps.setLong(2,companyId);try(ResultSet rs=ps.executeQuery()){if(!rs.next())throw new IllegalArgumentException("شعبه متعلق به شرکت انتخاب‌شده نیست");}}}
        if(unitId!=null && branchId!=null){ try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("select 1 from org_units where id=? and branch_id=? and active=1")){ps.setLong(1,unitId);ps.setLong(2,branchId);try(ResultSet rs=ps.executeQuery()){if(!rs.next())throw new IllegalArgumentException("واحد متعلق به شعبه انتخاب‌شده نیست");}}}
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("insert into iam_user_scope(user_id,company_id,branch_id,unit_id,updated_at) values(?,?,?,?,CURRENT_TIMESTAMP) on conflict(user_id) do update set company_id=excluded.company_id,branch_id=excluded.branch_id,unit_id=excluded.unit_id,updated_at=CURRENT_TIMESTAMP")){ps.setLong(1,userId);if(companyId==null)ps.setNull(2,Types.BIGINT);else ps.setLong(2,companyId);if(branchId==null)ps.setNull(3,Types.BIGINT);else ps.setLong(3,branchId);if(unitId==null)ps.setNull(4,Types.BIGINT);else ps.setLong(4,unitId);ps.executeUpdate();}
    }
    public List<ScopeOption> scopeCompanies() throws SQLException { List<ScopeOption> out=new ArrayList<>(); try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select id,code,name from org_companies where active=1 order by name");ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new ScopeOption(rs.getLong(1),rs.getString(2),rs.getString(3),null));}return out;}
    public List<ScopeOption> scopeBranches(Long companyId) throws SQLException { List<ScopeOption> out=new ArrayList<>(); if(companyId==null)return out; try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select id,code,name from org_branches where active=1 and company_id=? order by name")){ps.setLong(1,companyId);try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new ScopeOption(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(1)));}}return out;}
    public List<ScopeOption> scopeUnits(Long branchId) throws SQLException { List<ScopeOption> out=new ArrayList<>(); if(branchId==null)return out; try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select id,code,name from org_units where active=1 and branch_id=? order by name")){ps.setLong(1,branchId);try(ResultSet rs=ps.executeQuery()){while(rs.next())out.add(new ScopeOption(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getLong(1)));}}return out;}
    public record ScopeOption(long id,String code,String name,Long refId){ @Override public String toString(){return code+" — "+name;} }

    public void setUserActive(long id, boolean active) throws SQLException {
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("update iam_users set active=? where id=?")){ps.setInt(1,active?1:0);ps.setLong(2,id);ps.executeUpdate();}
    }

    public List<Role> roles() throws SQLException {
        List<Role> out=new ArrayList<>();
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("select id,name,coalesce(description,''),active from iam_roles order by id desc"); ResultSet rs=ps.executeQuery()) { while(rs.next()) out.add(new Role(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getBoolean(4))); }
        return out;
    }

    public long createRole(String name,String description) throws SQLException {
        if(name==null||name.isBlank()) throw new IllegalArgumentException("نام نقش الزامی است");
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("insert into iam_roles(name,description,active) values(?,?,1)",Statement.RETURN_GENERATED_KEYS)){ps.setString(1,name.trim());ps.setString(2,description==null?"":description.trim());ps.executeUpdate();try(ResultSet rs=ps.getGeneratedKeys()){rs.next();return rs.getLong(1);}}
    }

    public List<Permission> permissions() throws SQLException {
        List<Permission> out=new ArrayList<>();
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("select id,code,title from iam_permissions order by code"); ResultSet rs=ps.executeQuery()) { while(rs.next()) out.add(new Permission(rs.getLong(1),rs.getString(2),rs.getString(3))); }
        return out;
    }

    public boolean hasPermission(long roleId,long permissionId) throws SQLException {
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("select 1 from iam_role_permissions where role_id=? and permission_id=?")){ps.setLong(1,roleId);ps.setLong(2,permissionId);try(ResultSet rs=ps.executeQuery()){return rs.next();}}
    }

    public void setPermission(long roleId,long permissionId,boolean enabled) throws SQLException {
        try(Connection c=Database.open()) {
            if(enabled){try(PreparedStatement ps=c.prepareStatement("insert or ignore into iam_role_permissions(role_id,permission_id) values(?,?)")){ps.setLong(1,roleId);ps.setLong(2,permissionId);ps.executeUpdate();}}
            else {try(PreparedStatement ps=c.prepareStatement("delete from iam_role_permissions where role_id=? and permission_id=?")){ps.setLong(1,roleId);ps.setLong(2,permissionId);ps.executeUpdate();}}
        }
    }
}
