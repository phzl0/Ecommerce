-- Cancelamento pedido pelo cliente depois do pagamento e antes do envio (modelo marketplace).
-- Enquanto preenchido, o pedido não pode ser enviado e o reembolso total fica em análise.
alter table pedidos add column cancelamento_solicitado_em timestamp;
alter table pedidos add column cancelamento_motivo varchar(500);
create index idx_pedidos_cancelamento_solicitado on pedidos (cancelamento_solicitado_em);
