-- Migration V9: Tabela de configurações da pousada (valores de hospedagem e café da manhã)
-- e permissão de quarto_id nulo em historico_operacoes para auditoria global

ALTER TABLE historico_operacoes ALTER COLUMN quarto_id DROP NOT NULL;

CREATE TABLE IF NOT EXISTS configuracoes_pousada (
    id BIGINT PRIMARY KEY,
    valores_hospedagem TEXT NOT NULL,
    valor_cafe_individual NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    itens_cafe_manha TEXT NOT NULL,
    observacoes TEXT,
    atualizado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizado_por BIGINT REFERENCES usuarios(id)
);

INSERT INTO configuracoes_pousada (
    id,
    valores_hospedagem,
    valor_cafe_individual,
    itens_cafe_manha,
    observacoes,
    atualizado_em
) VALUES (
    1,
    '[{"tipo":"Single (Solteiro)","descricao":"1 pessoa","valorDiaria":150.00},{"tipo":"Casal","descricao":"Até 2 pessoas","valorDiaria":220.00},{"tipo":"Triplo","descricao":"Até 3 pessoas","valorDiaria":290.00},{"tipo":"Quádruplo","descricao":"Até 4 pessoas","valorDiaria":350.00}]',
    25.00,
    'Café, leite, suco natural, pão francês, pão de queijo, bolo caseiro, frutas da estação, ovos mexidos, queijo e presunto.',
    'Horário do café da manhã: 06h30 às 09h30.',
    CURRENT_TIMESTAMP
) ON CONFLICT (id) DO NOTHING;
