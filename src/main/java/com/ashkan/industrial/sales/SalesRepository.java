package com.ashkan.industrial.sales;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class SalesRepository {
    private final SecurityContext security;

    public SalesRepository(SecurityContext security) { this.security = security; }
    private void require(String permission) { if (security == null || !security.can(permission)) throw new SecurityException("Permission denied: " + permission); }

    public record Customer(long id, String code, String name, String phone, boolean active) {}
    public record SalesOrder(long id, String orderNo, String customer, String orderDate, String status, double totalAmount) {}
    public record OrderLine(long id, long orderId, long itemId, String item, double quantity, double unitPrice, double lineTotal) {}
    public record Invoice(long id, String invoiceNo, String orderNo, String customer, String invoiceDate, String status, double totalAmount) {}

    public List<Customer> customers() throws SQLException {
        require("SALES_VIEW");
        List<Customer> out = new ArrayList<>();
        String sql = "select id,code,name,coalesce(phone,''),active from sales_customers order by name";
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement(sql); ResultSet r = p.executeQuery()) {
            while (r.next()) out.add(new Customer(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getBoolean(5)));
        }
        return out;
    }

    public long createCustomer(String code, String name, String phone) throws SQLException {
        require("SALES_MANAGE");
        if (code == null || code.isBlank() || name == null || name.isBlank()) throw new IllegalArgumentException("کد و نام مشتری الزامی است");
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement("insert into sales_customers(code,name,phone,active) values(?,?,?,1)", Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, code.trim()); p.setString(2, name.trim()); p.setString(3, phone == null ? "" : phone.trim());
            p.executeUpdate();
            try (ResultSet r = p.getGeneratedKeys()) { r.next(); return r.getLong(1); }
        }
    }

    public List<SalesOrder> orders() throws SQLException {
        require("SALES_VIEW");
        List<SalesOrder> out = new ArrayList<>();
        String sql = "select o.id,o.order_no,c.name,o.order_date,o.status,o.total_amount from sales_orders o join sales_customers c on c.id=o.customer_id order by o.id desc";
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement(sql); ResultSet r = p.executeQuery()) {
            while (r.next()) out.add(new SalesOrder(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getDouble(6)));
        }
        return out;
    }

    public long createOrder(String orderNo, long customerId, LocalDate date) throws SQLException {
        require("SALES_MANAGE");
        if (orderNo == null || orderNo.isBlank()) throw new IllegalArgumentException("شماره سفارش الزامی است");
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement("insert into sales_orders(order_no,customer_id,order_date,status,total_amount) values(?,?,?,'DRAFT',0)", Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, orderNo.trim()); p.setLong(2, customerId); p.setString(3, (date == null ? LocalDate.now() : date).toString());
            p.executeUpdate();
            try (ResultSet r = p.getGeneratedKeys()) { r.next(); return r.getLong(1); }
        }
    }

    public long addOrderLine(long orderId, long itemId, double quantity, double unitPrice) throws SQLException {
        require("SALES_MANAGE");
        if (quantity <= 0) throw new IllegalArgumentException("مقدار باید بیشتر از صفر باشد");
        if (unitPrice < 0) throw new IllegalArgumentException("قیمت نمی‌تواند منفی باشد");
        try (Connection c = Database.open()) {
            c.setAutoCommit(false);
            try {
                double total = quantity * unitPrice;
                long id;
                try (PreparedStatement p = c.prepareStatement("insert into sales_order_lines(sales_order_id,item_id,quantity,unit_price,line_total) values(?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                    p.setLong(1, orderId); p.setLong(2, itemId); p.setDouble(3, quantity); p.setDouble(4, unitPrice); p.setDouble(5, total); p.executeUpdate();
                    try (ResultSet r = p.getGeneratedKeys()) { r.next(); id = r.getLong(1); }
                }
                try (PreparedStatement p = c.prepareStatement("update sales_orders set total_amount=(select coalesce(sum(line_total),0) from sales_order_lines where sales_order_id=?) where id=?")) {
                    p.setLong(1, orderId); p.setLong(2, orderId); p.executeUpdate();
                }
                c.commit(); return id;
            } catch (Exception e) { try { c.rollback(); } catch (SQLException ignored) {} if (e instanceof SQLException se) throw se; if (e instanceof RuntimeException re) throw re; throw new SQLException(e); }
            finally { c.setAutoCommit(true); }
        }
    }

    public List<OrderLine> orderLines(long orderId) throws SQLException {
        require("SALES_VIEW");
        List<OrderLine> out = new ArrayList<>();
        String sql = "select l.id,l.sales_order_id,l.item_id,i.name,l.quantity,l.unit_price,l.line_total from sales_order_lines l join inv_items i on i.id=l.item_id where l.sales_order_id=? order by l.id";
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, orderId);
            try (ResultSet r = p.executeQuery()) { while (r.next()) out.add(new OrderLine(r.getLong(1),r.getLong(2),r.getLong(3),r.getString(4),r.getDouble(5),r.getDouble(6),r.getDouble(7))); }
        }
        return out;
    }

    public List<Invoice> invoices() throws SQLException {
        require("SALES_VIEW");
        List<Invoice> out = new ArrayList<>();
        String sql = "select i.id,i.invoice_no,coalesce(o.order_no,''),c.name,i.invoice_date,i.status,i.total_amount from sales_invoices i join sales_customers c on c.id=i.customer_id left join sales_orders o on o.id=i.sales_order_id order by i.id desc";
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement(sql); ResultSet r = p.executeQuery()) {
            while (r.next()) out.add(new Invoice(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getDouble(7)));
        }
        return out;
    }

    public long createInvoice(String invoiceNo, long customerId, Long orderId, LocalDate date, double totalAmount) throws SQLException {
        require("SALES_MANAGE");
        if (invoiceNo == null || invoiceNo.isBlank()) throw new IllegalArgumentException("شماره فاکتور الزامی است");
        if (totalAmount < 0) throw new IllegalArgumentException("مبلغ نمی‌تواند منفی باشد");
        try (Connection c = Database.open(); PreparedStatement p = c.prepareStatement("insert into sales_invoices(invoice_no,customer_id,sales_order_id,invoice_date,status,total_amount) values(?,?,?,?, 'DRAFT',?)", Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, invoiceNo.trim()); p.setLong(2, customerId); if (orderId == null) p.setNull(3, Types.INTEGER); else p.setLong(3, orderId); p.setString(4, (date == null ? LocalDate.now() : date).toString()); p.setDouble(5, totalAmount); p.executeUpdate();
            try (ResultSet r = p.getGeneratedKeys()) { r.next(); return r.getLong(1); }
        }
    }

    public void confirmOrderAndIssueStock(long orderId, long warehouseId) throws SQLException {
        require("SALES_MANAGE");
        try (Connection c = Database.open()) {
            c.setAutoCommit(false);
            try {
                List<long[]> lines = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("select item_id,quantity from sales_order_lines where sales_order_id=?")) {
                    p.setLong(1, orderId);
                    try (ResultSet r = p.executeQuery()) { while (r.next()) lines.add(new long[]{r.getLong(1), Double.doubleToLongBits(r.getDouble(2))}); }
                }
                if (lines.isEmpty()) throw new IllegalArgumentException("سفارش حداقل یک قلم نیاز دارد");
                for (long[] line : lines) {
                    long itemId = line[0]; double qty = Double.longBitsToDouble(line[1]);
                    double current = 0;
                    try (PreparedStatement p = c.prepareStatement("select quantity from inv_stock_balances where warehouse_id=? and item_id=?")) { p.setLong(1, warehouseId); p.setLong(2,itemId); try(ResultSet r=p.executeQuery()){ if(r.next()) current=r.getDouble(1); } }
                    if (current < qty) throw new IllegalArgumentException("موجودی کافی برای یکی از اقلام سفارش وجود ندارد");
                    double next = current - qty;
                    try (PreparedStatement p = c.prepareStatement("insert into inv_stock_movements(warehouse_id,item_id,movement_type,quantity,note) values(?,?,?,?,?)")) { p.setLong(1,warehouseId);p.setLong(2,itemId);p.setString(3,"ISSUE");p.setDouble(4,qty);p.setString(5,"خروج فروش سفارش #"+orderId);p.executeUpdate(); }
                    try (PreparedStatement p = c.prepareStatement("insert into inv_stock_balances(warehouse_id,item_id,quantity) values(?,?,?) on conflict(warehouse_id,item_id) do update set quantity=excluded.quantity")) { p.setLong(1,warehouseId);p.setLong(2,itemId);p.setDouble(3,next);p.executeUpdate(); }
                }
                try (PreparedStatement p = c.prepareStatement("update sales_orders set status='CONFIRMED' where id=?")) { p.setLong(1,orderId); p.executeUpdate(); }
                c.commit();
            } catch(Exception e){ try{c.rollback();}catch(SQLException ignored){} if(e instanceof SQLException se)throw se; if(e instanceof RuntimeException re)throw re; throw new SQLException(e); }
            finally { c.setAutoCommit(true); }
        }
    }
}
