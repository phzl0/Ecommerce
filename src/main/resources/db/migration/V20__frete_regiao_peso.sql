-- Frete próprio por região e peso (até o Melhor Envio, na fase de servidor). Valores iniciais
-- são sugestões e são editados em /admin/frete. Prazos em dias úteis.
create table frete_regioes (
  regiao varchar(20) primary key,
  nome varchar(40) not null,
  valor_ate_1kg numeric(10,2) not null check (valor_ate_1kg >= 0),
  valor_kg_adicional numeric(10,2) not null check (valor_kg_adicional >= 0),
  prazo_min_dias integer not null check (prazo_min_dias >= 1),
  prazo_max_dias integer not null,
  atualizado_em timestamp(6),
  atualizado_por varchar(255),
  check (prazo_max_dias >= prazo_min_dias)
);
insert into frete_regioes (regiao, nome, valor_ate_1kg, valor_kg_adicional, prazo_min_dias, prazo_max_dias) values
  ('SUDESTE', 'Sudeste', 19.90, 4.00, 2, 5),
  ('SUL', 'Sul', 22.90, 4.50, 3, 6),
  ('CENTRO_OESTE', 'Centro-Oeste', 26.90, 5.50, 4, 8),
  ('NORDESTE', 'Nordeste', 29.90, 6.50, 5, 10),
  ('NORTE', 'Norte', 34.90, 7.50, 7, 14);

create table frete_config (
  id smallint primary key check (id = 1),
  gratis_acima numeric(10,2),
  peso_padrao_kg numeric(10,3) not null check (peso_padrao_kg > 0),
  dias_postagem integer not null check (dias_postagem >= 0)
);
insert into frete_config (id, gratis_acima, peso_padrao_kg, dias_postagem) values (1, 299.00, 0.500, 1);

alter table pedidos add column prazo_entrega_min integer;
alter table pedidos add column prazo_entrega_max integer;
