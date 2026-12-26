-- Une seule ligne par reservation (booking_id unique) : pas de double paiement
CREATE TABLE IF NOT EXISTS payment (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id      BIGINT NOT NULL,
    user_id         VARCHAR(100) NULL,           -- vide si SeatReleased arrive avant SeatReserved
    amount          DECIMAL(10,2) NULL,
    status          VARCHAR(20) NOT NULL,        -- voir PaymentStatus
    released        BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at      DATETIME(6) NULL,
    idempotency_key VARCHAR(100) NULL,
    attempts        INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NULL,            -- prochain appel au prestataire
    UNIQUE KEY uk_payment_booking (booking_id),
    KEY idx_payment_due (status, next_attempt_at)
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
