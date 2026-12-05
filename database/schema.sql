-- Phase 67: runtime ScopeSql enforces Company / Branch / Unit row access.
CREATE TABLE IF NOT EXISTS app_audit(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    actor VARCHAR(100),
    action VARCHAR(80) NOT NULL,
    entity VARCHAR(80) NOT NULL,
    entity_id INTEGER,
    details TEXT,
    scope_company_id INTEGER,
    scope_branch_id INTEGER,
    scope_unit_id INTEGER,
    session_token VARCHAR(255),
    workstation VARCHAR(255),
    before_json TEXT,
    after_json TEXT,
    request_id VARCHAR(80),
    reason VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS erp_records(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    entity_type VARCHAR(40) NOT NULL,
    name VARCHAR(200) NOT NULL,
    company_id INTEGER,
    branch_id INTEGER,
    unit_id INTEGER,
    version INTEGER NOT NULL DEFAULT 0,
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_erp_records_scope ON erp_records(entity_type,company_id,branch_id,unit_id,active);

CREATE TABLE IF NOT EXISTS domain_change_history(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    entity_type VARCHAR(120) NOT NULL,
    entity_id INTEGER NOT NULL,
    action VARCHAR(40) NOT NULL,
    actor VARCHAR(120) NOT NULL,
    changes_json TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_app_audit_created_at ON app_audit(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_app_audit_scope ON app_audit(scope_company_id,scope_branch_id,scope_unit_id);
CREATE INDEX IF NOT EXISTS idx_app_audit_entity ON app_audit(entity,entity_id,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_app_audit_action ON app_audit(action,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_change_history_created_at ON domain_change_history(created_at DESC);

CREATE TABLE IF NOT EXISTS iam_users(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username VARCHAR(80) NOT NULL UNIQUE,
    full_name VARCHAR(160) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    active INTEGER NOT NULL DEFAULT 1,
    failed_login_count INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMP,
    last_login_at TIMESTAMP,
    password_changed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS iam_roles(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255),
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS iam_permissions(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(120) NOT NULL UNIQUE,
    title VARCHAR(180) NOT NULL
);

CREATE TABLE IF NOT EXISTS iam_user_roles(
    user_id INTEGER NOT NULL,
    role_id INTEGER NOT NULL,
    PRIMARY KEY(user_id,role_id),
    FOREIGN KEY(user_id) REFERENCES iam_users(id),
    FOREIGN KEY(role_id) REFERENCES iam_roles(id)
);

CREATE TABLE IF NOT EXISTS iam_role_permissions(
    role_id INTEGER NOT NULL,
    permission_id INTEGER NOT NULL,
    PRIMARY KEY(role_id,permission_id),
    FOREIGN KEY(role_id) REFERENCES iam_roles(id),
    FOREIGN KEY(permission_id) REFERENCES iam_permissions(id)
);

CREATE TABLE IF NOT EXISTS iam_security_events(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username VARCHAR(80),
    event_type VARCHAR(80) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    success INTEGER NOT NULL DEFAULT 1,
    details VARCHAR(500),
    ip_address VARCHAR(80),
    workstation VARCHAR(255),
    session_token VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_security_events_created ON iam_security_events(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_security_events_type ON iam_security_events(event_type,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_security_events_severity ON iam_security_events(severity,created_at DESC);

CREATE TABLE IF NOT EXISTS iam_mfa_settings(
    user_id INTEGER PRIMARY KEY,
    enabled INTEGER NOT NULL DEFAULT 0,
    method VARCHAR(30) NOT NULL DEFAULT 'TOTP',
    enrolled_at TIMESTAMP,
    last_verified_at TIMESTAMP,
    FOREIGN KEY(user_id) REFERENCES iam_users(id)
);

CREATE TABLE IF NOT EXISTS iam_login_attempts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username VARCHAR(80) NOT NULL,
    success INTEGER NOT NULL DEFAULT 0,
    ip_address VARCHAR(80),
    details VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS iam_sessions(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    session_token VARCHAR(120) NOT NULL UNIQUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    revoked INTEGER NOT NULL DEFAULT 0,
    last_seen_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(user_id) REFERENCES iam_users(id)
);

CREATE INDEX IF NOT EXISTS idx_iam_users_active ON iam_users(active);
CREATE INDEX IF NOT EXISTS idx_iam_roles_active ON iam_roles(active);
CREATE INDEX IF NOT EXISTS idx_login_attempts_username ON iam_login_attempts(username,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sessions_user ON iam_sessions(user_id,revoked,expires_at);

CREATE TABLE IF NOT EXISTS erp_modules(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(120) NOT NULL,
    icon VARCHAR(20) NOT NULL,
    category VARCHAR(80) NOT NULL,
    description VARCHAR(400) NOT NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'FOUNDATION',
    sort_order INTEGER NOT NULL DEFAULT 100,
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS fin_accounts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(180) NOT NULL,
    account_type VARCHAR(40) NOT NULL,
    parent_id INTEGER,
    active INTEGER NOT NULL DEFAULT 1,
    FOREIGN KEY(parent_id) REFERENCES fin_accounts(id)
);
CREATE TABLE IF NOT EXISTS fin_journal_entries(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    entry_no VARCHAR(60) NOT NULL UNIQUE,
    entry_date DATE NOT NULL,
    description VARCHAR(500),
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS fin_journal_lines(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    entry_id INTEGER NOT NULL,
    account_id INTEGER NOT NULL,
    debit NUMERIC NOT NULL DEFAULT 0,
    credit NUMERIC NOT NULL DEFAULT 0,
    description VARCHAR(300),
    FOREIGN KEY(entry_id) REFERENCES fin_journal_entries(id),
    FOREIGN KEY(account_id) REFERENCES fin_accounts(id)
);

CREATE TABLE IF NOT EXISTS inv_warehouses(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(180) NOT NULL,
    branch_id INTEGER,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS inv_items(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    sku VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    category VARCHAR(120),
    unit VARCHAR(40) NOT NULL DEFAULT 'EA',
    min_stock NUMERIC NOT NULL DEFAULT 0,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS inv_stock_movements(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    warehouse_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    movement_type VARCHAR(20) NOT NULL,
    quantity NUMERIC NOT NULL,
    note VARCHAR(400),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    CHECK(quantity > 0)
);
CREATE TABLE IF NOT EXISTS inv_stock_balances(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    warehouse_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL DEFAULT 0,
    UNIQUE(warehouse_id,item_id),
    FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id)
);

CREATE TABLE IF NOT EXISTS proc_suppliers(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    phone VARCHAR(80),
    active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS proc_purchase_orders(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    order_no VARCHAR(60) NOT NULL UNIQUE,
    supplier_id INTEGER NOT NULL,
    order_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    total_amount NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(supplier_id) REFERENCES proc_suppliers(id)
);


CREATE TABLE IF NOT EXISTS proc_purchase_order_lines(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    purchase_order_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    unit_price NUMERIC NOT NULL DEFAULT 0,
    line_total NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(purchase_order_id) REFERENCES proc_purchase_orders(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS proc_goods_receipts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    receipt_no VARCHAR(60) NOT NULL UNIQUE,
    purchase_order_id INTEGER,
    warehouse_id INTEGER NOT NULL,
    receipt_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'POSTED',
    FOREIGN KEY(purchase_order_id) REFERENCES proc_purchase_orders(id),
    FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id)
);
CREATE INDEX IF NOT EXISTS idx_proc_receipts_order ON proc_goods_receipts(purchase_order_id,receipt_date);
CREATE INDEX IF NOT EXISTS idx_proc_order_lines_order ON proc_purchase_order_lines(purchase_order_id);

CREATE TABLE IF NOT EXISTS proc_purchase_requests(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    request_no VARCHAR(60) NOT NULL UNIQUE,
    requested_by VARCHAR(160),
    request_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT'
);
CREATE TABLE IF NOT EXISTS proc_supplier_quotes(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    quote_no VARCHAR(60) NOT NULL UNIQUE,
    supplier_id INTEGER NOT NULL,
    quote_date DATE NOT NULL,
    total_amount NUMERIC NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'RECEIVED',
    FOREIGN KEY(supplier_id) REFERENCES proc_suppliers(id)
);
CREATE INDEX IF NOT EXISTS idx_proc_requests_date ON proc_purchase_requests(request_date);
CREATE INDEX IF NOT EXISTS idx_proc_quotes_supplier ON proc_supplier_quotes(supplier_id,quote_date);

CREATE TABLE IF NOT EXISTS sales_customers(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    phone VARCHAR(80),
    active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS sales_orders(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    order_no VARCHAR(60) NOT NULL UNIQUE,
    customer_id INTEGER NOT NULL,
    order_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    total_amount NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(customer_id) REFERENCES sales_customers(id)
);

CREATE TABLE IF NOT EXISTS sales_order_lines(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    sales_order_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    unit_price NUMERIC NOT NULL DEFAULT 0,
    line_total NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(sales_order_id) REFERENCES sales_orders(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    CHECK(quantity > 0),
    CHECK(unit_price >= 0)
);
CREATE INDEX IF NOT EXISTS idx_sales_order_lines_order ON sales_order_lines(sales_order_id);
CREATE TABLE IF NOT EXISTS sales_invoices(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    invoice_no VARCHAR(60) NOT NULL UNIQUE,
    customer_id INTEGER NOT NULL,
    sales_order_id INTEGER,
    invoice_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    total_amount NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(customer_id) REFERENCES sales_customers(id),
    FOREIGN KEY(sales_order_id) REFERENCES sales_orders(id)
);
CREATE INDEX IF NOT EXISTS idx_sales_invoices_customer ON sales_invoices(customer_id,invoice_date);

CREATE TABLE IF NOT EXISTS prod_boms(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(60) NOT NULL UNIQUE,
    product_item_id INTEGER NOT NULL,
    version VARCHAR(30) NOT NULL DEFAULT '1',
    active INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS hr_employees(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    personnel_no VARCHAR(60) NOT NULL UNIQUE,
    full_name VARCHAR(220) NOT NULL,
    national_id VARCHAR(40),
    department VARCHAR(120),
    job_title VARCHAR(120),
    hire_date DATE,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS hr_attendance(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id INTEGER NOT NULL,
    attendance_date DATE NOT NULL,
    check_in TIMESTAMP,
    check_out TIMESTAMP,
    status VARCHAR(30) NOT NULL DEFAULT 'PRESENT',
    FOREIGN KEY(employee_id) REFERENCES hr_employees(id)
);
CREATE TABLE IF NOT EXISTS hr_leave_requests(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id INTEGER NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    leave_type VARCHAR(50) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    FOREIGN KEY(employee_id) REFERENCES hr_employees(id)
);

CREATE TABLE IF NOT EXISTS crm_contacts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    full_name VARCHAR(220) NOT NULL,
    company_name VARCHAR(220),
    phone VARCHAR(80),
    email VARCHAR(180),
    party_type VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    party_id INTEGER NOT NULL DEFAULT 0,
    name VARCHAR(150) NOT NULL DEFAULT '',
    role VARCHAR(100),
    is_primary INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'LEAD',
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS crm_opportunities(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    opportunity_no VARCHAR(60) NOT NULL DEFAULT '',
    customer_id INTEGER NOT NULL DEFAULT 0,
    title VARCHAR(220) NOT NULL,
    contact_id INTEGER,
    amount NUMERIC NOT NULL DEFAULT 0,
    value NUMERIC NOT NULL DEFAULT 0,
    stage VARCHAR(60) NOT NULL DEFAULT 'QUALIFICATION',
    probability VARCHAR(20) NOT NULL DEFAULT '50%',
    expected_date DATE,
    expected_close DATE,
    owner VARCHAR(120),
    FOREIGN KEY(contact_id) REFERENCES crm_contacts(id)
);

CREATE TABLE IF NOT EXISTS quality_inspections(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    inspection_no VARCHAR(60) NOT NULL UNIQUE,
    inspection_type VARCHAR(50) NOT NULL,
    reference_no VARCHAR(80),
    stage VARCHAR(30) NOT NULL DEFAULT 'INCOMING',
    source VARCHAR(30) NOT NULL DEFAULT 'PRODUCTION',
    reference VARCHAR(100),
    item_id INTEGER NOT NULL DEFAULT 0,
    inspector VARCHAR(120),
    result VARCHAR(40) NOT NULL DEFAULT 'PENDING',
    inspected_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS quality_nonconformances(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nc_no VARCHAR(60) NOT NULL UNIQUE,
    title VARCHAR(220) NOT NULL,
    severity VARCHAR(30) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    opened_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS maintenance_assets(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    asset_code VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    location VARCHAR(180),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE'
);
CREATE TABLE IF NOT EXISTS maintenance_work_orders(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_no VARCHAR(60) NOT NULL UNIQUE,
    asset_id INTEGER NOT NULL,
    maintenance_type VARCHAR(50) NOT NULL DEFAULT 'CORRECTIVE',
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    scheduled_date DATE,
    FOREIGN KEY(asset_id) REFERENCES maintenance_assets(id)
);

CREATE TABLE IF NOT EXISTS fixed_assets(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    asset_no VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    acquisition_date DATE,
    acquisition_cost NUMERIC NOT NULL DEFAULT 0,
    useful_life_months INTEGER NOT NULL DEFAULT 60,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE'
);
CREATE TABLE IF NOT EXISTS projects(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project_no VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    manager VARCHAR(160),
    start_date DATE,
    end_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'PLANNED'
);
CREATE TABLE IF NOT EXISTS project_tasks(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id INTEGER NOT NULL,
    title VARCHAR(220) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'TODO',
    progress INTEGER NOT NULL DEFAULT 0,
    due_date DATE,
    owner VARCHAR(120),
    FOREIGN KEY(project_id) REFERENCES projects(id)
);

CREATE INDEX IF NOT EXISTS idx_fin_journal_lines_entry ON fin_journal_lines(entry_id);
CREATE INDEX IF NOT EXISTS idx_inv_stock_item ON inv_stock_balances(item_id);
CREATE INDEX IF NOT EXISTS idx_hr_attendance_employee ON hr_attendance(employee_id,attendance_date);
CREATE INDEX IF NOT EXISTS idx_sales_orders_customer ON sales_orders(customer_id,order_date);
CREATE INDEX IF NOT EXISTS idx_proc_orders_supplier ON proc_purchase_orders(supplier_id,order_date);

INSERT OR IGNORE INTO erp_modules(code,title,icon,category,description,status,sort_order,active) VALUES
('CORE','هسته سازمانی','◈','Core','هویت، نقش‌ها، Permission، Scope، Session و Audit','ACTIVE',10,1),
('FINANCE','حسابداری و مالی','₿','مالی','حسابداری، دفتر کل، اسناد، خزانه، دریافتنی و پرداختنی','FOUNDATION',20,1),
('INVENTORY','انبار و موجودی','▣','زنجیره تأمین','کالا، انبار، موجودی، رسید، حواله و گردش کالا','FOUNDATION',30,1),
('PROCUREMENT','خرید و تدارکات','◫','زنجیره تأمین','تأمین‌کنندگان، استعلام، درخواست خرید، سفارش و رسید خرید','FOUNDATION',40,1),
('SALES','فروش و سفارشات','◇','بازرگانی','مشتری، سفارش فروش، پیش‌فاکتور، فاکتور و دریافت','FOUNDATION',50,1),
('PRODUCTION','تولید و MRP','⚙','عملیات صنعتی','BOM، برنامه‌ریزی، دستور کار، مصرف مواد و محصول تولیدی','FOUNDATION',60,1),
('HR','منابع انسانی و حقوق','♙','منابع انسانی','پرسنل، قرارداد، حضور و غیاب، مرخصی و حقوق و دستمزد','FOUNDATION',70,1),
('CRM','CRM و فروش','◎','ارتباط با مشتری','سرنخ، فرصت، مخاطب، فعالیت و قیف فروش','FOUNDATION',80,1),
('QUALITY','کنترل کیفیت','✓','عملیات صنعتی','بازرسی، عدم انطباق، CAPA و گزارش کیفیت','FOUNDATION',90,1),
('MAINTENANCE','نگهداری و تعمیرات','⚒','عملیات صنعتی','تجهیزات، PM، دستور کار تعمیرات و توقفات','FOUNDATION',100,1),
('ASSETS','دارایی ثابت','▤','مالی','ثبت دارایی، انتقال، استهلاک، واگذاری و اسقاط','FOUNDATION',110,1),
('PROJECTS','پروژه و عملیات','◫','مدیریت','پروژه، وظایف، Milestone، ریسک و هزینه پروژه','FOUNDATION',120,1),
('REPORTS','گزارشات و BI','◉','مدیریت','داشبورد مدیریتی، گزارش‌های مالی و عملیاتی و خروجی‌ها','FOUNDATION',130,1),
('SETTINGS','تنظیمات سازمان','⚙','سیستم','شرکت، شعبه، واحدها، تنظیمات عمومی و پارامترها','FOUNDATION',140,1);

CREATE TABLE IF NOT EXISTS fin_fiscal_periods(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(30) NOT NULL UNIQUE,
    title VARCHAR(120) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    CHECK(end_date >= start_date)
);
CREATE TABLE IF NOT EXISTS fin_cash_accounts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(180) NOT NULL,
    account_kind VARCHAR(30) NOT NULL DEFAULT 'BANK',
    opening_balance NUMERIC NOT NULL DEFAULT 0,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_fin_accounts_parent ON fin_accounts(parent_id);
CREATE INDEX IF NOT EXISTS idx_fin_entries_date ON fin_journal_entries(entry_date,status);
CREATE INDEX IF NOT EXISTS idx_fin_lines_account ON fin_journal_lines(account_id);

CREATE INDEX IF NOT EXISTS idx_inv_movements_item ON inv_stock_movements(item_id,created_at);
CREATE INDEX IF NOT EXISTS idx_inv_movements_warehouse ON inv_stock_movements(warehouse_id,created_at);

CREATE TABLE IF NOT EXISTS hr_payroll(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    period VARCHAR(7) NOT NULL,
    employee_id INTEGER NOT NULL,
    base_salary NUMERIC NOT NULL DEFAULT 0,
    overtime NUMERIC NOT NULL DEFAULT 0,
    deduction NUMERIC NOT NULL DEFAULT 0,
    net_salary NUMERIC NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'CALCULATED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(period, employee_id),
    FOREIGN KEY(employee_id) REFERENCES hr_employees(id)
);
CREATE INDEX IF NOT EXISTS idx_hr_payroll_period ON hr_payroll(period);

CREATE TABLE IF NOT EXISTS prod_boms(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(60) NOT NULL UNIQUE,
    product_item_id INTEGER NOT NULL,
    version VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(product_item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS prod_bom_lines(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    bom_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    scrap_pct NUMERIC NOT NULL DEFAULT 0,
    unit_cost NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(bom_id) REFERENCES prod_boms(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    UNIQUE(bom_id,item_id)
);
CREATE TABLE IF NOT EXISTS prod_routings(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    bom_id INTEGER NOT NULL,
    sequence_no INTEGER NOT NULL,
    operation VARCHAR(160) NOT NULL,
    work_center VARCHAR(120),
    setup_minutes NUMERIC NOT NULL DEFAULT 0,
    run_minutes NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(bom_id) REFERENCES prod_boms(id),
    UNIQUE(bom_id,sequence_no)
);
CREATE TABLE IF NOT EXISTS prod_work_orders(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    order_no VARCHAR(60) NOT NULL UNIQUE,
    bom_id INTEGER NOT NULL,
    product_item_id INTEGER NOT NULL,
    planned_qty NUMERIC NOT NULL,
    produced_qty NUMERIC NOT NULL DEFAULT 0,
    planned_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'PLANNED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(bom_id) REFERENCES prod_boms(id),
    FOREIGN KEY(product_item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS prod_material_reservations(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'RESERVED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS prod_transactions(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    quantity NUMERIC NOT NULL,
    unit_cost NUMERIC NOT NULL DEFAULT 0,
    note VARCHAR(300),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS prod_scrap(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    reason VARCHAR(300),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE INDEX IF NOT EXISTS idx_prod_bom_product ON prod_boms(product_item_id);
CREATE INDEX IF NOT EXISTS idx_prod_work_orders_status ON prod_work_orders(status,planned_date);
CREATE INDEX IF NOT EXISTS idx_prod_reservations_item ON prod_material_reservations(item_id,status);
CREATE INDEX IF NOT EXISTS idx_prod_transactions_wo ON prod_transactions(work_order_id,created_at);


CREATE TABLE IF NOT EXISTS prod_cost_sheets(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL UNIQUE,
    material_cost NUMERIC NOT NULL DEFAULT 0,
    labor_cost NUMERIC NOT NULL DEFAULT 0,
    overhead_cost NUMERIC NOT NULL DEFAULT 0,
    total_cost NUMERIC NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id)
);
CREATE TABLE IF NOT EXISTS prod_cost_postings(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL UNIQUE,
    journal_entry_id INTEGER NOT NULL,
    amount NUMERIC NOT NULL,
    posted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id),
    FOREIGN KEY(journal_entry_id) REFERENCES fin_journal_entries(id)
);
CREATE INDEX IF NOT EXISTS idx_prod_cost_sheets_wo ON prod_cost_sheets(work_order_id);
CREATE INDEX IF NOT EXISTS idx_prod_cost_postings_wo ON prod_cost_postings(work_order_id);

CREATE TABLE IF NOT EXISTS prod_cost_standards(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    bom_id INTEGER NOT NULL UNIQUE,
    labor_rate_per_minute NUMERIC NOT NULL DEFAULT 0,
    overhead_rate_per_minute NUMERIC NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(bom_id) REFERENCES prod_boms(id)
);
CREATE TABLE IF NOT EXISTS prod_cost_components(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL,
    component_type VARCHAR(30) NOT NULL,
    description VARCHAR(300),
    amount NUMERIC NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES prod_work_orders(id),
    CHECK(component_type IN ('LABOR','OVERHEAD')),
    CHECK(amount > 0)
);
CREATE INDEX IF NOT EXISTS idx_prod_cost_components_wo ON prod_cost_components(work_order_id,component_type);


CREATE TABLE IF NOT EXISTS maintenance_schedules(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    asset_id INTEGER NOT NULL,
    title VARCHAR(220) NOT NULL,
    frequency VARCHAR(40) NOT NULL,
    next_date DATE NOT NULL,
    active INTEGER NOT NULL DEFAULT 1,
    FOREIGN KEY(asset_id) REFERENCES maintenance_assets(id)
);
CREATE TABLE IF NOT EXISTS maintenance_downtime(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    asset_id INTEGER NOT NULL,
    start_at TIMESTAMP NOT NULL,
    end_at TIMESTAMP,
    minutes NUMERIC NOT NULL DEFAULT 0,
    reason VARCHAR(500),
    FOREIGN KEY(asset_id) REFERENCES maintenance_assets(id)
);
CREATE TABLE IF NOT EXISTS asset_depreciation(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    asset_id INTEGER NOT NULL,
    period VARCHAR(7) NOT NULL,
    amount NUMERIC NOT NULL DEFAULT 0,
    book_value NUMERIC NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(asset_id,period),
    FOREIGN KEY(asset_id) REFERENCES fixed_assets(id)
);
CREATE INDEX IF NOT EXISTS idx_maintenance_wo_asset ON maintenance_work_orders(asset_id);
CREATE INDEX IF NOT EXISTS idx_maintenance_schedule_date ON maintenance_schedules(next_date);
CREATE INDEX IF NOT EXISTS idx_maintenance_downtime_asset ON maintenance_downtime(asset_id);
CREATE INDEX IF NOT EXISTS idx_asset_depreciation_asset ON asset_depreciation(asset_id,period);

CREATE TABLE IF NOT EXISTS maintenance_part_usage(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL,
    warehouse_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    unit_cost NUMERIC NOT NULL DEFAULT 0,
    total_cost NUMERIC NOT NULL DEFAULT 0,
    note VARCHAR(400),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES maintenance_work_orders(id),
    FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    CHECK(quantity > 0),
    CHECK(unit_cost >= 0)
);
CREATE TABLE IF NOT EXISTS maintenance_cost_postings(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id INTEGER NOT NULL UNIQUE,
    journal_entry_id INTEGER NOT NULL,
    amount NUMERIC NOT NULL,
    posted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(work_order_id) REFERENCES maintenance_work_orders(id),
    FOREIGN KEY(journal_entry_id) REFERENCES fin_journal_entries(id)
);
CREATE TABLE IF NOT EXISTS maintenance_asset_fixed_links(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    maintenance_asset_id INTEGER NOT NULL UNIQUE,
    fixed_asset_id INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(maintenance_asset_id) REFERENCES maintenance_assets(id),
    FOREIGN KEY(fixed_asset_id) REFERENCES fixed_assets(id)
);
CREATE INDEX IF NOT EXISTS idx_maintenance_part_usage_wo ON maintenance_part_usage(work_order_id,created_at);
CREATE INDEX IF NOT EXISTS idx_maintenance_cost_postings_wo ON maintenance_cost_postings(work_order_id);

CREATE TABLE IF NOT EXISTS quality_inspections(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    inspection_no VARCHAR(60) NOT NULL UNIQUE,
    stage VARCHAR(30) NOT NULL,
    source VARCHAR(30) NOT NULL,
    reference VARCHAR(100),
    item_id INTEGER NOT NULL,
    result VARCHAR(20) NOT NULL DEFAULT 'PASS',
    inspector VARCHAR(120),
    inspected_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    CHECK(result IN ('PASS','FAIL','CONDITIONAL'))
);
CREATE INDEX IF NOT EXISTS idx_quality_inspections_item ON quality_inspections(item_id,inspected_at);

CREATE TABLE IF NOT EXISTS quality_ncr(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ncr_no VARCHAR(60) NOT NULL UNIQUE,
    source VARCHAR(30) NOT NULL,
    reference VARCHAR(100),
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    description VARCHAR(700),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    CHECK(quantity > 0),
    CHECK(severity IN ('LOW','MEDIUM','HIGH','CRITICAL'))
);
CREATE INDEX IF NOT EXISTS idx_quality_ncr_status ON quality_ncr(status,severity);

CREATE TABLE IF NOT EXISTS quality_quarantine(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ncr_id INTEGER NOT NULL,
    warehouse_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    quantity NUMERIC NOT NULL,
    reason VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'QUARANTINED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(ncr_id) REFERENCES quality_ncr(id),
    FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id),
    FOREIGN KEY(item_id) REFERENCES inv_items(id),
    CHECK(quantity > 0)
);
CREATE INDEX IF NOT EXISTS idx_quality_quarantine_status ON quality_quarantine(status,created_at);

CREATE TABLE IF NOT EXISTS quality_capa(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ncr_id INTEGER NOT NULL,
    action_type VARCHAR(30) NOT NULL,
    owner VARCHAR(120),
    due_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    action VARCHAR(800) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(ncr_id) REFERENCES quality_ncr(id)
);
CREATE INDEX IF NOT EXISTS idx_quality_capa_status ON quality_capa(status,due_date);

CREATE TABLE IF NOT EXISTS crm_contacts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    party_type VARCHAR(20) NOT NULL,
    party_id INTEGER NOT NULL,
    name VARCHAR(150) NOT NULL,
    role VARCHAR(100),
    phone VARCHAR(60),
    email VARCHAR(180),
    is_primary INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK(party_type IN ('CUSTOMER','SUPPLIER'))
);
CREATE INDEX IF NOT EXISTS idx_crm_contacts_party ON crm_contacts(party_type,party_id);

CREATE TABLE IF NOT EXISTS crm_leads(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    lead_no VARCHAR(60) NOT NULL UNIQUE,
    company VARCHAR(180) NOT NULL,
    contact_name VARCHAR(150),
    phone VARCHAR(60),
    source VARCHAR(80),
    status VARCHAR(30) NOT NULL DEFAULT 'NEW',
    owner VARCHAR(120),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_crm_leads_status ON crm_leads(status,created_at);

CREATE TABLE IF NOT EXISTS crm_opportunities(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    opportunity_no VARCHAR(60) NOT NULL UNIQUE,
    customer_id INTEGER NOT NULL,
    title VARCHAR(200) NOT NULL,
    stage VARCHAR(40) NOT NULL DEFAULT 'QUALIFICATION',
    value NUMERIC NOT NULL DEFAULT 0,
    probability VARCHAR(20) NOT NULL DEFAULT '50%',
    expected_date DATE,
    owner VARCHAR(120),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(customer_id) REFERENCES sales_customers(id),
    CHECK(value >= 0)
);
CREATE INDEX IF NOT EXISTS idx_crm_opportunities_stage ON crm_opportunities(stage,expected_date);

CREATE TABLE IF NOT EXISTS crm_activities(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    activity_type VARCHAR(30) NOT NULL DEFAULT 'CALL',
    subject VARCHAR(220) NOT NULL,
    party_type VARCHAR(20),
    party_id INTEGER,
    due_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    owner VARCHAR(120),
    notes VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK(status IN ('OPEN','DONE','CANCELLED'))
);
CREATE INDEX IF NOT EXISTS idx_crm_activities_due ON crm_activities(status,due_date);

CREATE TABLE IF NOT EXISTS crm_contacts(id INTEGER PRIMARY KEY AUTOINCREMENT,party_type VARCHAR(20) NOT NULL,party_id INTEGER NOT NULL,name VARCHAR(150) NOT NULL,role VARCHAR(100),phone VARCHAR(60),email VARCHAR(180),is_primary INTEGER NOT NULL DEFAULT 0,created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,CHECK(party_type IN ('CUSTOMER','SUPPLIER')));
CREATE INDEX IF NOT EXISTS idx_crm_contacts_party ON crm_contacts(party_type,party_id);
CREATE TABLE IF NOT EXISTS crm_leads(id INTEGER PRIMARY KEY AUTOINCREMENT,lead_no VARCHAR(60) NOT NULL UNIQUE,company VARCHAR(180) NOT NULL,contact_name VARCHAR(150),phone VARCHAR(60),source VARCHAR(80),status VARCHAR(30) NOT NULL DEFAULT 'NEW',owner VARCHAR(120),created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE INDEX IF NOT EXISTS idx_crm_leads_status ON crm_leads(status,created_at);
CREATE TABLE IF NOT EXISTS crm_opportunities(id INTEGER PRIMARY KEY AUTOINCREMENT,opportunity_no VARCHAR(60) NOT NULL UNIQUE,customer_id INTEGER NOT NULL,title VARCHAR(200) NOT NULL,stage VARCHAR(40) NOT NULL DEFAULT 'QUALIFICATION',value NUMERIC NOT NULL DEFAULT 0,probability VARCHAR(20) NOT NULL DEFAULT '50%',expected_date DATE,owner VARCHAR(120),created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,FOREIGN KEY(customer_id) REFERENCES sales_customers(id),CHECK(value>=0));
CREATE INDEX IF NOT EXISTS idx_crm_opportunities_stage ON crm_opportunities(stage,expected_date);
CREATE TABLE IF NOT EXISTS crm_activities(id INTEGER PRIMARY KEY AUTOINCREMENT,activity_type VARCHAR(30) NOT NULL DEFAULT 'CALL',subject VARCHAR(220) NOT NULL,party_type VARCHAR(20),party_id INTEGER,due_date DATE,status VARCHAR(20) NOT NULL DEFAULT 'OPEN',owner VARCHAR(120),notes VARCHAR(1000),created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,CHECK(status IN ('OPEN','DONE','CANCELLED')));
CREATE INDEX IF NOT EXISTS idx_crm_activities_due ON crm_activities(status,due_date);

-- Phase 57: Projects & Contracts
CREATE TABLE IF NOT EXISTS project_financials(
    project_id INTEGER PRIMARY KEY,
    budget NUMERIC NOT NULL DEFAULT 0,
    actual_cost NUMERIC NOT NULL DEFAULT 0,
    FOREIGN KEY(project_id) REFERENCES projects(id)
);
CREATE TABLE IF NOT EXISTS project_milestones(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id INTEGER NOT NULL,
    title VARCHAR(220) NOT NULL,
    due_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    notes VARCHAR(1000),
    FOREIGN KEY(project_id) REFERENCES projects(id)
);
CREATE TABLE IF NOT EXISTS project_expenses(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id INTEGER NOT NULL,
    expense_date DATE NOT NULL,
    category VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
    description VARCHAR(500),
    amount NUMERIC NOT NULL DEFAULT 0 CHECK(amount>0),
    owner VARCHAR(120),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(project_id) REFERENCES projects(id)
);
CREATE TABLE IF NOT EXISTS project_contracts(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id INTEGER NOT NULL,
    contract_no VARCHAR(80) NOT NULL UNIQUE,
    title VARCHAR(220) NOT NULL,
    party_type VARCHAR(20) NOT NULL,
    party_id INTEGER NOT NULL,
    start_date DATE,
    end_date DATE,
    value NUMERIC NOT NULL DEFAULT 0 CHECK(value>=0),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK(party_type IN ('CUSTOMER','SUPPLIER')),
    FOREIGN KEY(project_id) REFERENCES projects(id)
);
CREATE INDEX IF NOT EXISTS idx_project_tasks_project ON project_tasks(project_id);
CREATE INDEX IF NOT EXISTS idx_project_milestones_project ON project_milestones(project_id);
CREATE INDEX IF NOT EXISTS idx_project_expenses_project ON project_expenses(project_id);
CREATE INDEX IF NOT EXISTS idx_project_contracts_project ON project_contracts(project_id);

-- Phase 57 task metadata migration for existing installations
-- SQLite ALTER TABLE is intentionally kept idempotent by the application migration layer.

-- Phase 59: Workflow & Approval Engine
CREATE TABLE IF NOT EXISTS wf_workflows(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 code VARCHAR(60) NOT NULL UNIQUE,
 name VARCHAR(180) NOT NULL,
 module VARCHAR(60) NOT NULL,
 min_steps INTEGER NOT NULL DEFAULT 1,
 active INTEGER NOT NULL DEFAULT 1,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK(min_steps>0)
);
CREATE TABLE IF NOT EXISTS wf_workflow_steps(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 workflow_id INTEGER NOT NULL,
 seq INTEGER NOT NULL,
 role_name VARCHAR(120) NOT NULL,
 label VARCHAR(180),
 active INTEGER NOT NULL DEFAULT 1,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(workflow_id,seq),
 FOREIGN KEY(workflow_id) REFERENCES wf_workflows(id)
);
CREATE TABLE IF NOT EXISTS wf_requests(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 request_no VARCHAR(80) NOT NULL UNIQUE,
 title VARCHAR(220) NOT NULL,
 module VARCHAR(60) NOT NULL,
 entity_type VARCHAR(80) NOT NULL,
 entity_id INTEGER NOT NULL DEFAULT 0,
 amount NUMERIC NOT NULL DEFAULT 0,
 description VARCHAR(1000),
 requester VARCHAR(120) NOT NULL,
 status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
 current_step INTEGER NOT NULL DEFAULT 1,
 total_steps INTEGER NOT NULL DEFAULT 1,
 workflow_id INTEGER NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(workflow_id) REFERENCES wf_workflows(id),
 CHECK(status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
 CHECK(amount>=0), CHECK(current_step>0), CHECK(total_steps>0)
);
CREATE TABLE IF NOT EXISTS wf_actions(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 request_id INTEGER NOT NULL,
 step INTEGER NOT NULL,
 decision VARCHAR(30) NOT NULL,
 actor VARCHAR(120) NOT NULL,
 comment VARCHAR(1000),
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(request_id) REFERENCES wf_requests(id),
 CHECK(decision IN ('APPROVED','REJECTED'))
);
CREATE INDEX IF NOT EXISTS idx_wf_requests_status ON wf_requests(status);
CREATE INDEX IF NOT EXISTS idx_wf_requests_module ON wf_requests(module);
CREATE INDEX IF NOT EXISTS idx_wf_actions_request ON wf_actions(request_id);
INSERT OR IGNORE INTO wf_workflows(code,name,module,min_steps,active) VALUES('FINANCE_STANDARD','تأیید استاندارد مالی','FINANCE',2,1);
INSERT OR IGNORE INTO wf_workflows(code,name,module,min_steps,active) VALUES('PURCHASE_STANDARD','تأیید استاندارد خرید','PROCUREMENT',2,1);
INSERT OR IGNORE INTO wf_workflows(code,name,module,min_steps,active) VALUES('HR_STANDARD','تأیید استاندارد منابع انسانی','HR',2,1);
INSERT OR IGNORE INTO wf_workflows(code,name,module,min_steps,active) VALUES('PRODUCTION_STANDARD','تأیید استاندارد تولید','PRODUCTION',1,1);


-- Phase 70: Advanced Workflow, Approval Matrix, Delegation & SLA
-- Runtime migration in Database.initialize() keeps existing installations compatible.

-- Phase 60: Document Management & Digital Archive
CREATE TABLE IF NOT EXISTS doc_documents(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 document_no VARCHAR(80) NOT NULL UNIQUE,
 title VARCHAR(240) NOT NULL,
 category VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
 module VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
 entity_type VARCHAR(80) NOT NULL DEFAULT 'DOCUMENT',
 entity_id INTEGER NOT NULL DEFAULT 0,
 tags VARCHAR(500),
 current_file_name VARCHAR(300) NOT NULL,
 current_size INTEGER NOT NULL DEFAULT 0,
 current_version INTEGER NOT NULL DEFAULT 1,
 status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
 owner VARCHAR(120) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK(status IN ('ACTIVE','ARCHIVED','DELETED')),
 CHECK(current_version>0), CHECK(current_size>=0)
);
CREATE TABLE IF NOT EXISTS doc_versions(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 document_id INTEGER NOT NULL,
 version INTEGER NOT NULL,
 original_file_name VARCHAR(300) NOT NULL,
 size_bytes INTEGER NOT NULL DEFAULT 0,
 sha256 VARCHAR(64) NOT NULL,
 uploaded_by VARCHAR(120) NOT NULL,
 stored_path VARCHAR(1000) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(document_id,version),
 FOREIGN KEY(document_id) REFERENCES doc_documents(id) ON DELETE CASCADE,
 CHECK(version>0), CHECK(size_bytes>=0)
);
CREATE INDEX IF NOT EXISTS idx_doc_documents_module ON doc_documents(module,status);
CREATE INDEX IF NOT EXISTS idx_doc_documents_category ON doc_documents(category,status);
CREATE INDEX IF NOT EXISTS idx_doc_versions_document ON doc_versions(document_id,version);

-- Phase 61: Notification & Alert Center
CREATE TABLE IF NOT EXISTS notifications(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 source_key VARCHAR(180) NOT NULL,
 type VARCHAR(40) NOT NULL,
 title VARCHAR(220) NOT NULL,
 message VARCHAR(1000) NOT NULL,
 severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
 recipient VARCHAR(120) NOT NULL,
 read_flag INTEGER NOT NULL DEFAULT 0,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 read_at TIMESTAMP,
 category VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
 due_at TIMESTAMP,
 action_key VARCHAR(180),
 snooze_until TIMESTAMP,
 auto_generated INTEGER NOT NULL DEFAULT 1,
 company_id INTEGER, branch_id INTEGER, unit_id INTEGER,
 CHECK(severity IN ('LOW','MEDIUM','HIGH','CRITICAL')),
 CHECK(read_flag IN (0,1)),
 UNIQUE(recipient,source_key)
);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient ON notifications(recipient,read_flag,created_at);

-- Phase 72: Enterprise Integration Hub / durable event outbox
CREATE TABLE IF NOT EXISTS integration_events(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 event_type VARCHAR(120) NOT NULL,
 entity VARCHAR(120) NOT NULL,
 entity_id INTEGER,
 actor VARCHAR(120),
 occurred_at TIMESTAMP NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
 attempts INTEGER NOT NULL DEFAULT 0,
 last_error VARCHAR(2000),
 processed_at TIMESTAMP,
 company_id INTEGER, branch_id INTEGER, unit_id INTEGER,
 correlation_id VARCHAR(80) NOT NULL UNIQUE,
 CHECK(status IN ('PENDING','DELIVERED','FAILED'))
);
CREATE INDEX IF NOT EXISTS idx_integration_events_status ON integration_events(status,occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_integration_events_entity ON integration_events(entity,entity_id,occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_integration_events_scope ON integration_events(company_id,branch_id,unit_id,occurred_at DESC);

CREATE TABLE IF NOT EXISTS org_companies(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(220) NOT NULL,
    national_id VARCHAR(40),
    currency VARCHAR(10) NOT NULL DEFAULT 'IRR',
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS org_branches(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    company_id INTEGER NOT NULL,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(180) NOT NULL,
    city VARCHAR(120),
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(company_id,code), FOREIGN KEY(company_id) REFERENCES org_companies(id)
);
CREATE TABLE IF NOT EXISTS org_units(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    branch_id INTEGER NOT NULL,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(180) NOT NULL,
    manager VARCHAR(160),
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(branch_id,code), FOREIGN KEY(branch_id) REFERENCES org_branches(id)
);
CREATE TABLE IF NOT EXISTS app_settings(
    setting_key VARCHAR(120) PRIMARY KEY,
    setting_value TEXT NOT NULL DEFAULT '',
    title VARCHAR(180) NOT NULL,
    category VARCHAR(60) NOT NULL DEFAULT 'GENERAL',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_org_branches_company ON org_branches(company_id);
CREATE INDEX IF NOT EXISTS idx_org_units_branch ON org_units(branch_id);
INSERT OR IGNORE INTO app_settings(setting_key,setting_value,title,category) VALUES
('organization.default_currency','IRR','واحد پول پیش‌فرض','FINANCE'),
('organization.date_calendar','JALALI','تقویم پیش‌فرض','GENERAL'),
('organization.default_language','fa','زبان پیش‌فرض','GENERAL'),
('organization.document_prefix','ASH','پیشوند شماره اسناد','NUMBERING'),
('organization.invoice_prefix','INV','پیشوند فاکتور','NUMBERING'),
('organization.purchase_prefix','PO','پیشوند سفارش خرید','NUMBERING'),
('organization.sales_prefix','SO','پیشوند سفارش فروش','NUMBERING'),
('backup.auto_hours','6','فاصله Backup خودکار (ساعت)','BACKUP'),
('backup.max_versions','20','حداکثر نسخه Backup','BACKUP'),
('ui.theme','DARK','Theme پیش‌فرض','UI');

-- Phase 65: Multi-company / branch / unit user scope
CREATE TABLE IF NOT EXISTS iam_user_scope(
    user_id INTEGER PRIMARY KEY,
    company_id INTEGER,
    branch_id INTEGER,
    unit_id INTEGER,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(user_id) REFERENCES iam_users(id) ON DELETE CASCADE,
    FOREIGN KEY(company_id) REFERENCES org_companies(id),
    FOREIGN KEY(branch_id) REFERENCES org_branches(id),
    FOREIGN KEY(unit_id) REFERENCES org_units(id)
);
CREATE INDEX IF NOT EXISTS idx_iam_user_scope_company ON iam_user_scope(company_id,branch_id,unit_id);

-- Phase 73: Enterprise Master Data Management
CREATE TABLE IF NOT EXISTS mdm_master_records(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    master_type VARCHAR(50) NOT NULL,
    source_table VARCHAR(80) NOT NULL,
    source_id INTEGER NOT NULL,
    code VARCHAR(120),
    name VARCHAR(240),
    normalized_name VARCHAR(240),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    company_id INTEGER,
    branch_id INTEGER,
    unit_id INTEGER,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(master_type,source_table,source_id)
);
CREATE TABLE IF NOT EXISTS mdm_aliases(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    master_record_id INTEGER NOT NULL,
    alias VARCHAR(240) NOT NULL,
    normalized_alias VARCHAR(240) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(master_record_id,normalized_alias),
    FOREIGN KEY(master_record_id) REFERENCES mdm_master_records(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_mdm_type_name ON mdm_master_records(master_type,normalized_name);
CREATE INDEX IF NOT EXISTS idx_mdm_code ON mdm_master_records(master_type,code);
CREATE INDEX IF NOT EXISTS idx_mdm_scope ON mdm_master_records(company_id,branch_id,unit_id);
CREATE TABLE IF NOT EXISTS mdm_quality_rules(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(80) NOT NULL UNIQUE,
    title VARCHAR(240) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS mdm_quality_findings(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    master_record_id INTEGER NOT NULL,
    rule_id INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    details VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMP,
    resolution_note VARCHAR(1000),
    UNIQUE(master_record_id,rule_id),
    FOREIGN KEY(master_record_id) REFERENCES mdm_master_records(id) ON DELETE CASCADE,
    FOREIGN KEY(rule_id) REFERENCES mdm_quality_rules(id)
);
CREATE INDEX IF NOT EXISTS idx_mdm_finding_status ON mdm_quality_findings(status,rule_id);
CREATE INDEX IF NOT EXISTS idx_mdm_finding_master ON mdm_quality_findings(master_record_id,status);

-- Phase 76: Enterprise API & Integration Gateway
CREATE TABLE IF NOT EXISTS api_keys(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(160) NOT NULL,
    key_prefix VARCHAR(32) NOT NULL UNIQUE,
    key_hash VARCHAR(128) NOT NULL UNIQUE,
    user_id INTEGER NOT NULL,
    active INTEGER NOT NULL DEFAULT 1,
    last_used_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(user_id) REFERENCES iam_users(id)
);
CREATE INDEX IF NOT EXISTS idx_api_keys_user ON api_keys(user_id,active);
CREATE INDEX IF NOT EXISTS idx_api_keys_active ON api_keys(active,last_used_at);

-- Phase 77: Enterprise Webhooks, Subscriptions & Integration Partners
CREATE TABLE IF NOT EXISTS integration_partners(
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 code VARCHAR(80) NOT NULL UNIQUE, name VARCHAR(180) NOT NULL,
 base_url VARCHAR(500), active INTEGER NOT NULL DEFAULT 1,
 company_id INTEGER, branch_id INTEGER, unit_id INTEGER,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS webhook_endpoints(
 id INTEGER PRIMARY KEY AUTOINCREMENT, partner_id INTEGER, name VARCHAR(180) NOT NULL,
 url VARCHAR(1000) NOT NULL, secret_hash VARCHAR(128) NOT NULL, secret_hint VARCHAR(32),
 secret_ciphertext TEXT, secret_iv VARCHAR(64), signing_version VARCHAR(10) NOT NULL DEFAULT 'v1',
 max_attempts INTEGER NOT NULL DEFAULT 8, timeout_seconds INTEGER NOT NULL DEFAULT 10,
 active INTEGER NOT NULL DEFAULT 1, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(partner_id) REFERENCES integration_partners(id) ON DELETE SET NULL
);
CREATE TABLE IF NOT EXISTS webhook_subscriptions(
 id INTEGER PRIMARY KEY AUTOINCREMENT, endpoint_id INTEGER NOT NULL, event_type VARCHAR(120) NOT NULL,
 active INTEGER NOT NULL DEFAULT 1, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(endpoint_id,event_type), FOREIGN KEY(endpoint_id) REFERENCES webhook_endpoints(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS webhook_deliveries(
 id INTEGER PRIMARY KEY AUTOINCREMENT, endpoint_id INTEGER NOT NULL, event_id INTEGER NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING', attempts INTEGER NOT NULL DEFAULT 0,
 http_status INTEGER, response_body VARCHAR(2000), last_error VARCHAR(2000),
 next_attempt_at TIMESTAMP, last_attempt_at TIMESTAMP, dead_lettered_at TIMESTAMP, idempotency_key VARCHAR(120),
 delivered_at TIMESTAMP, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(endpoint_id,event_id), FOREIGN KEY(endpoint_id) REFERENCES webhook_endpoints(id) ON DELETE CASCADE,
 FOREIGN KEY(event_id) REFERENCES integration_events(id) ON DELETE CASCADE,
 CHECK(status IN ('PENDING','DELIVERED','FAILED'))
);
CREATE INDEX IF NOT EXISTS idx_webhook_endpoint_active ON webhook_endpoints(active,partner_id);
CREATE INDEX IF NOT EXISTS idx_webhook_subscription_event ON webhook_subscriptions(event_type,active);
CREATE INDEX IF NOT EXISTS idx_webhook_delivery_status ON webhook_deliveries(status,next_attempt_at);
CREATE INDEX IF NOT EXISTS idx_integration_partner_scope ON integration_partners(company_id,branch_id,unit_id);

-- Phase 78 indexes
CREATE INDEX IF NOT EXISTS idx_webhook_delivery_retry ON webhook_deliveries(status,next_attempt_at,attempts);
CREATE INDEX IF NOT EXISTS idx_webhook_delivery_dead ON webhook_deliveries(dead_lettered_at);


-- Phase 80: Explainable AI Copilot & ERP Intelligence
CREATE TABLE IF NOT EXISTS ai_insights(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    category VARCHAR(40) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    title VARCHAR(300) NOT NULL,
    recommendation VARCHAR(1500) NOT NULL,
    score NUMERIC NOT NULL DEFAULT 0,
    resolved INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_ai_insights_open ON ai_insights(resolved,score DESC,created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ai_insights_category ON ai_insights(category,resolved);

-- Phase 81: Advanced Financial Management
CREATE TABLE IF NOT EXISTS fin_cost_centers(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(180) NOT NULL,
    active INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS fin_receivables(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    party_name VARCHAR(180) NOT NULL,
    reference VARCHAR(100),
    due_date DATE NOT NULL,
    amount NUMERIC NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS fin_payables(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    party_name VARCHAR(180) NOT NULL,
    reference VARCHAR(100),
    due_date DATE NOT NULL,
    amount NUMERIC NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS fin_cash_transactions(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    cash_account_id INTEGER NOT NULL,
    txn_date DATE NOT NULL,
    txn_type VARCHAR(30) NOT NULL,
    amount NUMERIC NOT NULL DEFAULT 0,
    description VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY(cash_account_id) REFERENCES fin_cash_accounts(id)
);
CREATE INDEX IF NOT EXISTS idx_fin_period_status ON fin_fiscal_periods(status,start_date);
CREATE INDEX IF NOT EXISTS idx_fin_ar_due ON fin_receivables(status,due_date);
CREATE INDEX IF NOT EXISTS idx_fin_ap_due ON fin_payables(status,due_date);
CREATE INDEX IF NOT EXISTS idx_fin_cash_txn ON fin_cash_transactions(cash_account_id,txn_date);

-- Phase 82: Advanced Warehouse & Inventory
CREATE TABLE IF NOT EXISTS inv_batches(
 id INTEGER PRIMARY KEY AUTOINCREMENT, item_id INTEGER NOT NULL, batch_no VARCHAR(100) NOT NULL, expiry_date DATE, quantity NUMERIC NOT NULL DEFAULT 0, unit_cost NUMERIC NOT NULL DEFAULT 0,
 UNIQUE(item_id,batch_no), FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS inv_serials(
 id INTEGER PRIMARY KEY AUTOINCREMENT, item_id INTEGER NOT NULL, serial_no VARCHAR(160) NOT NULL UNIQUE, status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE', warehouse_id INTEGER,
 FOREIGN KEY(item_id) REFERENCES inv_items(id), FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id)
);
CREATE TABLE IF NOT EXISTS inv_transfers(
 id INTEGER PRIMARY KEY AUTOINCREMENT, from_warehouse_id INTEGER NOT NULL, to_warehouse_id INTEGER NOT NULL, status VARCHAR(30) NOT NULL DEFAULT 'OPEN', note VARCHAR(500), created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(from_warehouse_id) REFERENCES inv_warehouses(id), FOREIGN KEY(to_warehouse_id) REFERENCES inv_warehouses(id)
);
CREATE TABLE IF NOT EXISTS inv_transfer_lines(
 id INTEGER PRIMARY KEY AUTOINCREMENT, transfer_id INTEGER NOT NULL, item_id INTEGER NOT NULL, quantity NUMERIC NOT NULL,
 FOREIGN KEY(transfer_id) REFERENCES inv_transfers(id), FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE TABLE IF NOT EXISTS inv_stock_counts(
 id INTEGER PRIMARY KEY AUTOINCREMENT, warehouse_id INTEGER NOT NULL, count_date DATE NOT NULL, status VARCHAR(30) NOT NULL DEFAULT 'OPEN', note VARCHAR(500), created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(warehouse_id) REFERENCES inv_warehouses(id)
);
CREATE TABLE IF NOT EXISTS inv_stock_count_lines(
 id INTEGER PRIMARY KEY AUTOINCREMENT, count_id INTEGER NOT NULL, item_id INTEGER NOT NULL, system_qty NUMERIC NOT NULL DEFAULT 0, counted_qty NUMERIC, variance NUMERIC,
 FOREIGN KEY(count_id) REFERENCES inv_stock_counts(id), FOREIGN KEY(item_id) REFERENCES inv_items(id)
);
CREATE INDEX IF NOT EXISTS idx_inv_batches_item ON inv_batches(item_id);
CREATE INDEX IF NOT EXISTS idx_inv_serials_item ON inv_serials(item_id);
CREATE INDEX IF NOT EXISTS idx_inv_transfers_created ON inv_transfers(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_inv_counts_date ON inv_stock_counts(count_date DESC);
