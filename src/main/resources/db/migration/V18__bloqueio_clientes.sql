-- Bloqueio de contas pelo admin (fraude, abuso de recompensas, pedido do titular).
alter table usuarios add column bloqueado boolean not null default false;
alter table usuarios add column bloqueado_em timestamp(6);
alter table usuarios add column bloqueado_por varchar(255);
alter table usuarios add column bloqueio_motivo varchar(300);
