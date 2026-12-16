-- Favoritos: guardados pelo produto principal (o card da loja representa a família de variações).
create table favoritos (
  id bigserial primary key,
  usuario_id bigint not null references usuarios(id) on delete cascade,
  produto_id bigint not null references produtos(id) on delete cascade,
  criado_em timestamp not null,
  constraint uk_favoritos unique (usuario_id, produto_id)
);
create index idx_favoritos_produto on favoritos(produto_id);

-- Sacola salva na conta: a mesma em qualquer aparelho. Preço e estoque continuam vindo do produto.
create table sacola_itens (
  id bigserial primary key,
  usuario_id bigint not null references usuarios(id) on delete cascade,
  produto_id bigint not null references produtos(id) on delete cascade,
  quantidade integer not null check (quantidade between 1 and 999),
  constraint uk_sacola_itens unique (usuario_id, produto_id)
);

-- Confirmação de e-mail. Contas antigas ficam sem confirmação até o cliente clicar no link.
alter table usuarios add column email_confirmado_em timestamp;
create table confirmacao_email (
  usuario_id bigint primary key references usuarios(id) on delete cascade,
  hash varchar(64) not null unique,
  enviado_em timestamp not null,
  expira_em timestamp not null
);

-- Vários endereços por cliente. O que já existia vira o principal.
alter table enderecos_entrega drop constraint enderecos_entrega_pkey;
alter table enderecos_entrega add column id bigserial primary key;
alter table enderecos_entrega add column apelido varchar(40);
alter table enderecos_entrega add column principal boolean not null default false;
update enderecos_entrega set principal = true;
create index idx_enderecos_usuario on enderecos_entrega(usuario_id);
create unique index uk_endereco_principal on enderecos_entrega(usuario_id) where principal;
