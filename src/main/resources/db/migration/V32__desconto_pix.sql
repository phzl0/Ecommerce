-- O preço promocional (V28) passa a valer só no Pix. As colunas de produto são as mesmas; o período virou opcional.
-- Quanto o pedido economizou por escolher Pix. Maior que zero = só pode ser pago com Pix.
alter table pedidos add column desconto_pix numeric(10,2) not null default 0;
