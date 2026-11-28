-- Ustawienia zakresu semestru Salek.
-- Puste wartości oznaczają, że dziekan nie skonfigurował jeszcze okresu.
INSERT INTO global_settings (setting_key, setting_value)
VALUES
    ('salka_semester_start', ''),
    ('salka_semester_end', '');

-- Szczegółowe dyżury tygodniowe w Salce.
CREATE TABLE salka_duties
(
    id      BIGSERIAL PRIMARY KEY,
    date    DATE   NOT NULL,
    user_id BIGINT NOT NULL,
    pora    INTEGER NOT NULL,

    CONSTRAINT fk_salka_duties_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);