-- Кастомизация виджета: акцентный цвет, дополнительные вопросы и скриншоты.
ALTER TABLE widget_settings
    ADD COLUMN accent_color text NOT NULL DEFAULT '#177b2d'
        CHECK (accent_color ~ '^#[0-9a-fA-F]{6}$'),
    ADD COLUMN allow_screenshots boolean NOT NULL DEFAULT false,
    ADD COLUMN follow_up_questions text NOT NULL DEFAULT '[]';

-- Ответы на дополнительные вопросы (JSONB; текст вопроса хранится снимком на момент ответа).
ALTER TABLE rating
    ADD COLUMN answers jsonb NOT NULL DEFAULT '[]'::jsonb;

CREATE TABLE rating_attachment (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rating_id    bigint NOT NULL REFERENCES rating(id) ON DELETE CASCADE,
    content_type text NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png')),
    data         bytea NOT NULL CHECK (octet_length(data) <= 614400),
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX rating_attachment_rating_idx ON rating_attachment (rating_id);
