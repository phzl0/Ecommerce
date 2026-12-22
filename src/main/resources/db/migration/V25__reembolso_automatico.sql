-- Decisões de 15/12/2026: reembolso automático quando a loja não responde a reclamação
-- "não recebi" no prazo, ou não confirma um cancelamento pedido antes do envio.
alter table loja_config add column reclamacao_dias_reembolso_auto int not null default 1;
alter table loja_config add column cancelamento_dias_confirmar int not null default 2;

-- Quando o sistema aprovou o reembolso sozinho. Com pagamento real ele continua PENDENTE
-- até o estorno no provedor; este campo evita aprovar (e alertar) duas vezes.
alter table pedido_reembolsos add column aprovado_automatico_em timestamp(6);
