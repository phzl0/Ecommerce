-- Pagamento aprovado até esta hora, em dia útil, conta como recebido no próprio dia.
alter table frete_config add column hora_corte integer not null default 12;
alter table frete_config add constraint ck_frete_hora_corte check (hora_corte between 1 and 23);
-- Hora de corte combinada com o cliente na compra. Nula nos pedidos antigos: contam do dia do pagamento, como antes.
alter table pedidos add column hora_corte integer;
