-- "Avise-me quando chegar": some depois do aviso enviado.
create table avisos_estoque (
  id bigserial primary key,
  usuario_id bigint not null references usuarios(id) on delete cascade,
  produto_id bigint not null references produtos(id) on delete cascade,
  criado_em timestamp not null,
  constraint uk_avisos_estoque unique (usuario_id, produto_id)
);
create index idx_avisos_estoque_produto on avisos_estoque(produto_id);

-- Aviso de favorito com desconto: só com o consentimento do cliente (data guardada).
alter table usuarios add column aviso_desconto_em timestamp;
-- Último preço no Pix já avisado; nulo = nada a lembrar.
alter table favoritos add column desconto_avisado numeric(38,2);
