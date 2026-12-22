-- Fim da temporada: prêmios liberados e não resgatados vão sozinhos para o Baú (FimTemporadaService).
-- bau_fechado_em marca a temporada já processada; automatico marca o resgate feito nesse fechamento.
alter table passe_temporadas add column bau_fechado_em timestamp;
alter table passe_recompensa_resgates add column automatico boolean default false not null;

-- Temporadas que já tinham acabado antes desta versão não são processadas de novo.
update passe_temporadas set bau_fechado_em = current_timestamp where fim_em < current_date;
