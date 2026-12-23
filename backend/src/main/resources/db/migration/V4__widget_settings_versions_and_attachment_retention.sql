-- Версии настроек виджета для старых форм и индекс для фоновой очистки вложений.
ALTER TABLE widget_settings
    ADD COLUMN version bigint NOT NULL DEFAULT 1;

CREATE TABLE widget_settings_history (
    product_id          bigint NOT NULL REFERENCES product(id),
    version             bigint NOT NULL,
    allow_screenshots   boolean NOT NULL,
    follow_up_questions text NOT NULL,
    created_at          timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (product_id, version)
);

INSERT INTO widget_settings_history (product_id, version, allow_screenshots, follow_up_questions, created_at)
SELECT product_id, version, allow_screenshots, follow_up_questions, updated_at
FROM widget_settings;

CREATE INDEX rating_attachment_created_idx ON rating_attachment (created_at);
