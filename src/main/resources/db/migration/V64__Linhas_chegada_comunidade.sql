-- Missão da Comunidade, etapa 4 (22/12/2026): cada linha de chegada (25%, 50%, 75% e 100% da meta, e 0 = meta do
-- grupo) pode ter, além do XP, um cupom pessoal de uso único ou um produto (físico ou digital) que vai para o Baú.
-- Sem linha gravada valem o XP das regras (xp_marco e xp_grupo). Tudo determinístico (regra 7 do CLAUDE.md).
create table evento_comunidade_linhas (
  evento_id bigint not null references eventos_semanais(id) on delete cascade,
  marco integer not null,
  xp integer not null,
  cupom_percentual integer,
  produto_id bigint references produtos(id),
  primary key (evento_id, marco)
);

-- O que cada recibo entregou além do XP: o código do cupom e o item do Baú.
alter table evento_comunidade_premios add column cupom_codigo varchar(30);
alter table evento_comunidade_premios add column bau_item_id bigint references bau_itens(id);

-- Cupom de uso único preso a uma conta (prêmio da Missão da Comunidade): só o dono usa, e ele não aparece na lista
-- de campanhas do admin.
alter table cupons_campanha add column dono_id bigint references usuarios(id);
create index idx_cupons_campanha_dono on cupons_campanha (dono_id);
