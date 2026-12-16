-- Preço promocional por produto e período. O custo é interno (só admin) e obrigatório para
-- promover: a margem mínima da loja é conferida no servidor antes de salvar.
alter table produtos add column preco_promocional numeric(10,2);
alter table produtos add column promocao_inicio timestamp(6);
alter table produtos add column promocao_fim timestamp(6);
alter table produtos add column custo numeric(10,2);
alter table loja_config add column margem_minima_promocao int not null default 20;
