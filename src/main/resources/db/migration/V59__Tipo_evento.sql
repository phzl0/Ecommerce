-- Tipo do evento (22/12/2026): os quatro fixos do mês (Corrida XP, Comunidade, Semana de Ofertas, Combo Level),
-- especiais e sazonais. Os eventos já publicados viram "especial". Só muda a apresentação na loja; as regras de
-- cada tipo novo entram depois, cada uma com a própria migração.
alter table eventos_semanais add column tipo varchar(20) default 'ESPECIAL' not null;
