-- Índices antes criados em tempo de execução por DatabaseIndexConfig (bancos existentes já os têm).
create index if not exists idx_produtos_ativo on produtos (ativo);
create index if not exists idx_produtos_categoria on produtos (categoria_id);
create index if not exists idx_produtos_nome on produtos (nome);
create index if not exists idx_pedidos_usuario on pedidos (usuario_id);
create index if not exists idx_pedidos_status on pedidos (status);
create index if not exists idx_pedidos_data on pedidos (data_pedido);
create index if not exists idx_itens_pedido on itens_pedido (pedido_id);
create index if not exists idx_itens_produto on itens_pedido (produto_id);
create index if not exists idx_avaliacoes_produto on avaliacoes (produto_id);
-- Redundante: usuarios.email já tem índice pela restrição UNIQUE.
drop index if exists idx_usuarios_email;
