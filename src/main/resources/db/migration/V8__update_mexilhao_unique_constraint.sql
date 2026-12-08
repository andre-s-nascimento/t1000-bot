-- V8__update_mexilhao_unique_constraint.sql
-- Altera a regra de unicidade do Mexilhão.
-- Antes: um jogador podia ter várias jogadas no mesmo dia (desde que em rounds diferentes).
-- Depois: um jogador só pode ter UMA jogada por dia (por chat).

-- 1. Remove a constraint antiga
ALTER TABLE mexlhao_entries 
DROP CONSTRAINT IF EXISTS uq_mexilhao_entry;

-- 2. Adiciona a nova constraint
-- Isso garante que, se o jogador tentar colar o link de novo no mesmo dia,
-- o banco de dados vai barrar a inserção (com ON CONFLICT DO NOTHING no código Java).
ALTER TABLE mexlhao_entries 
ADD CONSTRAINT uq_mexilhao_entry_day 
UNIQUE (chat_id, player_name, played_at);