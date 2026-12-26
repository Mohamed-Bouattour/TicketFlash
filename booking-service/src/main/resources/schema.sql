-- Etat officiel de chaque place (seule source de verite)
CREATE TABLE IF NOT EXISTS seat (
    id              BIGINT PRIMARY KEY,          -- identifiant donne par catalog-service
    show_id         BIGINT NOT NULL,
    price           DECIMAL(10,2) NOT NULL,
    status          VARCHAR(20) NOT NULL,        -- AVAILABLE, HELD, SOLD
    booking_id      BIGINT NULL,
    hold_expires_at DATETIME(6) NULL,
    seat_version    BIGINT NOT NULL              -- +1 a chaque changement
);

CREATE TABLE IF NOT EXISTS booking (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    seat_id         BIGINT NOT NULL,
    show_id         BIGINT NOT NULL,
    user_id         VARCHAR(100) NOT NULL,
    amount          DECIMAL(10,2) NOT NULL,
    status          VARCHAR(20) NOT NULL,        -- HELD, CONFIRMED, EXPIRED, PAYMENT_FAILED
    idempotency_key VARCHAR(100) NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    expires_at      DATETIME(6) NOT NULL,
    UNIQUE KEY uk_booking_idempotency (user_id, idempotency_key),
    KEY idx_booking_expiration (status, expires_at)
);

-- Tracabilite : qui, quoi, quand
CREATE TABLE IF NOT EXISTS audit_log (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    at         DATETIME(6) NOT NULL,
    user_id    VARCHAR(100) NOT NULL,
    action     VARCHAR(50) NOT NULL,
    booking_id BIGINT NOT NULL,
    detail     VARCHAR(255) NULL,
    KEY idx_audit_booking (booking_id)
);

-- Evenements deja traites : bloque les doublons
CREATE TABLE IF NOT EXISTS processed_event (
    event_id     CHAR(36) PRIMARY KEY,
    processed_at DATETIME(6) NOT NULL
);

-- Outbox : evenements a envoyer, enregistres avec la donnee metier
CREATE TABLE IF NOT EXISTS outbox_event (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id    CHAR(36) NOT NULL,
    routing_key VARCHAR(100) NOT NULL,
    body        LONGTEXT NOT NULL,
    created_at  DATETIME(6) NOT NULL,
    sent_at     DATETIME(6) NULL,
    KEY idx_outbox_pending (sent_at, id)
);
