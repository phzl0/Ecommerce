-- Padrão Mercado Livre, etapa D4: foto de perfil.
-- Nome do arquivo (aleatório) em storage/perfis; a foto é recortada em quadrado de 256 px e só o dono a vê.
alter table usuarios add column foto_perfil varchar(80);
