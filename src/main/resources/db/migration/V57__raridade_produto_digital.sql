-- Raridade de produto digital escolhida no admin (lendario, epico, raro, comum; vazio = automática pelo tipo
-- do prêmio) e se o card mostra a etiqueta de raridade em cima. Produto físico sempre mostra a etiqueta.
alter table produtos add column raridade varchar(10);
alter table produtos add column raridade_etiqueta boolean not null default false;
alter table produtos add constraint ck_produtos_raridade check (raridade is null or raridade in ('lendario', 'epico', 'raro', 'comum'));
