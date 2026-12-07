
-- V7__realign_messages_sequence.sql
-- Corrige sequences dessincronizadas após restore/carga manual.
SELECT setval(
    pg_get_serial_sequence('messages', 'id'),
    COALESCE((SELECT MAX(id) FROM messages), 0) + 1,
    false
);