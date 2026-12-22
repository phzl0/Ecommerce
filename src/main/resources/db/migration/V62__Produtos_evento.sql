-- Produtos em destaque de cada evento (vitrine na página /eventos, 22/12/2026). O XP do evento continua valendo
-- para a compra inteira; a lista é só para mostrar.
create table evento_produtos (
  evento_id bigint not null references eventos_semanais(id) on delete cascade,
  produto_id bigint not null references produtos(id) on delete cascade,
  ordem int not null default 0,
  primary key (evento_id, produto_id)
);
create index idx_evento_produtos_produto on evento_produtos(produto_id);
