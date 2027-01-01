-- Módulo Oscar: um palpite por usuário, edição e categoria.

CREATE TABLE oscar_bets (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    user_name   TEXT,
    year        INTEGER      NOT NULL,
    category_id TEXT         NOT NULL,
    nominee     TEXT         NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_oscar_bet UNIQUE (user_id, year, category_id)
);

ALTER TABLE oscar_bets ENABLE ROW LEVEL SECURITY;
