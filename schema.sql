CREATE TYPE account_state AS ENUM (
  'ACTIVE',
  'INACTIVE',
  'ARCHIVED'
);

CREATE TYPE trade_state AS ENUM (
  'OPEN',
  'CLOSE',
  'BREAKE_EVEN',
  'STOP_PROFIT'
);

CREATE TYPE price_alert_direction AS ENUM (
  'ABOVE',
  'BELOW'
);

CREATE TYPE price_alert_status AS ENUM (
  'ACTIVE',
  'PAUSED',
  'TRIGGERED'
);

CREATE TABLE users (
    id CHAR(26) PRIMARY KEY,
    email VARCHAR(250) NOT NULL UNIQUE,
    password VARCHAR(250) NOT NULL,
    username VARCHAR(250) NOT NULL UNIQUE,
    role VARCHAR(255),
    google_subject VARCHAR(255) UNIQUE
);

CREATE TABLE refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    remember_me BOOLEAN NOT NULL DEFAULT FALSE,
    user_id CHAR(26) NOT NULL REFERENCES users(id)
);

CREATE TABLE password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    user_id CHAR(26) NOT NULL REFERENCES users(id)
);

CREATE TABLE account (
    id CHAR(26) PRIMARY KEY,
    user_id CHAR(26) NOT NULL REFERENCES users(id),
    name VARCHAR(100) NOT NULL,
    broker VARCHAR(100),
    provider VARCHAR(32),
    balance NUMERIC(15,2) DEFAULT 0,
    currency VARCHAR(4) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    state account_state NOT NULL DEFAULT 'ACTIVE',
    deleted_at TIMESTAMP
);

CREATE TABLE price_alert (
    id CHAR(26) PRIMARY KEY,
    user_id CHAR(26) NOT NULL REFERENCES users(id),
    instrument VARCHAR(30) NOT NULL,
    direction price_alert_direction NOT NULL,
    target NUMERIC(15,5) NOT NULL,
    current_price NUMERIC(15,5),
    status price_alert_status NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    triggered_at TIMESTAMP
);

CREATE TABLE strategy (
  id CHAR(26) PRIMARY KEY,
  name VARCHAR(250),
  description TEXT
);

CREATE TABLE trade (
  id CHAR(26) PRIMARY KEY,
  account_id CHAR(26) NOT NULL REFERENCES account(id),
  symbol VARCHAR(30) NOT NULL,
  market VARCHAR(30) NOT NULL,
  direction VARCHAR(5) NOT NULL,
  entry_price NUMERIC(20,9) DEFAULT 0,
  stop_loss NUMERIC(20,9),
  take_profit NUMERIC(20,9),
  exit_price NUMERIC(20,9) DEFAULT 0,
  quantity NUMERIC(20,9) DEFAULT 0,
  risk_reward VARCHAR(10),
  pnl NUMERIC (20,9) DEFAULT 0,
  commission NUMERIC(20,9) DEFAULT 0,
  swap NUMERIC (15,3) DEFAULT 0,
  open_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  close_at TIMESTAMP,
  status trade_state NOT NULL DEFAULT 'OPEN',
  strategy CHAR(26) REFERENCES strategy(id),
  notes TEXT NOT NULL DEFAULT '',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  deleted_at TIMESTAMP
);

CREATE TABLE trade_import_batch (
  id CHAR(26) PRIMARY KEY,
  account_id CHAR(26) NOT NULL REFERENCES account(id),
  file_hash VARCHAR(64) NOT NULL,
  file_name VARCHAR(255),
  provider VARCHAR(32) NOT NULL,
  imported_count INTEGER NOT NULL,
  created_at TIMESTAMP NOT NULL,
  CONSTRAINT uk_trade_import_batch_account_hash UNIQUE (account_id, file_hash)
);

CREATE TABLE trade_img (
  id CHAR(26) PRIMARY KEY,
  trade_id CHAR(26) NOT NULL REFERENCES trade(id),
  url VARCHAR(250)
);

CREATE TABLE tag (
  id CHAR(26) PRIMARY KEY,
  name VARCHAR(250),
  color VARCHAR(50)
);

CREATE TABLE trade_tag(
  trade_id CHAR(26) NOT NULL REFERENCES trade(id),
  tag_id CHAR(26) NOT NULL REFERENCES tag(id)
);
