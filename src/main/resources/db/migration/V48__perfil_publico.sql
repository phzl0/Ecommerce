-- Perfil público do cliente (etapa 8): endereço por código (nunca o id nem o e-mail),
-- nome de exibição opcional, chave para esconder o perfil e moldura escolhida (vazio = a melhor conquistada).
alter table usuarios add column perfil_codigo varchar(12);
update usuarios set perfil_codigo = substr(md5(random()::text || id::text || clock_timestamp()::text), 1, 10);
alter table usuarios alter column perfil_codigo set not null;
create unique index uk_usuarios_perfil_codigo on usuarios (perfil_codigo);

alter table usuarios add column nome_exibicao varchar(24);
alter table usuarios add column perfil_publico boolean not null default true;
alter table usuarios add column moldura varchar(20);
