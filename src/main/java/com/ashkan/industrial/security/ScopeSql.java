package com.ashkan.industrial.security;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Phase 67: centralized SQL row-scope enforcement for SQLite-backed ERP data access. */
public final class ScopeSql {
    private ScopeSql() {}

    private static final Set<String> SCOPED = Set.of(
        "erp_records","fin_accounts","fin_journal_entries","fin_journal_lines","fin_cash_accounts","fin_fiscal_periods",
        "inv_warehouses","inv_items","inv_stock_movements","inv_stock_balances",
        "proc_suppliers","proc_purchase_orders","proc_purchase_order_lines","proc_goods_receipts","proc_purchase_requests","proc_supplier_quotes",
        "sales_customers","sales_orders","sales_order_lines","sales_invoices",
        "prod_boms","prod_bom_lines","prod_routings","prod_work_orders","prod_material_reservations","prod_transactions","prod_scrap","prod_cost_sheets","prod_cost_postings","prod_cost_standards","prod_cost_components",
        "hr_employees","hr_attendance","hr_leave_requests","hr_payroll",
        "crm_contacts","crm_leads","crm_opportunities","crm_activities",
        "maintenance_assets","maintenance_work_orders","maintenance_schedules","maintenance_downtime","maintenance_part_usage","maintenance_cost_postings","maintenance_asset_fixed_links",
        "fixed_assets","asset_depreciation",
        "quality_inspections","quality_nonconformances","quality_ncr","quality_quarantine","quality_capa",
        "projects","project_tasks","project_financials","project_milestones","project_expenses","project_contracts",
        "wf_requests","wf_actions",
        "doc_documents","doc_versions","scm_demand_forecasts","scm_reorder_policies","scm_supply_plans","scm_supply_plan_lines"
    );
    private static final Pattern FROM = Pattern.compile("\\bfrom\\s+([A-Za-z_][A-Za-z0-9_]*)(?:\\s+(?:as\\s+)?([A-Za-z_][A-Za-z0-9_]*))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern UPDATE = Pattern.compile("\\bupdate\\s+([A-Za-z_][A-Za-z0-9_]*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DELETE = Pattern.compile("\\bdelete\\s+from\\s+([A-Za-z_][A-Za-z0-9_]*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern INSERT = Pattern.compile("\\binsert\\s+into\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\(([^)]*)\\)\\s*values\\s*\\(([^)]*)\\)", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    public static String apply(String sql, SecurityContext ctx) {
        if (sql == null || ctx == null || ctx.isSuperAdmin()) return sql;
        String trimmed = sql.trim();
        if (trimmed.isEmpty()) return sql;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("insert")) return applyInsert(trimmed, ctx);
        if (lower.startsWith("select") || lower.startsWith("with")) return applyRead(trimmed, ctx);
        if (lower.startsWith("update")) return applyUpdate(trimmed, ctx);
        if (lower.startsWith("delete")) return applyDelete(trimmed, ctx);
        return sql;
    }

    private static String applyRead(String sql, SecurityContext ctx) {
        Matcher m = FROM.matcher(sql);
        while (m.find()) {
            String table = m.group(1).toLowerCase(Locale.ROOT);
            if (!SCOPED.contains(table)) continue;
            String alias = m.group(2);
            if (alias == null || isSqlKeyword(alias)) alias = table;
            return addPredicate(sql, alias, predicate(ctx, alias));
        }
        return sql;
    }

    private static String applyUpdate(String sql, SecurityContext ctx) {
        Matcher m = UPDATE.matcher(sql);
        if (!m.find()) return sql;
        String table = m.group(1).toLowerCase(Locale.ROOT);
        if (!SCOPED.contains(table)) return sql;
        return addPredicate(sql, table, predicate(ctx, table));
    }

    private static String applyDelete(String sql, SecurityContext ctx) {
        Matcher m = DELETE.matcher(sql);
        if (!m.find()) return sql;
        String table = m.group(1).toLowerCase(Locale.ROOT);
        if (!SCOPED.contains(table)) return sql;
        return addPredicate(sql, table, predicate(ctx, table));
    }

    private static String applyInsert(String sql, SecurityContext ctx) {
        Matcher m = INSERT.matcher(sql);
        if (!m.find()) {
            // INSERT...SELECT statements are protected by parent-scope triggers in Database.initialize().
            return sql;
        }
        String table = m.group(1).toLowerCase(Locale.ROOT);
        if (!SCOPED.contains(table)) return sql;
        String cols = m.group(2);
        String lc = cols.toLowerCase(Locale.ROOT);
        if (ctx.companyId() == null) throw new SecurityException("Scope شرکت برای ثبت داده مشخص نشده است");
        List<String> missing = new ArrayList<>();
        List<String> values = new ArrayList<>();
        if (!lc.contains("company_id")) { missing.add("company_id"); values.add(literal(ctx.companyId())); }
        if (!lc.contains("branch_id")) { missing.add("branch_id"); values.add(literal(ctx.branchId())); }
        if (!lc.contains("unit_id")) { missing.add("unit_id"); values.add(literal(ctx.unitId())); }
        if (missing.isEmpty()) return sql;
        StringBuilder out = new StringBuilder(sql);
        int valuesEnd = m.end(3);
        out.insert(valuesEnd, "," + String.join(",", values));
        out.insert(m.end(2), "," + String.join(",", missing));
        return out.toString();
    }

    private static String addPredicate(String sql, String alias, String predicate) {
        String lower = sql.toLowerCase(Locale.ROOT);
        int order = indexOfTopLevel(lower, " order by ");
        int group = indexOfTopLevel(lower, " group by ");
        int having = indexOfTopLevel(lower, " having ");
        int limit = indexOfTopLevel(lower, " limit ");
        int offset = indexOfTopLevel(lower, " offset ");
        int cut = sql.length();
        for (int i : new int[]{order, group, having, limit, offset}) if (i >= 0 && i < cut) cut = i;
        String head = sql.substring(0, cut);
        String tail = sql.substring(cut);
        String result = head.toLowerCase(Locale.ROOT).contains(" where ") ? head + " and " + predicate : head + " where " + predicate;
        return result + tail;
    }

    private static boolean containsScopePredicate(String sql, String alias) {
        String l = sql.toLowerCase(Locale.ROOT);
        return l.contains(alias.toLowerCase(Locale.ROOT) + ".company_id") || l.contains("company_id=") || l.contains("company_id =");
    }

    private static String predicate(SecurityContext ctx, String alias) {
        if (ctx.companyId() == null) return "1=0";
        StringBuilder p = new StringBuilder("(").append(alias).append(".company_id=").append(literal(ctx.companyId()));
        if (ctx.branchId() != null) p.append(" and ").append(alias).append(".branch_id=").append(literal(ctx.branchId()));
        if (ctx.unitId() != null) p.append(" and ").append(alias).append(".unit_id=").append(literal(ctx.unitId()));
        return p.append(")").toString();
    }

    private static String literal(Long value) { return value == null ? "NULL" : Long.toString(value); }

    private static boolean isSqlKeyword(String value) {
        return Set.of("where","join","left","right","inner","outer","on","group","order","limit","offset","having","union","set").contains(value.toLowerCase(Locale.ROOT));
    }

    private static int indexOfTopLevel(String sql, String needle) {
        int depth = 0;
        boolean quote = false;
        for (int i=0;i<=sql.length()-needle.length();i++) {
            char ch=sql.charAt(i);
            if(ch=='\'') quote=!quote;
            if(!quote){ if(ch=='(') depth++; else if(ch==')') depth=Math.max(0,depth-1); if(depth==0 && sql.startsWith(needle,i)) return i; }
        }
        return -1;
    }
}
