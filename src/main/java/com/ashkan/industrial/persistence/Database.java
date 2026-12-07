package com.ashkan.industrial.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.lang.reflect.Proxy;
import com.ashkan.industrial.security.SecurityContext;
import com.ashkan.industrial.security.ScopeSql;

public final class Database {
    private static final Properties P = loadProperties();

    private Database() {}

    private static Properties loadProperties() {
        Properties properties = new Properties();
        InputStream in = Database.class.getResourceAsStream("/application.properties");
        if (in == null) {
            throw new ExceptionInInitializerError("application.properties not found");
        }
        try {
            properties.load(in);
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        } finally {
            try { in.close(); } catch (IOException ignored) { }
        }
        return properties;
    }

    public static Path databasePath() {
        String url = P.getProperty("db.url", "jdbc:sqlite:data/ashkan_industrial.db");
        if (!url.startsWith("jdbc:sqlite:")) {
            throw new IllegalStateException("Backup & Restore currently supports SQLite only");
        }
        return Path.of(url.substring("jdbc:sqlite:".length())).toAbsolutePath().normalize();
    }

    public static void checkpoint() throws SQLException {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA wal_checkpoint(FULL)");
        }
    }

    public static Connection open() throws SQLException {
        String url = P.getProperty("db.url");
        if (url.startsWith("jdbc:sqlite:")) {
            String file = url.substring("jdbc:sqlite:".length());
            Path path = Path.of(file).toAbsolutePath();
            try {
                Path parent = path.getParent();
                if (parent != null) Files.createDirectories(parent);
            } catch (IOException e) {
                throw new SQLException("Unable to create SQLite database directory", e);
            }
            return scopedConnection(DriverManager.getConnection(url));
        }
        return scopedConnection(DriverManager.getConnection(url, P.getProperty("db.user"), P.getProperty("db.password")));
    }

    /** Controlled integration connection that bypasses row-scope SQL rewriting. Use only after explicit API scope checks. */
    public static Connection openUnscoped() throws SQLException {
        String url = P.getProperty("db.url");
        if (url.startsWith("jdbc:sqlite:")) {
            String file = url.substring("jdbc:sqlite:".length());
            try { Path path=Path.of(file).toAbsolutePath(); Path parent=path.getParent(); if(parent!=null) Files.createDirectories(parent); } catch(IOException e){ throw new SQLException("Unable to create SQLite database directory",e); }
            return DriverManager.getConnection(url);
        }
        return DriverManager.getConnection(url,P.getProperty("db.user"),P.getProperty("db.password"));
    }

    private static Connection scopedConnection(Connection raw) {
        return (Connection) Proxy.newProxyInstance(Database.class.getClassLoader(), new Class<?>[]{Connection.class}, (proxy, method, args) -> {
            if ("prepareStatement".equals(method.getName()) && args != null && args.length > 0 && args[0] instanceof String sql) {
                Object[] copy = args.clone();
                copy[0] = ScopeSql.apply(sql, SecurityContext.get());
                try { return method.invoke(raw, copy); } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
            }
            if ("prepareCall".equals(method.getName()) && args != null && args.length > 0 && args[0] instanceof String sql) {
                Object[] copy = args.clone();
                copy[0] = ScopeSql.apply(sql, SecurityContext.get());
                try { return method.invoke(raw, copy); } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
            }
            try { return method.invoke(raw, args); }
            catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
        });
    }

    public static void initialize() throws Exception {
        String sql;
        InputStream in = Database.class.getResourceAsStream("/schema.sql");
        if (in == null) {
            throw new IllegalStateException("schema.sql not found in application resources");
        }
        try {
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            try { in.close(); } catch (IOException ignored) { }
        }

        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            // Phase 77.5: bootstrap existing installations safely.
            // Older SQLite databases can have the same tables with fewer columns.
            // Create tables first, run migrations, then create indexes and seed rows.
            String normalizedSchema = sql.replaceAll("(?m)--[^\n]*", "");
            java.util.List<String> schemaStatements = new java.util.ArrayList<>();
            for (String part : normalizedSchema.split(";")) {
                String query = part.trim();
                if (!query.isBlank()) schemaStatements.add(query);
            }
            for (String query : schemaStatements) {
                String upper = query.toUpperCase(java.util.Locale.ROOT);
                if (upper.startsWith("CREATE TABLE")) statement.execute(query);
            }
            // Legacy IAM compatibility: older databases may use name/title_fa instead of the current columns.
            ensureColumn(statement, "iam_users", "full_name", "VARCHAR(160)");
            if (hasColumn(statement, "iam_users", "name")) {
                statement.executeUpdate("UPDATE iam_users SET full_name=COALESCE(NULLIF(full_name,''),name) WHERE name IS NOT NULL");
            }
            ensureColumn(statement, "iam_roles", "description", "VARCHAR(255)");
            if (hasColumn(statement, "iam_roles", "title_fa")) {
                statement.executeUpdate("UPDATE iam_roles SET description=COALESCE(NULLIF(description,''),title_fa) WHERE title_fa IS NOT NULL");
            }
            ensureColumn(statement, "iam_permissions", "title", "VARCHAR(180)");
            if (hasColumn(statement, "iam_permissions", "title_fa")) {
                statement.executeUpdate("UPDATE iam_permissions SET title=COALESCE(NULLIF(title,''),title_fa) WHERE title_fa IS NOT NULL");
            }
            ensureColumn(statement, "iam_users", "failed_login_count", "INTEGER NOT NULL DEFAULT 0");
            ensureColumn(statement, "iam_users", "locked_until", "TIMESTAMP");
            ensureColumn(statement, "iam_users", "last_login_at", "TIMESTAMP");
            ensureColumn(statement, "iam_users", "password_changed_at", "TIMESTAMP");
            statement.execute("CREATE TABLE IF NOT EXISTS iam_security_events(id INTEGER PRIMARY KEY AUTOINCREMENT,username VARCHAR(80),event_type VARCHAR(80) NOT NULL,severity VARCHAR(20) NOT NULL DEFAULT 'INFO',success INTEGER NOT NULL DEFAULT 1,details VARCHAR(500),ip_address VARCHAR(80),workstation VARCHAR(255),session_token VARCHAR(255),created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_security_events_created ON iam_security_events(created_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_security_events_type ON iam_security_events(event_type,created_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_security_events_severity ON iam_security_events(severity,created_at DESC)");
            statement.execute("CREATE TABLE IF NOT EXISTS iam_mfa_settings(user_id INTEGER PRIMARY KEY,enabled INTEGER NOT NULL DEFAULT 0,method VARCHAR(30) NOT NULL DEFAULT 'TOTP',enrolled_at TIMESTAMP,last_verified_at TIMESTAMP,FOREIGN KEY(user_id) REFERENCES iam_users(id))");
            ensureColumn(statement, "app_audit", "scope_company_id", "INTEGER");
            ensureColumn(statement, "app_audit", "scope_branch_id", "INTEGER");
            ensureColumn(statement, "app_audit", "scope_unit_id", "INTEGER");
            ensureColumn(statement, "app_audit", "session_token", "VARCHAR(255)");
            ensureColumn(statement, "app_audit", "workstation", "VARCHAR(255)");
            ensureColumn(statement, "app_audit", "before_json", "TEXT");
            ensureColumn(statement, "app_audit", "after_json", "TEXT");
            ensureColumn(statement, "app_audit", "request_id", "VARCHAR(80)");
            ensureColumn(statement, "app_audit", "reason", "VARCHAR(500)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_app_audit_scope ON app_audit(scope_company_id,scope_branch_id,scope_unit_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_app_audit_entity ON app_audit(entity,entity_id,created_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_app_audit_action ON app_audit(action,created_at DESC)");
            statement.execute("CREATE TRIGGER IF NOT EXISTS trg_app_audit_no_update BEFORE UPDATE ON app_audit BEGIN SELECT RAISE(ABORT,'Audit records are immutable'); END");
            statement.execute("CREATE TRIGGER IF NOT EXISTS trg_app_audit_no_delete BEFORE DELETE ON app_audit BEGIN SELECT RAISE(ABORT,'Audit records are immutable'); END");
            ensureColumn(statement, "maintenance_work_orders", "priority", "VARCHAR(30) NOT NULL DEFAULT 'MEDIUM'");
            ensureColumn(statement, "maintenance_work_orders", "completed_date", "TIMESTAMP");
            ensureColumn(statement, "maintenance_work_orders", "actual_cost", "NUMERIC NOT NULL DEFAULT 0");
            ensureColumn(statement, "quality_inspections", "stage", "VARCHAR(30) NOT NULL DEFAULT 'INCOMING'");
            ensureColumn(statement, "quality_inspections", "source", "VARCHAR(30) NOT NULL DEFAULT 'PRODUCTION'");
            ensureColumn(statement, "quality_inspections", "reference", "VARCHAR(100)");
            ensureColumn(statement, "quality_inspections", "item_id", "INTEGER NOT NULL DEFAULT 0");
            ensureColumn(statement, "quality_inspections", "inspector", "VARCHAR(120)");
            ensureColumn(statement, "project_tasks", "due_date", "DATE");
            ensureColumn(statement, "project_tasks", "owner", "VARCHAR(120)");
            // Phase 76: Enterprise API & Integration Gateway
            statement.execute("CREATE TABLE IF NOT EXISTS api_keys(id INTEGER PRIMARY KEY AUTOINCREMENT,name VARCHAR(160) NOT NULL,key_prefix VARCHAR(32) NOT NULL UNIQUE,key_hash VARCHAR(128) NOT NULL UNIQUE,user_id INTEGER NOT NULL,active INTEGER NOT NULL DEFAULT 1,last_used_at TIMESTAMP,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(user_id) REFERENCES iam_users(id))");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_api_keys_user ON api_keys(user_id,active)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_api_keys_active ON api_keys(active,last_used_at)");
            // Phase 80: AI Copilot & Explainable ERP Intelligence
            statement.execute("CREATE TABLE IF NOT EXISTS ai_insights(id INTEGER PRIMARY KEY AUTOINCREMENT,category VARCHAR(40) NOT NULL,severity VARCHAR(20) NOT NULL DEFAULT 'INFO',title VARCHAR(300) NOT NULL,recommendation VARCHAR(1500) NOT NULL,score NUMERIC NOT NULL DEFAULT 0,resolved INTEGER NOT NULL DEFAULT 0,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_ai_insights_open ON ai_insights(resolved,score DESC,created_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_ai_insights_category ON ai_insights(category,resolved)");
            // Phase 77: Enterprise Webhooks, Subscriptions & Integration Partners
            // Legacy compatibility: some installations may contain these tables without
            // the conventional integer id column. SQLite CREATE TABLE IF NOT EXISTS
            // does not retrofit an existing table, so normalize the key before any
            // Phase 78 foreign-key/index work references <table>.id.
            ensureIntegerId(statement, "integration_events");
            ensureIntegerId(statement, "integration_partners");
            ensureIntegerId(statement, "webhook_endpoints");
            ensureIntegerId(statement, "webhook_subscriptions");
            ensureIntegerId(statement, "webhook_deliveries");
            statement.execute("CREATE TABLE IF NOT EXISTS integration_partners(id INTEGER PRIMARY KEY AUTOINCREMENT,code VARCHAR(80) NOT NULL UNIQUE,name VARCHAR(180) NOT NULL,base_url VARCHAR(500),active INTEGER NOT NULL DEFAULT 1,company_id INTEGER,branch_id INTEGER,unit_id INTEGER,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE TABLE IF NOT EXISTS webhook_endpoints(id INTEGER PRIMARY KEY AUTOINCREMENT,partner_id INTEGER,name VARCHAR(180) NOT NULL,url VARCHAR(1000) NOT NULL,secret_hash VARCHAR(128) NOT NULL,secret_hint VARCHAR(32),active INTEGER NOT NULL DEFAULT 1,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(partner_id) REFERENCES integration_partners(id) ON DELETE SET NULL)");
            statement.execute("CREATE TABLE IF NOT EXISTS webhook_subscriptions(id INTEGER PRIMARY KEY AUTOINCREMENT,endpoint_id INTEGER NOT NULL,event_type VARCHAR(120) NOT NULL,active INTEGER NOT NULL DEFAULT 1,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(endpoint_id,event_type),FOREIGN KEY(endpoint_id) REFERENCES webhook_endpoints(id) ON DELETE CASCADE)");
            statement.execute("CREATE TABLE IF NOT EXISTS webhook_deliveries(id INTEGER PRIMARY KEY AUTOINCREMENT,endpoint_id INTEGER NOT NULL,event_id INTEGER NOT NULL,status VARCHAR(20) NOT NULL DEFAULT 'PENDING',attempts INTEGER NOT NULL DEFAULT 0,http_status INTEGER,response_body VARCHAR(2000),last_error VARCHAR(2000),next_attempt_at TIMESTAMP,delivered_at TIMESTAMP,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(endpoint_id,event_id),FOREIGN KEY(endpoint_id) REFERENCES webhook_endpoints(id) ON DELETE CASCADE,FOREIGN KEY(event_id) REFERENCES integration_events(id) ON DELETE CASCADE,CHECK(status IN ('PENDING','DELIVERED','FAILED')))");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_webhook_endpoint_active ON webhook_endpoints(active,partner_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_webhook_subscription_event ON webhook_subscriptions(event_type,active)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_webhook_delivery_status ON webhook_deliveries(status,next_attempt_at)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_integration_partner_scope ON integration_partners(company_id,branch_id,unit_id)");
            // Phase 78: secure webhook delivery hardening and partner operations
            ensureColumn(statement, "webhook_endpoints", "secret_ciphertext", "TEXT");
            ensureColumn(statement, "webhook_endpoints", "secret_iv", "VARCHAR(64)");
            ensureColumn(statement, "webhook_endpoints", "signing_version", "VARCHAR(10) NOT NULL DEFAULT 'v1'");
            ensureColumn(statement, "webhook_endpoints", "max_attempts", "INTEGER NOT NULL DEFAULT 8");
            ensureColumn(statement, "webhook_endpoints", "timeout_seconds", "INTEGER NOT NULL DEFAULT 10");
            ensureColumn(statement, "webhook_deliveries", "last_attempt_at", "TIMESTAMP");
            ensureColumn(statement, "webhook_deliveries", "dead_lettered_at", "TIMESTAMP");
            ensureColumn(statement, "webhook_deliveries", "idempotency_key", "VARCHAR(120)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_webhook_delivery_retry ON webhook_deliveries(status,next_attempt_at,attempts)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_webhook_delivery_dead ON webhook_deliveries(dead_lettered_at)");

            // Phase 79: Advanced Supply Chain Planning & Demand Forecasting
            statement.execute("CREATE TABLE IF NOT EXISTS scm_demand_forecasts(id INTEGER PRIMARY KEY AUTOINCREMENT,item_id INTEGER NOT NULL,period_start DATE NOT NULL,forecast_qty NUMERIC NOT NULL DEFAULT 0,source VARCHAR(40) NOT NULL DEFAULT 'MANUAL',confidence NUMERIC NOT NULL DEFAULT 1,company_id INTEGER,branch_id INTEGER,unit_id INTEGER,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE TABLE IF NOT EXISTS scm_reorder_policies(id INTEGER PRIMARY KEY AUTOINCREMENT,item_id INTEGER NOT NULL,warehouse_id INTEGER,safety_stock NUMERIC NOT NULL DEFAULT 0,reorder_point NUMERIC NOT NULL DEFAULT 0,reorder_qty NUMERIC NOT NULL DEFAULT 1,lead_time_days INTEGER NOT NULL DEFAULT 0,active INTEGER NOT NULL DEFAULT 1,company_id INTEGER,branch_id INTEGER,unit_id INTEGER,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(item_id,warehouse_id,company_id))");
            statement.execute("CREATE TABLE IF NOT EXISTS scm_supply_plans(id INTEGER PRIMARY KEY AUTOINCREMENT,plan_no VARCHAR(80) NOT NULL UNIQUE,start_date DATE NOT NULL,end_date DATE NOT NULL,status VARCHAR(30) NOT NULL DEFAULT 'GENERATED',generated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,total_demand NUMERIC NOT NULL DEFAULT 0,total_planned NUMERIC NOT NULL DEFAULT 0,company_id INTEGER,branch_id INTEGER,unit_id INTEGER)");
            statement.execute("CREATE TABLE IF NOT EXISTS scm_supply_plan_lines(id INTEGER PRIMARY KEY AUTOINCREMENT,plan_id INTEGER NOT NULL,item_id INTEGER NOT NULL,warehouse_id INTEGER,demand_qty NUMERIC NOT NULL DEFAULT 0,on_hand_qty NUMERIC NOT NULL DEFAULT 0,projected_qty NUMERIC NOT NULL DEFAULT 0,planned_qty NUMERIC NOT NULL DEFAULT 0,action VARCHAR(30) NOT NULL,reason VARCHAR(500),company_id INTEGER,branch_id INTEGER,unit_id INTEGER,FOREIGN KEY(plan_id) REFERENCES scm_supply_plans(id) ON DELETE CASCADE)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_scm_forecast_item_period ON scm_demand_forecasts(item_id,period_start)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_scm_policy_item ON scm_reorder_policies(item_id,active)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_scm_plan_scope ON scm_supply_plans(company_id,branch_id,unit_id,status)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_scm_plan_line_plan ON scm_supply_plan_lines(plan_id,planned_qty DESC)");
            // Phase 83: Advanced MRP & Production Planning
            statement.execute("CREATE TABLE IF NOT EXISTS prod_work_centers(id INTEGER PRIMARY KEY AUTOINCREMENT,code VARCHAR(80) NOT NULL UNIQUE,name VARCHAR(180) NOT NULL,daily_minutes NUMERIC NOT NULL DEFAULT 480,active INTEGER NOT NULL DEFAULT 1,company_id INTEGER,branch_id INTEGER,unit_id INTEGER,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE TABLE IF NOT EXISTS prod_schedules(id INTEGER PRIMARY KEY AUTOINCREMENT,work_order_id INTEGER NOT NULL,work_center_id INTEGER NOT NULL,operation VARCHAR(180) NOT NULL,start_date DATE NOT NULL,end_date DATE NOT NULL,minutes NUMERIC NOT NULL DEFAULT 0,status VARCHAR(30) NOT NULL DEFAULT 'PLANNED',company_id INTEGER,branch_id INTEGER,unit_id INTEGER,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id),FOREIGN KEY(work_center_id) REFERENCES prod_work_centers(id))");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_prod_wc_active ON prod_work_centers(active,code)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_prod_schedule_wc_date ON prod_schedules(work_center_id,start_date,status)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_prod_schedule_wo ON prod_schedules(work_order_id,start_date)");
            // Phase 84: Predictive Intelligence & Anomaly Detection
            statement.execute("CREATE TABLE IF NOT EXISTS ai_forecasts(id INTEGER PRIMARY KEY AUTOINCREMENT,category VARCHAR(40) NOT NULL,metric VARCHAR(220) NOT NULL,period VARCHAR(40) NOT NULL,actual NUMERIC NOT NULL DEFAULT 0,predicted NUMERIC NOT NULL DEFAULT 0,lower_bound NUMERIC NOT NULL DEFAULT 0,upper_bound NUMERIC NOT NULL DEFAULT 0,confidence NUMERIC NOT NULL DEFAULT 0,method VARCHAR(80) NOT NULL,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE TABLE IF NOT EXISTS ai_anomalies(id INTEGER PRIMARY KEY AUTOINCREMENT,category VARCHAR(40) NOT NULL,title VARCHAR(300) NOT NULL,detail VARCHAR(1600) NOT NULL,score NUMERIC NOT NULL DEFAULT 0,severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',resolved INTEGER NOT NULL DEFAULT 0,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_ai_forecast_category ON ai_forecasts(category,period)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_ai_anomaly_open ON ai_anomalies(resolved,score DESC,created_at DESC)");
            // Finish the schema after all compatibility migrations are in place.
            // This prevents CREATE INDEX statements from failing on legacy tables.
            for (String query : schemaStatements) {
                String upper = query.toUpperCase(java.util.Locale.ROOT);
                if (!upper.startsWith("CREATE TABLE")) statement.execute(query);
            }
            // Phase 73: Enterprise Master Data Management
            statement.execute("CREATE TABLE IF NOT EXISTS mdm_master_records(id INTEGER PRIMARY KEY AUTOINCREMENT,master_type VARCHAR(50) NOT NULL,source_table VARCHAR(80) NOT NULL,source_id INTEGER NOT NULL,code VARCHAR(120),name VARCHAR(240),normalized_name VARCHAR(240),status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',company_id INTEGER,branch_id INTEGER,unit_id INTEGER,updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(master_type,source_table,source_id))");
            statement.execute("CREATE TABLE IF NOT EXISTS mdm_aliases(id INTEGER PRIMARY KEY AUTOINCREMENT,master_record_id INTEGER NOT NULL,alias VARCHAR(240) NOT NULL,normalized_alias VARCHAR(240) NOT NULL,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(master_record_id,normalized_alias),FOREIGN KEY(master_record_id) REFERENCES mdm_master_records(id) ON DELETE CASCADE)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_mdm_type_name ON mdm_master_records(master_type,normalized_name)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_mdm_code ON mdm_master_records(master_type,code)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_mdm_scope ON mdm_master_records(company_id,branch_id,unit_id)");
            // Phase 72: Enterprise Integration Hub / durable event outbox
            statement.execute("CREATE TABLE IF NOT EXISTS integration_events(id INTEGER PRIMARY KEY AUTOINCREMENT,event_type VARCHAR(120) NOT NULL,entity VARCHAR(120) NOT NULL,entity_id INTEGER,actor VARCHAR(120),occurred_at TIMESTAMP NOT NULL,status VARCHAR(20) NOT NULL DEFAULT 'PENDING',attempts INTEGER NOT NULL DEFAULT 0,last_error VARCHAR(2000),processed_at TIMESTAMP,company_id INTEGER,branch_id INTEGER,unit_id INTEGER,correlation_id VARCHAR(80) NOT NULL UNIQUE,CHECK(status IN ('PENDING','DELIVERED','FAILED')))" );
            statement.execute("CREATE INDEX IF NOT EXISTS idx_integration_events_status ON integration_events(status,occurred_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_integration_events_entity ON integration_events(entity,entity_id,occurred_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_integration_events_scope ON integration_events(company_id,branch_id,unit_id,occurred_at DESC)");
            // Phase 71: Enterprise Notification Center
            ensureColumn(statement, "notifications", "category", "VARCHAR(60) NOT NULL DEFAULT 'GENERAL'");
            ensureColumn(statement, "notifications", "due_at", "TIMESTAMP");
            ensureColumn(statement, "notifications", "action_key", "VARCHAR(180)");
            ensureColumn(statement, "notifications", "snooze_until", "TIMESTAMP");
            ensureColumn(statement, "notifications", "auto_generated", "INTEGER NOT NULL DEFAULT 1");
            ensureColumn(statement, "notifications", "company_id", "INTEGER");
            ensureColumn(statement, "notifications", "branch_id", "INTEGER");
            ensureColumn(statement, "notifications", "unit_id", "INTEGER");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_notifications_due ON notifications(recipient,read_flag,severity,due_at)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_notifications_category ON notifications(recipient,category,created_at DESC)");
            // Phase 70: Approval Matrix + SLA + Delegation
            ensureColumn(statement, "wf_workflow_steps", "sla_hours", "INTEGER NOT NULL DEFAULT 24");
            ensureColumn(statement, "wf_workflow_steps", "delegate_role", "VARCHAR(120)");
            ensureColumn(statement, "wf_requests", "priority", "VARCHAR(20) NOT NULL DEFAULT 'NORMAL'");
            ensureColumn(statement, "wf_requests", "due_at", "TIMESTAMP");
            ensureColumn(statement, "wf_requests", "delegated_to", "VARCHAR(120)");
            ensureColumn(statement, "wf_requests", "escalated", "INTEGER NOT NULL DEFAULT 0");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_wf_requests_due ON wf_requests(status,due_at,escalated)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_wf_steps_role ON wf_workflow_steps(workflow_id,seq,role_name,delegate_role)");
            // Legacy compatibility: normalize ALL tables whose migrations reference
            // conventional numeric ids BEFORE executing any query that can mention .id.
            // Some early databases used natural/composite keys, so CREATE TABLE IF NOT EXISTS
            // cannot retrofit the expected id column.
            String[] earlyIdTables={
                "projects","prod_boms","prod_work_orders","project_financials",
                "project_tasks","project_milestones","project_expenses","project_contracts",
                "prod_bom_lines","prod_routings","prod_material_reservations","prod_transactions",
                "prod_scrap","prod_cost_sheets","prod_cost_postings","prod_cost_components","prod_cost_standards"
            };
            for(String table:earlyIdTables) ensureIntegerId(statement,table);
            statement.executeUpdate("INSERT OR IGNORE INTO project_financials(project_id,budget,actual_cost) SELECT id,0,0 FROM projects");
            // Phase 77.6: production legacy-table compatibility. Some older databases
            // created prod_work_orders before BOM linkage was introduced. Because
            // CREATE TABLE IF NOT EXISTS never changes an existing SQLite table,
            // explicitly add the columns required by the current production module.
            ensureColumn(statement, "prod_work_orders", "order_no", "VARCHAR(60)");
            ensureColumn(statement, "prod_work_orders", "bom_id", "INTEGER");
            ensureColumn(statement, "prod_work_orders", "produced_qty", "NUMERIC NOT NULL DEFAULT 0");
            ensureColumn(statement, "prod_work_orders", "created_at", "TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP");
            if (hasColumn(statement, "prod_work_orders", "work_order_no")) {
                statement.executeUpdate("UPDATE prod_work_orders SET order_no=COALESCE(NULLIF(order_no,''),work_order_no) WHERE work_order_no IS NOT NULL");
            }
            statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_prod_work_orders_order_no ON prod_work_orders(order_no) WHERE order_no IS NOT NULL");
            // For legacy orders, infer the active BOM when there is exactly one active BOM
            // for the same product. Ambiguous orders remain NULL and can be linked later.
            statement.executeUpdate("UPDATE prod_work_orders SET bom_id=(SELECT b.id FROM prod_boms b WHERE b.product_item_id=prod_work_orders.product_item_id AND b.active=1 ORDER BY b.id DESC LIMIT 1) WHERE bom_id IS NULL");
            String[] scopeTables={
                "erp_records","fin_accounts","fin_journal_entries","fin_journal_lines","fin_fiscal_periods","fin_cash_accounts",
                "inv_warehouses","inv_items","inv_stock_movements","inv_stock_balances",
                "proc_suppliers","proc_purchase_orders","proc_purchase_order_lines","proc_goods_receipts","proc_purchase_requests","proc_supplier_quotes",
                "sales_customers","sales_orders","sales_order_lines","sales_invoices",
                "prod_boms","prod_bom_lines","prod_routings","prod_work_orders","prod_material_reservations","prod_transactions","prod_scrap","prod_cost_sheets","prod_cost_postings","prod_cost_standards","prod_cost_components","prod_work_centers","prod_schedules",
                "hr_employees","hr_attendance","hr_leave_requests","hr_payroll",
                "crm_contacts","crm_leads","crm_opportunities","crm_activities",
                "maintenance_assets","maintenance_work_orders","maintenance_schedules","maintenance_downtime","maintenance_part_usage","maintenance_cost_postings","maintenance_asset_fixed_links",
                "fixed_assets","asset_depreciation",
                "quality_inspections","quality_nonconformances","quality_ncr","quality_quarantine","quality_capa",
                "projects","project_tasks","project_financials","project_milestones","project_expenses","project_contracts",
                "wf_requests","wf_actions",
                "doc_documents","doc_versions"
            };
            // Normalize legacy scoped tables before creating parent/child triggers.
            // Some early versions used natural/composite keys (for example
            // project_financials(project_id)) instead of a conventional id column.
            // The scope trigger layer needs a stable row key, so backfill id from
            // SQLite rowid before any trigger references NEW.id / c.id.
            for(String table:scopeTables){
                ensureIntegerId(statement,table);
                ensureColumn(statement,table,"company_id","INTEGER");
                ensureColumn(statement,table,"branch_id","INTEGER");
                ensureColumn(statement,table,"unit_id","INTEGER");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_"+table+"_scope ON "+table+"(company_id,branch_id,unit_id)");
            }
            // Backfill child scopes from their authoritative parent/header records.
            String[][] parentMap={
                {"fin_journal_lines","entry_id","fin_journal_entries"},
                {"inv_stock_movements","warehouse_id","inv_warehouses"}, {"inv_stock_balances","warehouse_id","inv_warehouses"},
                {"proc_purchase_orders","supplier_id","proc_suppliers"}, {"proc_purchase_order_lines","purchase_order_id","proc_purchase_orders"},
                {"proc_goods_receipts","purchase_order_id","proc_purchase_orders"}, {"proc_supplier_quotes","supplier_id","proc_suppliers"},
                {"sales_orders","customer_id","sales_customers"}, {"sales_order_lines","sales_order_id","sales_orders"}, {"sales_invoices","sales_order_id","sales_orders"},
                {"hr_attendance","employee_id","hr_employees"}, {"hr_leave_requests","employee_id","hr_employees"}, {"hr_payroll","employee_id","hr_employees"},
                {"crm_opportunities","customer_id","sales_customers"},
                {"maintenance_work_orders","asset_id","maintenance_assets"}, {"maintenance_schedules","asset_id","maintenance_assets"}, {"maintenance_downtime","asset_id","maintenance_assets"},
                {"maintenance_part_usage","work_order_id","maintenance_work_orders"}, {"maintenance_cost_postings","work_order_id","maintenance_work_orders"},
                {"maintenance_asset_fixed_links","maintenance_asset_id","maintenance_assets"},
                {"asset_depreciation","asset_id","fixed_assets"},
                {"quality_quarantine","ncr_id","quality_ncr"}, {"quality_capa","ncr_id","quality_ncr"},
                {"project_tasks","project_id","projects"}, {"project_financials","project_id","projects"}, {"project_milestones","project_id","projects"}, {"project_expenses","project_id","projects"}, {"project_contracts","project_id","projects"},
                {"wf_actions","request_id","wf_requests"},
                {"doc_versions","document_id","doc_documents"},
                {"prod_schedules","work_order_id","prod_work_orders"}, {"prod_bom_lines","bom_id","prod_boms"}, {"prod_routings","bom_id","prod_boms"}, {"prod_work_orders","bom_id","prod_boms"},
                {"prod_material_reservations","work_order_id","prod_work_orders"}, {"prod_transactions","work_order_id","prod_work_orders"}, {"prod_scrap","work_order_id","prod_work_orders"},
                {"prod_cost_sheets","work_order_id","prod_work_orders"}, {"prod_cost_postings","work_order_id","prod_work_orders"}, {"prod_cost_components","work_order_id","prod_work_orders"}, {"prod_cost_standards","bom_id","prod_boms"}
            };
            for(String[] m:parentMap){
                String child=m[0], fk=m[1], parent=m[2];
                statement.executeUpdate("UPDATE "+child+" SET company_id=(SELECT company_id FROM "+parent+" p WHERE p.id="+child+"."+fk+"), branch_id=(SELECT branch_id FROM "+parent+" p WHERE p.id="+child+"."+fk+"), unit_id=(SELECT unit_id FROM "+parent+" p WHERE p.id="+child+"."+fk+") WHERE company_id IS NULL AND "+fk+" IS NOT NULL");
                String trig="trg_scope_"+child+"_"+fk;
                statement.execute("DROP TRIGGER IF EXISTS "+trig);
                statement.execute("CREATE TRIGGER "+trig+" AFTER INSERT ON "+child+" FOR EACH ROW WHEN NEW."+fk+" IS NOT NULL BEGIN " +
                    "UPDATE "+child+" SET company_id=(SELECT company_id FROM "+parent+" p WHERE p.id=NEW."+fk+"), branch_id=(SELECT branch_id FROM "+parent+" p WHERE p.id=NEW."+fk+"), unit_id=(SELECT unit_id FROM "+parent+" p WHERE p.id=NEW."+fk+") WHERE id=NEW.id AND NEW.company_id IS NULL; " +
                    "SELECT CASE WHEN EXISTS(SELECT 1 FROM "+parent+" p WHERE p.id=NEW."+fk+" AND (SELECT company_id FROM "+child+" c WHERE c.id=NEW.id) IS NOT p.company_id) THEN RAISE(ABORT,'Scope mismatch') END; END");
            }
        }
    }

    /**
     * Ensures a legacy SQLite table has the conventional numeric id used by
     * current repositories, indexes and foreign-key expressions. Existing rows
     * are preserved by backfilling the new column from SQLite rowid.
     */
    private static void ensureIntegerId(Statement statement, String table) throws SQLException {
        if (!tableExists(statement, table)) return;
        if (hasColumn(statement, table, "id")) return;
        statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN id INTEGER");
        statement.executeUpdate("UPDATE " + table + " SET id=rowid WHERE id IS NULL");
        statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_" + table + "_legacy_id ON " + table + "(id)");
    }

    private static boolean tableExists(Statement statement, String table) throws SQLException {
        try (PreparedStatement ps = statement.getConnection().prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?")) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static boolean hasColumn(Statement statement, String table, String column) throws SQLException {
        try (ResultSet rs = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) if (column.equalsIgnoreCase(rs.getString("name"))) return true;
        }
        return false;
    }

    private static void ensureColumn(Statement statement, String table, String column, String definition) throws SQLException {
        try (ResultSet rs = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return;
            }
        }
        statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }
}
