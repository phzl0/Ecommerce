-- Comentários dos eventos públicos (22/12/2026): qualquer pessoa lê, ordenados por relevância; clientes curtem
-- comentários dos outros (uma vez cada) e não respondem. O admin pode ocultar um comentário.
alter table evento_opinioes add column oculta boolean default false not null;
create table evento_opiniao_curtidas (
  opiniao_id bigint not null references evento_opinioes(id) on delete cascade,
  usuario_id bigint not null references usuarios(id),
  criado_em timestamp not null,
  primary key (opiniao_id, usuario_id)
);
create index idx_evento_opiniao_curtidas_usuario on evento_opiniao_curtidas (usuario_id);
