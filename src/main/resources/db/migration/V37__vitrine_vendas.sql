-- Cupom de campanha só aparece na loja quando o admin escolhe; os que já existem continuam ocultos.
alter table cupons_campanha add column publico boolean not null default false;

-- "Salvar para depois": continua na lista da sacola, fora da compra.
alter table sacola_itens add column salvo boolean not null default false;

-- "Foi útil" nas avaliações: um voto por cliente.
create table avaliacao_votos (
  id bigserial primary key,
  avaliacao_id bigint not null references avaliacoes(id) on delete cascade,
  usuario_id bigint not null references usuarios(id) on delete cascade,
  criado_em timestamp not null,
  constraint uk_avaliacao_votos unique (avaliacao_id, usuario_id)
);
create index idx_avaliacao_votos_usuario on avaliacao_votos(usuario_id);
