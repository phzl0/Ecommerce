-- Decisões de 15/12/2026: um lembrete de avaliação N dias após a entrega (se o cliente ainda
-- não avaliou) e, para pedidos só digitais, o pedido de avaliação N dias após liberar o código.
alter table loja_config add column avaliacao_lembrete_dias int not null default 7;
alter table loja_config add column avaliacao_digital_dias int not null default 3;

-- Quando o e-mail extra de avaliação foi tratado (enviado ou dispensado); garante um só por pedido.
alter table pedidos add column avaliacao_lembrada_em timestamp(6);
