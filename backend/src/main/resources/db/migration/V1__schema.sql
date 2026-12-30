CREATE TABLE admin_users (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(190) NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,
    full_name       VARCHAR(100) NOT NULL,
    token_version   INT          NOT NULL DEFAULT 0,
    last_login_at   DATETIME(6),
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    CONSTRAINT uk_admin_email UNIQUE (email)
);

CREATE TABLE turf_settings (
    id               BIGINT PRIMARY KEY,
    turf_name        VARCHAR(100)  NOT NULL,
    open_time        TIME          NOT NULL,
    close_time       TIME          NOT NULL,
    slot_minutes     INT           NOT NULL,
    weekday_rate     DECIMAL(10,2) NOT NULL,
    peak_rate        DECIMAL(10,2) NOT NULL,
    weekend_rate     DECIMAL(10,2) NOT NULL,
    peak_start       TIME          NOT NULL,
    max_days_ahead   INT           NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    CONSTRAINT ck_settings_single CHECK (id = 1)
);

INSERT INTO turf_settings VALUES (1, 'TURF-BALLERS', '06:00:00', '23:00:00', 60, 800.00, 1200.00, 1400.00, '17:00:00', 60, UTC_TIMESTAMP(6));

CREATE TABLE members (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name        VARCHAR(100) NOT NULL,
    phone            VARCHAR(15)  NOT NULL,
    email            VARCHAR(190),
    membership_plan  VARCHAR(20)  NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    notes            VARCHAR(500),
    registered_on    DATE         NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    CONSTRAINT uk_member_phone UNIQUE (phone),
    CONSTRAINT uk_member_email UNIQUE (email),
    INDEX idx_member_name (full_name),
    INDEX idx_member_status (status)
);

CREATE TABLE bookings (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference      VARCHAR(16)   NOT NULL,
    member_id      BIGINT        NOT NULL,
    contact_name   VARCHAR(100)  NOT NULL,
    booking_date   DATE          NOT NULL,
    start_time     TIME          NOT NULL,
    end_time       TIME          NOT NULL,
    sport          VARCHAR(40)   NOT NULL,
    amount         DECIMAL(10,2) NOT NULL,
    status         VARCHAR(20)   NOT NULL,
    source         VARCHAR(10)   NOT NULL,
    notes          VARCHAR(500),
    created_at     DATETIME(6)   NOT NULL,
    updated_at     DATETIME(6)   NOT NULL,
    CONSTRAINT uk_booking_reference UNIQUE (reference),
    CONSTRAINT fk_booking_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT ck_booking_times CHECK (end_time > start_time),
    CONSTRAINT ck_booking_amount CHECK (amount >= 0),
    INDEX idx_booking_date (booking_date, status),
    INDEX idx_booking_status (status),
    INDEX idx_booking_member (member_id)
);

-- Money movements are append-only: a correction is a new REFUND row, never an edit.
CREATE TABLE payments (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id        BIGINT        NOT NULL,
    type              VARCHAR(10)   NOT NULL,
    amount            DECIMAL(10,2) NOT NULL,
    method            VARCHAR(20)   NOT NULL,
    paid_on           DATE          NOT NULL,
    reference_number  VARCHAR(100),
    notes             VARCHAR(500),
    created_at        DATETIME(6)   NOT NULL,
    CONSTRAINT fk_payment_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT ck_payment_amount CHECK (amount > 0),
    INDEX idx_payment_booking (booking_id),
    INDEX idx_payment_date (paid_on)
);

CREATE TABLE attendance (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id       BIGINT       NOT NULL,
    attendance_date  DATE         NOT NULL,
    status           VARCHAR(10)  NOT NULL,
    notes            VARCHAR(500),
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    CONSTRAINT uk_attendance_booking UNIQUE (booking_id),
    CONSTRAINT fk_attendance_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    INDEX idx_attendance_date (attendance_date)
);

CREATE TABLE expenses (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    description     VARCHAR(200)  NOT NULL,
    amount          DECIMAL(10,2) NOT NULL,
    expense_date    DATE          NOT NULL,
    category        VARCHAR(30)   NOT NULL,
    payment_method  VARCHAR(20)   NOT NULL,
    notes           VARCHAR(500),
    voided          BIT(1)        NOT NULL DEFAULT b'0',
    void_reason     VARCHAR(200),
    created_at      DATETIME(6)   NOT NULL,
    updated_at      DATETIME(6)   NOT NULL,
    CONSTRAINT ck_expense_amount CHECK (amount > 0),
    INDEX idx_expense_date (expense_date),
    INDEX idx_expense_category (category)
);

CREATE TABLE activity_logs (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor        VARCHAR(190) NOT NULL,
    action       VARCHAR(40)  NOT NULL,
    entity_type  VARCHAR(40)  NOT NULL,
    entity_id    BIGINT,
    details      VARCHAR(1000),
    created_at   DATETIME(6)  NOT NULL,
    INDEX idx_log_created (created_at),
    INDEX idx_log_entity (entity_type, entity_id)
);
