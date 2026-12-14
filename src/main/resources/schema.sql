CREATE TABLE app_settings (
 id INTEGER PRIMARY KEY CHECK(id=1),
 budget_mode TEXT NOT NULL CHECK(budget_mode IN ('COMMON','SEPARATE')),
 currency_code TEXT NOT NULL CHECK(currency_code IN ('RUB','EUR','USD')),
 currency_scale INTEGER NOT NULL DEFAULT 2 CHECK(currency_scale=2),
 initial_balance INTEGER NOT NULL CHECK(initial_balance>=0),
 setup_completed INTEGER NOT NULL DEFAULT 1 CHECK(setup_completed=1),
 currency_locked INTEGER NOT NULL DEFAULT 0 CHECK(currency_locked IN (0,1))
) STRICT;
CREATE TABLE participants (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 name TEXT NOT NULL UNIQUE CHECK(length(trim(name))>0),
 initial_balance INTEGER NOT NULL CHECK(initial_balance>=0),
 created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
) STRICT;
CREATE TABLE categories (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 name TEXT NOT NULL CHECK(length(trim(name))>0),
 type TEXT NOT NULL CHECK(type IN ('INCOME','EXPENSE')),
 parent_id INTEGER REFERENCES categories(id) ON DELETE SET NULL CHECK(parent_id<>id),
 is_default INTEGER NOT NULL DEFAULT 0,
 created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
) STRICT;
CREATE TABLE transactions (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 operation_type TEXT NOT NULL CHECK(operation_type IN ('INCOME','EXPENSE','TRANSFER')),
 amount INTEGER NOT NULL CHECK(amount>0),
 operation_date TEXT NOT NULL,
 category_id INTEGER REFERENCES categories(id) ON DELETE RESTRICT,
 participant_id INTEGER REFERENCES participants(id) ON DELETE SET NULL,
 participant_name TEXT,
 sender_id INTEGER REFERENCES participants(id) ON DELETE SET NULL,
 sender_name TEXT,
 receiver_id INTEGER REFERENCES participants(id) ON DELETE SET NULL,
 receiver_name TEXT,
 comment TEXT NOT NULL DEFAULT '',
 created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK((operation_type='TRANSFER' AND category_id IS NULL AND participant_id IS NULL AND participant_name IS NULL
 AND sender_name IS NOT NULL AND receiver_name IS NOT NULL AND (sender_id IS NULL OR receiver_id IS NULL OR sender_id<>receiver_id))
 OR (operation_type<>'TRANSFER' AND category_id IS NOT NULL AND participant_name IS NOT NULL
 AND sender_id IS NULL AND receiver_id IS NULL AND sender_name IS NULL AND receiver_name IS NULL))
) STRICT;
CREATE INDEX transaction_date ON transactions(operation_date DESC,id DESC);
PRAGMA application_id=1178751559;
PRAGMA user_version=1;
