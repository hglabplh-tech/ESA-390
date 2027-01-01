CREATE TABLE IF NOT EXISTS esawork.customer (
  customer_id INTEGER PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  city VARCHAR(80) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS esawork.workitem (
  item_id INTEGER PRIMARY KEY,
  customer_id INTEGER NOT NULL,
  title VARCHAR(120) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (customer_id) REFERENCES esawork.customer(customer_id)
) ENGINE=InnoDB;
