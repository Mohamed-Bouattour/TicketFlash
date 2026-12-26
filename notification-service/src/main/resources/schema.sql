-- Confirmations envoyees (envoi simule : pas de vrai serveur d'e-mail)
CREATE TABLE IF NOT EXISTS notification (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    user_id    VARCHAR(100) NOT NULL,
    message    VARCHAR(255) NOT NULL,
    sent_at    DATETIME(6) NOT NULL
);

-- Evenements deja traites : bloque les doublons
CREATE TABLE IF NOT EXISTS processed_event (
    event_id     CHAR(36) PRIMARY KEY,
    processed_at DATETIME(6) NOT NULL
);
