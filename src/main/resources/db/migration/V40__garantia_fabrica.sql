-- Garantia do fabricante (meses), mostrada no produto e guardada no item do pedido como prometida na compra.
alter table produtos add column garantia_meses integer;
alter table itens_pedido add column garantia_meses integer;
alter table produtos add constraint ck_produtos_garantia_meses check (garantia_meses is null or garantia_meses between 1 and 120);
