CREATE INDEX IF NOT EXISTS ix_customer_city ON esawork.customer(city, name);
CREATE INDEX IF NOT EXISTS ix_work_status ON esawork.workitem(status, created_at);
