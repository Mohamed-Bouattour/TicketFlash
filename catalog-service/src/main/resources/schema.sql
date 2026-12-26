-- "show" est un mot reserve en SQL, d'ou le nom show_event
CREATE TABLE IF NOT EXISTS show_event (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    title     VARCHAR(200) NOT NULL,
    venue     VARCHAR(200) NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    price     DECIMAL(10,2) NOT NULL
);

-- Copie pour l'affichage : l'etat officiel est dans booking-service
CREATE TABLE IF NOT EXISTS seat (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    show_id      BIGINT NOT NULL,
    label        VARCHAR(10) NOT NULL,           -- exemple : B12
    status       VARCHAR(20) NOT NULL,           -- AVAILABLE, HELD, SOLD
    seat_version BIGINT NOT NULL,                -- derniere version recue de booking
    UNIQUE KEY uk_seat_label (show_id, label)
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
