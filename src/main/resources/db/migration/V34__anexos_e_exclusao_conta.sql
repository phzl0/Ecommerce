-- Fotos enviadas pelo cliente. Nascem sem vínculo e são ligadas a uma mensagem, devolução ou avaliação.
create table anexos_cliente (
  id bigserial primary key,
  usuario_id bigint not null references usuarios(id) on delete cascade,
  arquivo varchar(60) not null unique,
  contexto varchar(20) check (contexto in ('ATENDIMENTO', 'DEVOLUCAO', 'AVALIACAO')),
  referencia_id bigint,
  criado_em timestamp not null,
  check ((contexto is null) = (referencia_id is null))
);
create index idx_anexos_referencia on anexos_cliente(contexto, referencia_id);
create index idx_anexos_usuario on anexos_cliente(usuario_id);

-- Conta excluída pelo titular (LGPD): dados pessoais apagados; pedidos ficam pelo prazo legal.
alter table usuarios add column excluida_em timestamp;
