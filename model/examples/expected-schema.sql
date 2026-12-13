CREATE TABLE IF NOT EXISTS website_customer (
  id varchar(36) NOT NULL,
  company_name varchar(255) NOT NULL,
  domain varchar(255) NOT NULL,
  PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS website_demand (
  id varchar(36) NOT NULL,
  customer_id varchar(36) NOT NULL,
  status varchar(32) NOT NULL,
  content varchar(4000) NOT NULL,
  PRIMARY KEY (id)
);

CREATE INDEX idx_website_customer_domain ON website_customer (domain);

ALTER TABLE website_demand ADD CONSTRAINT fk_website_demand_customer_id FOREIGN KEY (customer_id) REFERENCES website_customer (id);
