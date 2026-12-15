-- Migration V10: Auditoria de responsáveis por etapa (reserva, check-in, check-out, cancelamento e estorno)
-- Todas as colunas aceitam NULL para manter compatibilidade total com registros históricos anteriores.

ALTER TABLE hospedagens ADD COLUMN IF NOT EXISTS reservado_por_usuario_id BIGINT;
ALTER TABLE hospedagens ADD COLUMN IF NOT EXISTS checkin_por_usuario_id BIGINT;
ALTER TABLE hospedagens ADD COLUMN IF NOT EXISTS checkout_por_usuario_id BIGINT;
ALTER TABLE hospedagens ADD COLUMN IF NOT EXISTS cancelado_por_usuario_id BIGINT;
ALTER TABLE hospedagens ADD COLUMN IF NOT EXISTS cancelado_em TIMESTAMP;
ALTER TABLE hospedagens ADD COLUMN IF NOT EXISTS estornado_em TIMESTAMP;

ALTER TABLE hospedagens DROP CONSTRAINT IF EXISTS fk_hospedagens_reservado_por;
ALTER TABLE hospedagens ADD CONSTRAINT fk_hospedagens_reservado_por
    FOREIGN KEY (reservado_por_usuario_id) REFERENCES usuarios (id);

ALTER TABLE hospedagens DROP CONSTRAINT IF EXISTS fk_hospedagens_checkin_por;
ALTER TABLE hospedagens ADD CONSTRAINT fk_hospedagens_checkin_por
    FOREIGN KEY (checkin_por_usuario_id) REFERENCES usuarios (id);

ALTER TABLE hospedagens DROP CONSTRAINT IF EXISTS fk_hospedagens_checkout_por;
ALTER TABLE hospedagens ADD CONSTRAINT fk_hospedagens_checkout_por
    FOREIGN KEY (checkout_por_usuario_id) REFERENCES usuarios (id);

ALTER TABLE hospedagens DROP CONSTRAINT IF EXISTS fk_hospedagens_cancelado_por;
ALTER TABLE hospedagens ADD CONSTRAINT fk_hospedagens_cancelado_por
    FOREIGN KEY (cancelado_por_usuario_id) REFERENCES usuarios (id);
