-- Correio (redesenho, etapa 6): tirar a mensagem do sino não a apaga; ela continua no Correio.
-- Excluir de vez só pela página do Correio, que remove a linha.
alter table notificacoes add column oculta_sino boolean not null default false;
