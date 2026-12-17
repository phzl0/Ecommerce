-- A loja passou a dizer "carrinho" no lugar de "sacola". Só muda o texto padrão das missões; regras e XP ficam iguais.
update passe_missoes_template set titulo = 'Adicionar item ao carrinho' where titulo = 'Adicionar item a sacola';
update passe_missoes_template set descricao = 'Coloque 1 item no carrinho para testar a jornada.' where descricao = 'Coloque 1 item na sacola para testar a jornada.';
update passe_missoes_template set descricao = 'Adicione um produto ao carrinho, sem obrigação de compra.' where descricao = 'Adicione um produto à sacola, sem obrigação de compra.';
