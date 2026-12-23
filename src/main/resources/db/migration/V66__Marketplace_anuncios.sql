-- Marketplace, etapa 2 (22/12/2026): anúncios de vendedores terceiros. vendedor_id vazio = produto da própria
-- LEVEL. envio_por: VENDEDOR (o vendedor separa e despacha, com rastreio no painel dele) ou LEVEL (o estoque fica
-- com a LEVEL, como o Full do Mercado Livre, e segue o fluxo de envio que já existe).
alter table produtos add column vendedor_id bigint references vendedores(id);
alter table produtos add column envio_por varchar(10) not null default 'LEVEL';
create index idx_produtos_vendedor on produtos (vendedor_id);
