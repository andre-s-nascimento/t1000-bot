-- (c) 2026 | 04/11/2026
-- Módulo Mexilhão: armazena as jogadas para o ranking diário.

CREATE TABLE mexlhao_entries (
    id           BIGSERIAL    PRIMARY KEY,
    chat_id      BIGINT       NOT NULL,
    player_name  TEXT         NOT NULL,
    round        INTEGER      NOT NULL CHECK (round > 0),
    points       INTEGER      NOT NULL CHECK (points >= 0),
    percentile   INTEGER      NOT NULL CHECK (percentile BETWEEN 0 AND 100),
    depth_meters INTEGER      NOT NULL CHECK (depth_meters >= 0),
    layer        TEXT,
    emojis       TEXT,
    share_url    TEXT,
    share_code   TEXT,
    played_at    DATE         NOT NULL DEFAULT CURRENT_DATE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    -- deduplicação: mesmo jogador + round + share_code não duplica
    CONSTRAINT uq_mexilhao_entry UNIQUE (chat_id, player_name, round, share_code)
);

CREATE INDEX idx_mexilhao_chat_date
    ON mexlhao_entries (chat_id, played_at DESC);

CREATE INDEX idx_mexilhao_ranking
    ON mexlhao_entries (chat_id, played_at, points DESC, depth_meters DESC);

COMMENT ON TABLE mexlhao_entries IS
    'Jogadas do Mexilhão (mexilhao.io) por chat, para ranking diário.';