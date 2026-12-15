-- Configurações editáveis no admin (/admin/configuracoes).
-- Linha única com prazos, limites e destino dos alertas; nulo = usar o padrão do código.
create table loja_config (
  id smallint primary key,
  email_alertas varchar(254),
  reclamacao_dias_resposta int not null,
  reclamacao_dias_sem_previsao int not null,
  perguntas_max_pendentes int not null,
  atualizado_em timestamp(6),
  atualizado_por varchar(254)
);
insert into loja_config (id, reclamacao_dias_resposta, reclamacao_dias_sem_previsao, perguntas_max_pendentes)
values (1, 2, 15, 5);

-- Um registro por tipo de e-mail automático; sem registro = ligado, com o texto padrão.
create table email_config (
  tipo varchar(60) primary key,
  ativo boolean not null,
  assunto varchar(150),
  intro varchar(1000),
  atualizado_em timestamp(6),
  atualizado_por varchar(254)
);
