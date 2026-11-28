-- Migration V7: Adiciona o perfil VISUALIZADOR à constraint da tabela usuarios
-- Remove a constraint antiga e recria aceitando o novo valor
ALTER TABLE usuarios DROP CONSTRAINT IF EXISTS usuarios_perfil_check;

ALTER TABLE usuarios
    ADD CONSTRAINT usuarios_perfil_check
        CHECK (perfil IN ('GERENTE', 'ATENDENTE', 'VISUALIZADOR'));

-- Seed: cria um usuário visualizador padrão (senha: visualizador123)
-- Senha gerada com BCrypt strength 10
-- A senha real pode ser alterada pelo GERENTE pelo endpoint /api/usuarios/{id}
INSERT INTO usuarios (nome, login, senha_hash, perfil, ativo)
VALUES ('Painel Visualização', 'visualizador',
        '$2a$10$N5gfNPGME62/N5JijyaxjuM4s9N7F3l4bqZRB0YyR5Lqp3H3H4Yhi',
        'VISUALIZADOR', true)
ON CONFLICT (login) DO NOTHING;
