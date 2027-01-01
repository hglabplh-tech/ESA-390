CREATE DATABASE esaguest;
USE esaguest;
CREATE TABLE labrow (id INTEGER PRIMARY KEY, amount INTEGER NOT NULL) ENGINE=InnoDB;
CREATE INDEX labrow_amount ON labrow(amount);
