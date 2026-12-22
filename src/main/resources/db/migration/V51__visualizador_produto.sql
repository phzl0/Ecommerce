-- Etapa 8 do redesenho: visualizador com zoom e efeito 3D.
-- Fotos de cada ângulo do produto (sem a traseira) e a chave que liga o visualizador na loja.
alter table produtos add column visualizavel boolean not null default false;
alter table produtos add column foto_frente varchar(255);
alter table produtos add column foto_esquerda varchar(255);
alter table produtos add column foto_direita varchar(255);
alter table produtos add column foto_cima varchar(255);
alter table produtos add column foto_baixo varchar(255);
