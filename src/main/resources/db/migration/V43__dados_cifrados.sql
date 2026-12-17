-- Dados sensíveis passam a ser cifrados pela aplicação (AES-256-GCM, ver Cifra.java).
-- O texto cifrado é maior que o original; a cifragem dos valores já existentes é feita pela
-- aplicação na subida (CriptografiaLegado), porque a chave não fica no banco.

-- CPF: a unicidade passa para o índice (HMAC), já que o mesmo CPF cifrado duas vezes dá textos diferentes.
alter table usuarios alter column cpf type varchar(200);
alter table usuarios drop constraint if exists uq_usuarios_cpf;
alter table usuarios add column cpf_indice varchar(64);
alter table usuarios add constraint uq_usuarios_cpf_indice unique (cpf_indice);

-- Códigos digitais: o valor cifrado cabe em 1000 caracteres (código de até 500).
alter table digital_codigos alter column valor type varchar(1000);
