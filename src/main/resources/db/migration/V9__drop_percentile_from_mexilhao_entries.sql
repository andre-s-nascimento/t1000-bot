-- V9__drop_percentile_from_mexilhao_entries.sql
-- Remove a coluna percentile da tabela mexlhao_entries.
-- O percentil é volátil e nem sempre aparece no texto colado, então foi removido do modelo.

ALTER TABLE mexlhao_entries DROP COLUMN IF EXISTS percentile;