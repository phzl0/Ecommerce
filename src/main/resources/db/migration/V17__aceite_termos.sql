-- Aceite dos termos de uso e da política de privacidade: versão aceita e quando.
-- Ao publicar uma nova versão (app.legal.versao), o cliente aceita de novo antes de comprar.
alter table usuarios add column termos_versao varchar(40);
alter table usuarios add column termos_aceitos_em timestamp(6);
