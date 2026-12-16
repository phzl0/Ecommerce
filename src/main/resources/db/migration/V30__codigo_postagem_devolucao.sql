-- Código de postagem da devolução (ex.: autorização dos Correios) e data limite para postar.
alter table pedido_devolucoes add column codigo_postagem varchar(60);
alter table pedido_devolucoes add column postar_ate date;
