-- Compre junto: o produto principal sugere até dois produtos, com desconto opcional sobre eles.
alter table produtos add column compre_junto_1_id bigint references produtos(id) on delete set null;
alter table produtos add column compre_junto_2_id bigint references produtos(id) on delete set null;
alter table produtos add column compre_junto_desconto integer;
alter table produtos add constraint ck_produtos_compre_junto_desconto
  check (compre_junto_desconto is null or compre_junto_desconto between 1 and 50);
-- Quanto o pedido economizou com o compre junto (já descontado dos preços dos itens).
alter table pedidos add column desconto_combo numeric(10,2) not null default 0;
