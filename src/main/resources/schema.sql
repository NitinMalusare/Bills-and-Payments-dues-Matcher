CREATE TABLE IF NOT EXISTS dues (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(40)  NOT NULL UNIQUE,
  payer_name  VARCHAR(120) NOT NULL,
  phone       VARCHAR(20),
  description VARCHAR(200),
  amount      DECIMAL(12,2) NOT NULL,
  due_date    DATE NOT NULL
);
CREATE TABLE IF NOT EXISTS payments (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  upi_ref    VARCHAR(60) NOT NULL UNIQUE,
  paid_on    DATE NOT NULL,
  amount     DECIMAL(12,2) NOT NULL,
  payer_name VARCHAR(120),
  note       VARCHAR(300),
  status     VARCHAR(10) NOT NULL,
  due_id     BIGINT REFERENCES dues(id),
  reason     VARCHAR(300),
  held       BOOLEAN DEFAULT FALSE NOT NULL
);
