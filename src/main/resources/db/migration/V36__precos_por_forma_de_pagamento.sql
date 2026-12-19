-- Preço normal e preço no Pix de cada item no momento da compra: a troca de Pix para cartão (ou o contrário)
-- num pedido ainda não pago usa estes valores, e não o catálogo do dia. Nulos nos pedidos anteriores.
alter table itens_pedido add column preco_normal numeric(10,2);
alter table itens_pedido add column preco_pix numeric(10,2);
