-- Titular da conta: adulto responsável com CPF (decisão da Fase 0, páginas 04 e 14 do Notion).
-- Contas antigas ficam sem os dados e precisam completá-los antes da próxima compra.
alter table usuarios add column cpf varchar(11);
alter table usuarios add column maioridade_declarada_em timestamp(6);
alter table usuarios add constraint uq_usuarios_cpf unique (cpf);
