-- Tutorial do passe (etapa 6): mostrado uma vez por conta, na primeira entrada no passe.
-- Quem conclui ou pula ganha o bônus fixo de XP; o resultado e o passo alcançado alimentam o painel do admin.
alter table usuarios add column tutorial_passe_em timestamp;
alter table usuarios add column tutorial_passe_resultado varchar(12);
alter table usuarios add column tutorial_passe_passo smallint;
