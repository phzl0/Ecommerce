# CLAUDE.md — LEVEL COMMERCE

Contexto permanente para o Claude Code neste repositório. Leia este arquivo inteiro antes de qualquer tarefa.
Última revisão: 17/12/2026, feita sobre a branch `develop` (commit `ea88fed`). E-commerce da Fase A concluído; próxima etapa: gamificação (Fase B).

---

## 1. O projeto em uma frase

E-commerce gamificado: o cliente compra produtos normais e, com compras e interações, ganha XP, sobe níveis num **passe por temporada**, cumpre **missões**, participa de **eventos**, acumula **VIP** e resgata **recompensas**. O objetivo do MVP é validar com clientes reais se isso aumenta retenção e recompra.

Princípio: **primeiro um e-commerce correto e confiável; a gamificação vem por cima, nunca no lugar.** Uma loja que erra pedido, estoque ou pagamento não valida nada.

Fase atual: **tudo roda localmente (Docker Compose) até o MVP ficar completo e estável.** Só depois migramos para um servidor (ver seção 10).

Ordem de foco:
1. **E-commerce completo para operar** (loja, pedidos, pagamento, atendimento, administração, aspectos legais).
2. **Depois, as novas implementações de gamificação.** Até lá, a gamificação existente só recebe correções de bugs e de segurança.

**Itens que só podem ser testados com servidor real** (domínio, HTTPS público, webhook externo, provedor de e-mail real, backup em nuvem) **não bloqueiam o trabalho local.** Implemente a parte que funciona localmente, deixe o restante registrado na seção 13 com o aviso `⏳ SERVIDOR` e resolva tudo no final, junto com a migração.

---

## 2. Regras de trabalho (obrigatórias)

1. **Nunca faça commit direto em `main` ou `develop`.** Crie uma branch por tarefa: `feat/...`, `fix/...`, `chore/...`, e abra PR para `develop`.
2. **Antes de terminar qualquer tarefa, rode `sh mvnw test`.** Se mexeu em fluxo de tela, rode também os testes e2e (seção 4). Não entregue com teste falhando.
3. **Mudança de banco = nova migração Flyway.** Nunca edite uma migração já existente (`V1`…`V19`). Nunca use `ddl-auto=update`. Próxima migração: `V69`.
4. **Não toque no `.env`, em credenciais nem em chaves.** Não imprima segredos em log, teste ou commit.
5. **Nunca rode `docker compose down -v`** nem nada que apague volumes ou o banco local.
6. **Não implemente decisões de negócio por conta própria.** Se a tarefa depende de algo da seção 8, pare e pergunte.
7. **Nenhuma mecânica de sorte.** Nada de sorteio, roleta, caixa surpresa, "chance de ganhar" ou prêmio aleatório. No Brasil isso exige autorização prévia da SPA/Ministério da Fazenda (Lei 5.768/1971). Toda recompensa precisa ser determinística: fez X, ganha Y.
8. **Preço, desconto, XP e estoque são sempre calculados no servidor.** Nunca confie em valor vindo do navegador.
9. Prefira mudanças pequenas e testadas a refatorações grandes. Ao mexer em `PasseService` (1.150 linhas), extraia a parte tocada para uma classe menor, sem mudar comportamento.
10. Ao terminar, resuma: o que mudou, como testar, e o que ficou pendente (incluindo itens `⏳ SERVIDOR` novos).

---

## 3. Stack e estrutura

| Camada | Tecnologia |
|---|---|
| Backend | Java 17, Spring Boot 3.5, Spring Security (login por sessão + CSRF), JPA/Hibernate |
| Banco | PostgreSQL 17, migrações Flyway (`ddl-auto=validate`) |
| Vitrine | Preact 11 pela camada compatível com React (`preact/compat`) + `htm`, em `src/main/resources/static/app/`, servido pela própria loja (`vendor/react-bundle.js`, gerado em `scripts/vendor`) |
| Admin | Thymeleaf em `src/main/resources/templates/admin/` |
| Pagamento | Mercado Pago Checkout Pro + webhook assinado (desativado por padrão) |
| E-mail local | Mailpit (http://localhost:8025) |
| Testes | JUnit (H2 por padrão; PostgreSQL via `TEST_DB_*`), Playwright em `e2e/` |
| CI | `.github/workflows/ecommerce.yml` — job `test` e job `postgres` (inclui e2e) |

Pacote raiz: `com.paulo.ecommerce`

```
config/       segurança, cache, inicialização de dados, handlers de erro
controller/   rotas web (Thymeleaf) e APIs /api/**
service/      regras de negócio (PasseService, PedidoService, PagamentoService são os centrais)
model/        entidades JPA
repository/   Spring Data
dto/api, dto/store   contratos das APIs
resources/db/migration/   migrações SQL V1–V7
java/db/migration/        migrações Java V8–V14
docs/PAGAMENTOS_E_PASSE.md   regras do passe e operação de pagamentos
```

---

## 4. Como rodar e testar localmente

```bash
python3 scripts/init_env.py --demo     # só na primeira vez; cria o .env
sudo docker compose up --build -d
sudo docker compose logs -f app        # esperar "Started EcommerceApplication"
```

- Loja: http://localhost:8080
- Admin: http://localhost:8080/admin — `admin@level.local` / `AdminLocal123!` (só no perfil local de demonstração)
- E-mails de teste: http://localhost:8025
- Aprovar pagamento sem cobrar: Admin → pedido → **Simular pagamento aprovado**

Testes:

```bash
sh mvnw test                 # unitários e integração (H2)
npm install && npm run test:e2e   # precisa da stack do Compose rodando
```

---

## 5. Escopo do MVP

Legenda: ✅ existe e funciona · ⚠️ existe mas incompleto · ❌ não existe · ⏳ depende de servidor real

### Loja (cliente)
| Item | Status | Observação |
|---|---|---|
| Catálogo, busca, filtros, variações (SKU), galeria | ✅ | |
| Página de produto, avaliações (só com compra aprovada) | ✅ | |
| Sacola e checkout com endereço | ✅ | |
| Pagamento real (PIX/cartão via Mercado Pago) | ⚠️ ⏳ | Integrado, mas desativado; validar com credenciais de teste exige webhook público |
| Frete | ⚠️ | Faixas fixas, não é cotação real |
| Cadastro, login, recuperação de senha | ✅ | |
| Cadastro de adulto responsável (CPF + 18 anos) | ✅ | Titular maior de idade, CPF único (cifrado) |
| Perfil, histórico e detalhe de pedidos | ✅ | |
| Cancelar pedido, pedir troca/devolução, falar com atendimento | ✅ | |
| Produtos digitais (arquivo/código) após pagamento | ✅ | |
| Notificações (sino) | ✅ | |
| Favoritos, sacola salva na conta, vários endereços, confirmação de e-mail | ✅ | PR #43; confirmar e-mail não bloqueia a compra |
| Fotos em devolução/atendimento, central de ajuda, baixar dados e excluir conta, feriados no prazo | ✅ | PR #44 |
| Avise-me, aviso de favorito com desconto (opt-in), vistos recentemente, busca com sugestões, filtros, fotos em avaliações | ✅ | |
| Termos de uso e política de privacidade | ✅ | Rascunho com aceite versionado; revisar o texto final antes do deploy |

### Gamificação (cliente)
| Item | Status | Observação |
|---|---|---|
| Passe por temporada (30 níveis, trilha gratuita + Premium) | ✅ | |
| Missões (check-in, navegação, sacola, avaliação, compra) | ✅ | |
| Eventos semanais (ex.: XP em dobro) e selos | ✅ | Tipos (4 fixos no mês, especiais e sazonais), vitrine de produtos, comentários públicos, Missão da Comunidade com pódio e prêmios por linha (22/12/2026) |
| VIP e Baú de recompensas (digitais e físicas) | ✅ | |
| Cupons pessoais de uso único | ✅ | |
| XP só após pagamento confirmado; reembolso recalcula XP | ✅ | Regra crítica, ver seção 9 |
| Ranking | ❌ | Se entrar, sem prêmio por posição (ver regra 7 e seção 8) |

### Administração
| Item | Status | Observação |
|---|---|---|
| Dashboard e indicadores do teste (seção 7) | ✅ | `/admin/relatorios/indicadores` |
| Produtos, categorias, imagens, variações | ✅ | |
| Estoque com reservas e histórico auditado | ✅ | |
| Pedidos: status, separação, envio, rastreio, entrega | ✅ | Rastreio manual |
| Atendimento, trocas, devoluções, reembolsos | ✅ | Reembolso financeiro ainda é simulado |
| Conciliação de pagamentos | ✅ | |
| Temporadas: editor, prêmios, missões, prévia, publicação | ✅ | |
| Eventos | ✅ | |
| VIP / Baú | ✅ | |
| Gestão de clientes (listar, buscar, ver histórico, bloquear) | ✅ | |
| Cupons/promoções de campanha (fora do passe) | ✅ | |
| Relatórios e exportação (vendas, clientes, CSV) | ✅ | Também importação de produtos por planilha |

---

## 6. Erros e riscos encontrados (corrigir nesta ordem)

Levantados por leitura do código em 14/12/2026. O build não foi executado nessa revisão; o CI do último commit da `develop` passou (jobs `test` e `postgres`). **Confirme cada item no código antes de corrigir** e escreva um teste que reproduza o problema.

### P0 — corrigir antes de qualquer outra feature
Itens 1 a 3 ✅ (senha atual exigida, webhook fora do fluxo vai para conciliação, perfil explícito obrigatório).
1. **Troca de senha sem pedir a senha atual.** (confirmado no código em 14/12/2026)
   `PUT /api/account/profile` (`AccountApiController.updateProfile`) chama `UsuarioService.atualizarPerfil`, que troca a senha sem verificar a atual. Quem tiver a sessão aberta toma a conta.
   Corrigir: exigir `senhaAtual` no `UpdateProfileRequest`, validar com o `PasswordEncoder`, e encerrar as outras sessões do usuário (`SessionRegistry`) após a troca.
   Obs.: a branch `fix/exigir-senha-atual-ao-trocar-senha` (PR #4) aponta para o mesmo commit da `develop`; a correção nunca foi feita. Fazer numa branch nova e fechar o PR #4.

2. **Webhook com pagamento aprovado fora do fluxo vira loop de 503.**
   Em `PagamentoService.processarWebhook`, se o pedido já foi cancelado/expirou ou o valor não confere, o método lança exceção, o controller responde 503 e o Mercado Pago reenvia a notificação repetidamente. O cliente pagou e nada registra isso.
   Corrigir: gravar o pagamento num estado de conciliação pendente, notificar o admin, aparecer na tela de conciliação e responder 200. Reservar o 503 só para falha temporária ao consultar a API do provedor.
   Local: testar com webhook simulado e assinado (segredo de teste). A validação com o Mercado Pago real é `⏳ SERVIDOR`.

3. **Perfil padrão é `local`.**
   `application.properties` usa `spring.profiles.active=${SPRING_PROFILES_ACTIVE:local}`. Um deploy que esqueça a variável sobe com perfil de desenvolvimento.
   Corrigir: o padrão não pode ser `local`. Sem perfil definido, falhar na inicialização ou usar um perfil seguro. O Compose já define `local` explicitamente.

### P1 — corrigir antes do teste com clientes reais
4. ✅ (PR #18) **Nome na fatura do cartão:** `statementDescriptor("MinhaLoja")` em `PagamentoService.criarPreferencia`. Trocar para "LEVEL" (ou o nome comercial definido) e tornar configurável.
5. ✅ parte local (PR #19) **Limite de tentativas de login burlável em produção.** O filtro em `SecurityConfig` usa `request.getRemoteAddr()`; com `server.forward-headers-strategy=framework` o IP vem do `X-Forwarded-For`, que o cliente pode forjar. Confiar só no proxy da hospedagem e somar um limite por conta (e-mail), não só por IP.
   Local: o limite por conta. A configuração do proxy confiável é `⏳ SERVIDOR`.
6. ✅ (PR #21) **React carregado do esm.sh em tempo de execução** e CSP com `'unsafe-inline'` em `script-src`. Empacotar as dependências no próprio app (servir de `/app/`), remover o esm.sh da CSP e eliminar scripts inline. Já listado como pendência no README.
7. ✅ (PR #20) **Dockerfile não está pronto para servidor pequeno:** roda como root, recompila todas as dependências a cada build e não limita memória da JVM. Adicionar usuário sem privilégio, camada de cache das dependências e `-XX:MaxRAMPercentage=75`.

### P2 — limpeza
Itens 8 a 16 ✅ (PR #35; higiene em 17/12/2026: PRs #4, #9–#40 e issue #3 fechados, conteúdo já na `develop`). O PR #2 (`develop` → `main`) fica aberto até o deploy.
8. `DatabaseIndexConfig` cria índices em tempo de execução, fora do Flyway. Mover para uma nova migração (`V20` ou seguinte) e remover a classe.
9. `spring-boot-starter-data-redis` está no `pom.xml`, mas o cache padrão é em memória e não existe Redis no Compose. Remover a dependência (e os beans Redis do `CacheConfig`) até precisar.
10. `server.tomcat.max-threads` e `min-spare-threads` estão com nomes antigos e são ignorados. Usar `server.tomcat.threads.max` / `threads.min-spare`.
11. `System.out.println` em `DataInitializer`, `PerformanceInterceptor`, `MercadoPagoConfiguration`, `DatabaseIndexConfig`, `EmailService`. Trocar por logger (SLF4J).
12. `PagamentoController.buildPaymentRedirect` concatena `preference_id` na URL sem codificar. Usar `UriComponentsBuilder`.
13. `PagamentoService`: variável `PreferenceClient client` não usada; `iniciarFluxoPagamento` busca o mesmo pedido 3 vezes.
14. `scripts/init_env.py`: `quote()` escapa com barra invertida dentro de aspas simples, mas o Compose não interpreta escapes em aspas simples. Senha com `'` ou `\` fica errada. Usar aspas duplas com o escape correto ou recusar esses caracteres.
15. `application-prod.properties` tem comentário desatualizado ("para produção, utilizar Flyway"). Já usa.
16. Higiene do repositório: `main` parada desde 29/10; PR #2 (`develop` → `main`) aberto; PR #4 duplicado; issue #3 sem descrição. Resolver depois dos P0.

### Gamificação — riscos a corrigir quando a fase de gamificação começar
17. ✅ (17/12/2026) Todo crédito e estorno de XP e VIP trava a conta do cliente antes (`findLockedByEmail`/`findLockedById`), inclusive o impacto do reembolso. Crédito novo de XP ou VIP precisa travar a conta do mesmo jeito; `GamificacaoConcorrenciaIntegrationTest` garante.
18. ✅ (17/12/2026) Com a conta travada, a mesma ação repetida ao mesmo tempo conta uma vez, sem erro 500 (mesmo teste).
19. ✅ Decidido (14/12/2026): XP de compra entra na temporada do mês da **aprovação do pagamento** — é o comportamento atual (`YearMonth.now()` no momento da aprovação). Não trocar por `pedido.temporada_passe_id`. O cliente é avisado na compra do Premium, numa nota discreta na página do passe e nos termos.

---

## 7. Métricas que o MVP precisa medir

O teste existe para responder perguntas. O dashboard do admin precisa mostrar, por período:

1. **Progressão sem compra:** % de clientes que sobem ao menos 3 níveis do passe só com ações gratuitas nos primeiros 30 dias.
2. **Engajamento em eventos:** % de clientes ativos que interagem com algum evento.
3. **Conversão de produto físico:** visualizou → iniciou checkout → pagamento aprovado, só para produtos físicos.
4. **Recompra:** % de clientes com mais de 1 pedido aprovado em 60–90 dias.

Separar sempre os números de produtos digitais e físicos. Calcular direto do banco (histórico de XP, pedidos, interações), sem ferramenta externa.

---

## 8. Decisões de negócio

Decididas em 14/12/2026 (não mudar sem perguntar):

- **Referência operacional:** o modelo do Mercado Livre (compra, envio, confirmação, devolução). Melhorias próprias vêm depois.
- **Boleto:** fora por enquanto (só Pix e cartão). Volta só com reserva de pedido compatível com a compensação.
- **Entrega:** o pedido vira Entregue quando o cliente confirma o recebimento; no futuro, também pela confirmação da transportadora (API). Prazos de devolução (7 dias) e troca por defeito (90 dias) contam da entrega.
- **Frete:** tabela própria por região e peso agora; Melhor Envio (cotação, etiqueta e rastreio) na Fase C (`⏳ SERVIDOR`).
- **Parcelamento no cartão:** juros por conta do cliente (a loja não assume "sem juros").
- **Empresa:** MEI. Nota fiscal para pessoa física em geral dispensada; confirmar com contador e limite anual de faturamento.

- **Nicho de lançamento:** começar com periféricos gamer e códigos digitais com estoque de chaves (já suportados). Recarga por ID do jogador fica para quando houver fornecedor com API fechado.
- **Dropship:** manter estoque próprio até haver fornecedor definido.
- **Passe Premium pago:** ~~fora do primeiro teste~~ **reativado em 21/12/2026**: a venda volta, com um card de compra no banner do passe e no passe da página inicial, destacando um prêmio lendário físico garantido. Se entrar depois, preço bem menor que os R$ 79 demonstrativos (faixa R$ 9,90–19,90).
- **Ranking:** fora do MVP. Se entrar, apenas reconhecimento, sem prêmio exclusivo para posições.
- **E-mail transacional:** Amazon SES (AWS), configurado na Fase C (`⏳ SERVIDOR`: verificar domínio com SPF/DKIM/DMARC, sair do sandbox do SES, credenciais SMTP só em variável de ambiente). Login com Google depois do lançamento.
- **Canal de atendimento:** um e-mail de atendimento agora (termos e rodapé, `app.empresa.email`). WhatsApp depois.
- **Temporada do XP de compra:** mês da aprovação do pagamento (item 19), com aviso ao cliente.
- **Divergência de pagamento:** o cliente é avisado (uma notificação por pagamento, sem o motivo interno).

Pós-venda, decididas em 15/12/2026 (prazos ajustáveis em Admin → Configurações):

- **"Não recebi meu pedido":** a loja responde em até 2 dias úteis. Sem resposta no prazo, o reembolso é aprovado automaticamente alguns dias depois (número de dias configurável).
- **Cancelamento de pedido pago antes do envio:** se a separação ainda não começou, o reembolso é aprovado na hora. Se já começou, a loja tem 2 dias úteis para confirmar; depois disso, é aprovado automaticamente.
- **Devolução por arrependimento (7 dias):** a loja paga o frete da volta.
- **Avaliação:** um único lembrete por e-mail 7 dias após a entrega, se o cliente ainda não avaliou (liga/desliga no admin). Pedidos só digitais recebem o pedido de avaliação 3 dias após a liberação do código.
- **Tabela de frete:** os valores atuais são exemplos; revisar com os custos reais antes do deploy (seção 13).
- **Deploy:** nada de deploy antecipado. Tudo local; servidor só na Fase C, mesmo que o cronograma do Notion (página 25) diga outra coisa.

Fechamento do e-commerce, decididas em 15/12/2026:

- **Desconto só no Pix (16/12/2026):** por produto escolhido no admin (a ideia é nos mais caros), com ou sem período, sem derrubar a margem mínima (Admin → Configurações; padrão 20%). No cartão vale o preço normal. Pedido com preço de Pix abre o Mercado Pago sem cartão (PR #40).
- **Parcelamento na vitrine:** texto "em até 12x no cartão, com juros"; o valor da parcela aparece só no Mercado Pago.
- **Hora de corte:** 12h em dia útil, ajustável em Admin → Frete e prazos (PR #39).
- **Visual gamer (16/12/2026, substitui as cores anteriores):** verde neon, escuro e luz diagonal, sem botão de modo claro/escuro. **Onde há produtos o fundo é um branco mais escuro (`#ebedea`) com cartões brancos** (`claro.css`, páginas em `LIGHT_PAGES` no `main.js`): início, catálogo, ofertas, produto, carrinho, pagamento e toda a conta (perfil, pedidos, Correio); as vitrines no fim do passe e das missões ficam em faixa branca. Seguem escuros: cabeçalho (hexágonos discretos só no começo, à esquerda), banners, passe e login; o rodapé e os cartões de missão ficaram brancos em 20/12/2026. O admin abre escuro e tem botão de modo claro (vale no navegador). Títulos de seção em etiqueta verde inclinada; na página do produto, título simples com uma linha acima. Favoritar só na página do produto. A loja diz "carrinho" (o endereço e o código ainda usam `sacola`). No branco, texto verde usa `#2a7a0a`; o neon fica nos botões. As cores são variáveis em `static/app/level-brand.css` (loja, admin, termos e erro usam as mesmas; nada de cor solta nos outros estilos). Hexágonos, feixes, títulos em itálico maiúsculo e etiquetas em paralelogramo ficam em `gamer.css`. Efeito forte só nos banners e na entrada. Nome de produto, preço e situação do pedido ficam em fonte normal. Foto de produto sempre em quadro claro (`--lc-frame`). A estrutura segue o padrão Mercado Livre (`loja.css`). Referências em `docs/referencias`: só inspiração, sem copiar logos, textos, fotos nem padrões.
- **Correio e avisos (17/12/2026):** toda notificação fica no Correio (`/conta/correio`, `correio.js`), por tipo (`Notificacao.Tipo`, deduzido da página de destino); o sino mostra as últimas. Anúncios saem de Admin → Anúncios para todas as contas ativas, sem e-mail, e podem ser retirados. Confirmações usam `confirmar.js` (loja e admin), nunca o `confirm()` do navegador.
- **Google, WhatsApp e confiança (17/12/2026):** cada página da loja sai do servidor com título, descrição, prévia de compartilhamento e dados do Google (`MetaPaginaService`, entregue por `ProdutoController`); páginas da conta e da compra levam `noindex`. `robots.txt` e `sitemap.xml` usam `app.url`. Comprovante do pedido em `/pedidos/{id}/comprovante` (só o dono, depois do pagamento; não é documento fiscal). Garantia de fábrica por produto (`garantia_meses`, guardada no item do pedido). Catálogo ordena também por mais vendidos e mais bem avaliados. Os e-mails usam as cores da marca escritas no próprio HTML (programas de e-mail não leem as variáveis de `level-brand.css`).
- **Bloco 2 da loja (17/12/2026):**
  - **Comparar:** até 4 produtos, guardados só no navegador (`comparar.js`, página `/comparar`, sem indexação).
  - **Compre junto:** no produto principal, até 2 SKUs sugeridos e um desconto de 1% a 50% sobre eles (`CompreJuntoService`). Vale para as unidades sugeridas até a quantidade do principal e não se soma ao Pix (vale o menor preço). Sem custo, ou abaixo da margem mínima, não há desconto. O pedido guarda `desconto_combo` e o preço de cada item; a linha do item pode se dividir em duas.
  - **Planilha:** `.xlsx` e CSV, até 1.000 linhas e 2 MB, sem biblioteca externa (`service/planilha/Planilha.java`). A prévia executa tudo e desfaz; a importação grava só as linhas sem erro. SKU novo entra como rascunho; o estoque muda por ajuste com motivo "Importação de planilha".
  - **Equipe:** 4 funções: Dono (`ADMIN`), Operação, Atendimento e Catálogo. O que cada uma abre fica em `AcessoEquipe` (a segurança e o menu usam a mesma lista). Só o dono abre `/admin/equipe`, configurações, relatórios, frete, passe e eventos. Atendimento não reembolsa.
  - **Duas etapas no admin:** código de 6 dígitos por e-mail a cada sessão (`VerificacaoAdminService` e `VerificacaoAdminFilter`). Vale 10 minutos, aceita 5 tentativas e pode ser reenviado depois de 1 minuto. Liga e desliga em `APP_ADMIN_VERIFICACAO`; os testes desligam, menos `VerificacaoAdminIntegrationTest`. Nos testes de tela, `e2e/admin.js` lê o código.
- **Segurança e criptografia (17/12/2026):**
  - CPF, códigos digitais e arquivos digitais ficam cifrados no banco (AES-256-GCM, `Cifra.java`, conversores em `model/Cifrados.java`). Para unicidade e busca usa-se um índice HMAC (`cpf_indice`, `digital_codigos.hash`). Dado sensível novo deve seguir o mesmo caminho. Nunca gravar o valor aberto, nem em log.
  - A chave vem de `APP_CRIPTO_CHAVE` (32 bytes em Base64). Sem ela o perfil `prod` não sobe. No local, sem a variável, a chave é criada em `storage/chaves/cripto-local.key`. Para passar a usar a variável, copie o conteúdo desse arquivo para ela: uma chave diferente não abre os dados já cifrados.
  - Dados gravados antes da V43 são cifrados na subida (`CriptografiaLegado`).
  - Cabeçalhos: CSP sem scripts de fora, `object-src 'none'`, `frame-ancestors 'self'`, Permissions-Policy, COOP; cookies `SameSite=Lax`. Limites por IP: cadastro (30/h) e CEP (60/min), somados aos de login, recuperação de senha e código do admin.
  - `AcessoEntreContasIntegrationTest` garante que um cliente não abre nem altera o pedido de outro; rota nova da conta precisa entrar nele.
- **Loja leve (17/12/2026), regras para não pesar em celular fraco (valem também para a gamificação):**
  - A página da loja sai do `LojaAssets`: endereços `/app/v-<versão>/…` guardados por 1 ano (a versão muda sozinha com o conteúdo), CSS do `index.html` num arquivo só (`loja.pacote.css`, mesma ordem) e `modulepreload` dos módulos da primeira tela e da rota pedida. CSS novo da loja entra no `index.html`; rota nova com página própria entra em `LojaAssets.ROTAS`.
  - Páginas grandes são carregadas sob demanda em `main.js` (`sobDemanda`). Página nova vai para um módulo próprio e entra por ali, não por `import` no topo. Gamificação: `passe.js` (página do passe), `passe-inicio.js` (resumo do passe na página inicial; dados comuns em `passe-dados.js`), `missoes.js`, `bau.js` (Baú e entrega de prêmio), `vip.js`, `colecao.js` (produtos digitais), `eventos-pagina.js` (página `/eventos`), `eventos.js` (selos e coleção, usado também pelo perfil), `tutorial.js` (só enquanto a conta não viu o tutorial) e `perfil.js`. `/perfil` e `/pedidos` também saem do `LojaAssets` (`ProdutoController`).
  - Formatadores `Intl` só via `formatador()` de `common.js` (criar um é caro, principalmente de data). Nada caro no topo dos módulos. Preço usa `currency()`, que escreve o "R$ 1.234,56" à mão (mesma saída do Intl, inclusive o arredondamento): o formatador de moeda levava ~220 ms para nascer no celular simulado, em toda página com preço.
  - Imagem fora da primeira tela usa `loading="lazy" decoding="async"`. Fotos enviadas são reduzidas para 1600 px.
  - Listas da loja buscam dados em lote (`ProdutoRepository.familias`, `hibernate.default_batch_fetch_size=50`); `DesempenhoIntegrationTest` limita as consultas do catálogo.
  - A vitrine roda em Preact (25 KB em vez dos 143 KB do React). O código continua escrito como React (`React.lazy`, hooks, `createRoot`); recurso do React que não exista no `preact/compat` não entra.
  - Medição de referência (celular simulado: CPU 6x mais lenta, 4G ruim): primeira visita sem pular a tela (CLS 0) e metade das requisições; primeiro conteúdo em cerca de 2,9 s na primeira visita e 1 s na segunda.
- **Gamificação (17/12/2026):**
  - XP de missão entra sozinho (sem botão "coletar"); a tela mostra o ganho com animação.
  - Missões ligadas à conta (etapa 3): o serviço de origem publica `AcaoPasseEvento` e `MissoesContaService` conta depois do commit, numa transação própria (falha no passe nunca desfaz favorito, cadastro ou confirmação). "Completar perfil" = titular completo + um endereço salvo; ele e "confirmar e-mail" valem uma vez por conta (somem nas temporadas seguintes) e também são conferidos ao abrir o passe. Sequência de dias (`SequenciaDias`) conta check-ins seguidos; o progresso é a sequência atual, não uma soma. Valores de XP das missões novas são exemplos.
  - Fim da temporada (etapa 4): `FimTemporadaService` roda de hora em hora e, para cada temporada acabada e ainda não fechada (`passe_temporadas.bau_fechado_em`), guarda no Baú as recompensas liberadas e não resgatadas (resgate com `automatico = true`, que vale como resgatado no último dia; Premium só para quem o tinha até o fim). Cada cliente numa transação própria com a conta travada; a temporada só é marcada fechada quando todos deram certo. Prêmio físico com opções fica no Baú como "escolher" e o estoque só é reservado na escolha (`BauService.escolher`). Temporadas acabadas antes da V45 não são processadas.
  - Baú e VIP (etapa 4): o Baú é um inventário (itens do Baú + benefícios do passe numa grade, com filtros e "pedem ação"); o VIP é uma escada (topo = degrau mais alto) e mostra quanto rende cada fonte, com a compra em destaque (`ganhos` em `/api/account/vip`). Painéis de jogo escuros dentro da conta clara usam `.lc-jogo-painel` (cores escuras em `level-brand.css`, estilos em `bau.css`).
  - Eventos (etapa 5): faixa no topo das páginas de compra e do passe com o evento em andamento (ou o próximo que começa em até 48 h) e contagem regressiva (`FaixaEvento` em `jogo.js`). O evento vem na própria página (`<meta name="lc-evento">`, `EventoFaixaService`, guardado 1 minuto e limpo ao publicar), para a faixa sair junto com o cabeçalho, sem a tela pular; só dados públicos, escapados. Fechada, some até o fim da sessão do navegador. Coleção de selos na aba Progresso do perfil (conquistados, prontos para resgatar, em andamento, perdidos). Cor do selo pelo multiplicador do evento (fixa). Estilos em `eventos.css`.
  - Tutorial na primeira entrada no passe, que pode ser recusado. Quem conclui **ou pula** ganha um bônus fixo de XP automaticamente. O "já viu" fica guardado na conta.
  - Tutorial (etapa 6): convite e 6 passos (passe → missão fácil → XP → recompensa → Baú → VIP), `tutorial.js` (sob demanda) e `tutorial.css`. Desde o redesenho (etapa 7) é um tour guiado pelas páginas, descrito abaixo. Vem em `tutorial` de `/api/pass/current` enquanto a conta não o encerrou; `POST /api/pass/tutorial` encerra (`TutorialPasseService`, conta travada) e credita o bônus uma única vez (`app.pass.tutorial-xp`, exemplo: 50 XP; referência `TUTORIAL-PASSE`). A conta guarda quando, se concluiu ou pulou e o passo alcançado (`usuarios.tutorial_passe_*`, V46), para o painel da etapa 7. Os textos ficam em `TutorialPasse` até o admin poder editá-los (etapa 7).
  - Admin da gamificação (etapa 7, `AdminGamificacaoController`):
    - **Ajuste manual** de XP ou pontos VIP na ficha do cliente → "Ver como cliente" (`AjusteGamificacaoService`). Só o dono ajusta; o atendimento pode ver como o cliente.
    - O ajuste exige motivo e guarda o autor (`gamificacao_ajustes`, V47).
    - XP vale na temporada do mês e entra na soma do `recalcularXp`. VIP vira um movimento `AJUSTE-<id>`.
    - O ajuste é limitado ao que a conta permite: nada abaixo de zero nem acima do teto. Assim, um ajuste negativo não come ganhos futuros.
    - O cliente vê "Ajuste da loja", sem o motivo.
    - **Ver como cliente:** passe, missões, Baú, VIP e selos, só consulta (`VisaoClienteService`).
    - **Tutorial:** `/admin/tutorial` edita título e texto de cada passo (`tutorial_passos`; os textos de fábrica ficam em `TutorialPasse.PADRAO` e são gravados na subida). O painel mostra concluídos, pulados e onde quem pulou parou; o passo 0 é o convite.
    - **Calendário:** `/admin/calendario` mostra temporadas (começo e fim), eventos e missões especiais com data. Missões que valem a temporada toda ficam só na lista.
    - **Destaque escolhido pelo admin:** coluna `destaque` da recompensa, no editor da temporada. Vazio = automático pelo tipo. É só visual: pode mudar mesmo com a temporada publicada.
  - Molduras e perfil de jogador (etapa 8, parte 1; decidido em 19/12/2026):
    - **Molduras** de avatar em SVG desenhado no código (`molduras.js`, `molduras.css`): Aro de Bronze (comum, nível 1), Guarda de Prata (rara, nível 10), Selo das Runas (épica, nível 20) e Coroa do Campeão (lendária, nível 30).
    - Liberam pelo nível mais alto já alcançado no passe, em qualquer temporada (`PerfilPublicoService.MOLDURAS`). O cliente escolhe uma; vazio = a melhor que tiver.
    - Grandes (perfil) são animadas. Abaixo de 72 px ficam paradas e sem enfeites externos (avaliações).
    - Pets, personagens e roupas ou acessórios de avatar ficam para um sprint próprio. Molduras de VIP, evento e prêmio da trilha também ficam para depois.
    - **Perfil de jogador** público em `/jogador/{código}`. O código é aleatório (`usuarios.perfil_codigo`, V48), nunca o id ou o e-mail. Abre pelo "Ver perfil" das avaliações e pelo link que o cliente compartilha.
    - Mostra nome de exibição, moldura, nível mais alto e da temporada, VIP, selos, número de avaliações e mês de entrada. Nunca mostra e-mail, CPF, endereço ou compras.
    - Fica público por padrão, com a chave "Mostrar meu perfil" em Meu perfil → Perfil de jogador. Escondido, da equipe, bloqueado ou excluído responde 404. Sem indexação.
    - **Nome de exibição** (não confundir com "nome social" legal): de 3 a 24 caracteres, filtrado em `NomeExibicao` (palavrões, disfarces como "p0rr4" e nomes da loja). Aparece no perfil e nas avaliações.
    - Se um nome impróprio passar pelo filtro, o admin o remove em "Ver como cliente". O cliente é avisado no Correio.
    - **Ranking:** continua fora do MVP (sem decisão nova). Se entrar, o perfil já está pronto para ser aberto a partir dele.
  - Regulamento do programa (etapa 8, parte 2): `/regulamento` (`legal/regulamento.html`, `LegalController`), público, no sitemap, ligado nos termos, no rodapé e nas regras do passe. Os números (níveis, XP por nível, bônus do tutorial, cupom, pontos e níveis VIP, molduras) vêm da configuração atual, não do texto; regra nova do programa entra lá também. É rascunho para revisão jurídica, com valores de demonstração e o prazo de aviso de encerramento marcado como "A DEFINIR".
  - Páginas da loja levam `<meta name="lc-sessao">` quando há sessão aberta (só isso, nada da conta), para reservar o lugar certo antes de `/api/auth/me` responder.
  - Fim da temporada: recompensas liberadas e não resgatadas vão automaticamente para o Baú do cliente.
  - Sequência de dias seguidos entra; os valores ainda serão decididos.
  - Benefícios de cada nível VIP: decididos no final. Até lá, recompensas, benefícios e valores são **exemplos de demonstração**, marcados como tal, e os oficiais são escolhidos depois.
  - Design é prioridade: chamativo, como um jogo, fácil de achar, com as melhores recompensas (físicas e digitais) em destaque. As páginas da conta ligadas à gamificação (Baú, VIP, benefícios, progresso) também são refeitas.
  - Itens visuais avançados (molduras profissionais, pets e afins) ficam para o fim da fase.
  - Efeitos de jogo sem sorte (regra 7) e dentro das regras de "Loja leve": só CSS de transform/opacity, `prefers-reduced-motion` respeitado, módulos da gamificação carregados sob demanda.
  - Motor visual (etapa 1): peças em `jogo.js` e `jogo.css` (`XpBar`, `SeloNivel`, `HudNivel`, `EtiquetaRaridade`, `LevelUp`, `voarXp`; os cartões `RewardCard` saíram com o mapa do tesouro); telas novas usam essas peças em vez de criar outras. Cores de destaque em `level-brand.css` (`--lc-tier-*`). Sem `box-shadow` com desfoque nem `:has()` nos cartões (pesaram ~0,3 s no celular simulado).
  - Destaque da recompensa (`lendario`, `epico`, `raro`, `comum`): o escolhido no admin vale; sem escolha, vem do tipo em `TrilhaPasse.destaque` (físico > cupom/digital > tema/avatar > emblema). A barra do cabeçalho lê `GET /api/pass/resumo` (`PasseResumoService`, só leitura, sem check-in).
- **Redesenho visual da gamificação (19/12/2026, 8 etapas, um PR cada):** 1) correções e base; 2) página do passe; 3) página de eventos; 4) imagens gamer de exemplo e banners de promoções, lançamentos e parcerias de exemplo (marcas inventadas); 5) conta (Progresso em 2 cards, VIP de 0 a 15 com selos e tabela de benefícios); 6) Correio; 7) tutorial guiado; 8) visualizador de prêmios e produtos com zoom e efeito 3D.
  - **Etapa 1 (base):**
    - Menu da conta, notificações, categorias, menu do celular, avisos, confirmações e "subiu de nível" usam fundo branco, texto preto e contorno cinza. Eles entram na lista de cores claras em `level-brand.css`, e os ajustes ficam no fim de `pop-ups.css`. O verde fica só no botão principal.
    - O brilho de "janela limpa" é só para lendários e atravessa o cartão a cada 5 s.
    - Cada área tem sua cor (`--lc-area` e `--lc-area-2` em `level-brand.css`): passe verde com petróleo, missões azul, Baú âmbar, VIP roxo, eventos vermelho e laranja, perfil de jogador ciano com roxo. Banners, painéis de jogo e etiquetas usam essas variáveis.
    - "Subiu de nível" estava dentro da área de avisos, que ignora cliques, e o mesmo ganho chegava duas vezes (aviso direto + notificação "XP recebido"). Agora a tela aceita cliques e um ganho já mostrado não se repete (`gainsDiretos` em `main.js`).
  - **Etapa 2 (página do passe):**
    - Banner na altura padrão das outras páginas, com uma arte SVG animada de exemplo à direita (`passe-arte.js`; some no celular). Desde 21/12/2026, sem Premium, o card de compra do Premium ocupa esse lugar.
    - Trilha ~22% mais curta (cartões, botões e nós menores). No lugar das fotos das trilhas, baús em SVG (desde 21/12/2026: madeira fechado na gratuita e dourado aberto na Premium). Cores das artes em `--lc-arte-*` (`level-brand.css`), estilos no fim de `passe.css`.
    - Ordem da página: banner → trilha → mapa do tesouro (antes "melhores recompensas") → regras e ganhos de XP de hoje (pequenos, lado a lado) → produtos.
    - Eventos saíram do passe: página própria `/eventos` (`EventsPage` em `eventos.js`; o redesenho dela é a etapa 3). No passe, o evento só aparece como aviso na faixa do topo. Links antigos para `/passe#eventos` agora vão para `/eventos`.
    - Missões e títulos dos banners de jogo ~20% menores.
  - **Etapa 3 (página de eventos):**
    - `/eventos` em `eventos-pagina.js` (sob demanda; `LojaAssets.ROTAS`), fundo escuro nas cores da área (vermelho e laranja). Estilos no fim de `eventos.css`.
    - Ordem: banner com arte SVG animada de exemplo (some no celular) → evento ao vivo em destaque (multiplicador, relógio em caixas que anda a cada segundo, regras, selo e progresso com "Resgatar selo") ou aviso "Nenhum evento ao vivo" com a contagem do próximo → também ao vivo → próximos → encerrados ainda dentro dos 7 dias de resgate → selos (a mesma grade do perfil, `GradeSelos`, sem buscar os eventos de novo) → como funciona.
    - "Eventos" entrou no menu do cabeçalho, no menu do celular e nos atalhos da página inicial. A faixa do topo não aparece na própria página de eventos.
  - **Etapa 4 (imagens de exemplo):**
    - Ilustrações gamer em SVG em `static/app/demo/` (geradas à mão, sem foto de fora): `produto-*` para os produtos de demonstração, `premio-*` para prêmios sem imagem (`ARTE` em `jogo.js`), `banner-*` para a página inicial e `fundo-*` para os banners do passe, missões e eventos.
    - `ImagensDemo` (SKU → ilustração) só roda com `DEMO_DATA_ENABLED` e troca apenas imagens de exemplo antigas (Unsplash e as artes verdes `.webp`); foto enviada pela loja nunca é substituída.
    - Página inicial: 5 banners com `tema` (setup, promoção, lançamento, parceria e eventos), cada um com suas cores (`.lc-hero-full[data-tema]` em `level-brand.css`). Promoção e lançamento são marcados "EXEMPLO"; a parceria usa a marca inventada NovaForge.
    - A campanha "Netflix" (marca real) virou a parceria fictícia "CineVerso", em rosa e roxo. Parceria só com marca inventada e marcada como fictícia.
  - **Etapa 5 (conta e VIP):**
    - VIP numerado de 0 a 15 (V49): `vip_niveis.numero` (1 a 15, único; o VIP 0 é o começo de todo cliente e não é cadastrado) e `selo` opcional (`OURO`, `DIAMANTE`, `ESMERALDA`, `RUBI`; combinado: 3, 7, 10 e 15). Os pontos sobem com o número; o admin recusa fora da ordem e o número não muda depois de criado.
    - Benefícios da tabela de 0 a 15 em `vip_beneficios` (Admin → Passe, VIP e Baú → Benefícios VIP): nome, descrição, VIP mínimo e "exemplo". A tela só **mostra** o benefício; regra nova (frete, cupom, atendimento) precisa ser implementada antes de desmarcar "exemplo". Os selos entram na tabela sozinhos.
    - Meu VIP (`vip.js`, arte em `vip-arte.js`, estilos em `vip.css`): moeda "VIP n" e selo facetado em SVG com efeito 3D (só transform), escada horizontal que abre no degrau atual, selos grandes, tabela ✓/✗ com a coluna atual marcada, ganhos e histórico. Cores das gemas em `--lc-gema-*` (`level-brand.css`).
    - O perfil de jogador mostra o selo VIP mais alto (`vipPublico`). A aba Progresso tem dois cards (progresso e últimos ganhos de XP) e, desde 22/12/2026, a coleção de selos de eventos (`ColecaoSelos`), que saiu de `/eventos`.
    - Benefícios e valores do VIP continuam exemplos de demonstração (`FidelidadeDemoService`).
  - **Etapa 6 (Correio):**
    - Pastas à esquerda (Todas, Não lidas e cada tipo, com o número de não lidas), lista com seleção múltipla e leitura ao lado; no celular, as pastas viram fichas e lista e leitura aparecem uma de cada vez (`correio.js`, `correio.css`).
    - Ações em grupo: marcar como lida, como não lida e excluir de vez (`/api/account/notifications/mark` e `/delete`, até 200 por vez, sempre presas à conta).
    - O "x" do sino só tira a mensagem do sino (`notificacoes.oculta_sino`, V50; `/hide`): ela continua no Correio, lida ou não, e sai do número do sino. Excluir de vez só pela página do Correio, depois de `confirmar.js`.
  - **Etapa 7 (tutorial guiado):**
    - O convite continua na primeira entrada no passe; "Começar tour" guarda o tour na aba (`sessionStorage`, `level-commerce-tour`) e o app monta `TourGuiado` (`tutorial.js`, sob demanda) em qualquer página, então o tour sobrevive à troca de página e ao recarregar.
    - Passa pelas páginas reais: passe → missões → barra de XP do cabeçalho → trilha → Baú → VIP (`ROTEIRO` em `tutorial.js`: página, alvo e o link que leva até ela). Balão claro com seta e contorno verde no alvo, com véu em volta (sombra sem desfoque).
    - Só o alvo e o balão aceitam clique (o resto é barrado e o balão balança). No alvo, o link para a página do passo seguinte navega e avança; botões funcionam; o resto vale como "Próximo". Passo em outra página: o balão aponta o link até ela ou oferece "Ir".
    - "Sair do tour" ou Esc encerra (mesmo bônus de quem pula) e a página volta ao normal. Textos dos passos continuam editáveis em `/admin/tutorial`; selecionar alvo novo é no `ROTEIRO`.
  - **Etapa 8 (visualizador com zoom e 3D):**
    - Fotos por ângulo no produto (V51: `foto_frente`, `foto_esquerda`, `foto_direita`, `foto_cima`, `foto_baixo`; sem traseira) e a chave `visualizavel`, que só liga com a frente. Admin → produto → Visualizador 3D (`AdminVisualizadorController`), com as instruções de como fotografar na própria tela. Sem setter público: o formulário do produto não grava esses campos.
    - A loja recebe `visualizador` no detalhe do produto (variação sem fotos usa as do principal) e `angulos` nos prêmios da trilha e do Baú (produto da opção com o visualizador ligado; a foto do cartão acompanha essa opção).
    - `visualizador.js` (sob demanda, aberto por `ver-de-perto.js`, sempre fora do cartão via portal e em fundo claro): arrastar gira entre os ângulos (para a direita mostra o lado esquerdo; para baixo, o de cima), o cursor inclina em 3D, zoom por roda, pinça, duplo clique e botões; setas e +/− no teclado. Sem ângulos, mostra a galeria ou a arte SVG do prêmio digital com inclinação e zoom. Só transform/opacity; com movimento reduzido não inclina. Estilos em `visualizador.css`.
    - Clicar na foto do produto abre o visualizador; "Ver em 3D" aparece só com ele ligado. Na trilha, um ícone no canto da arte; no Baú, o mesmo botão.
    - Demonstração: as mochilas (`COMMUTE-PACK`, `DEMO-MOCHILA`) ganham vistas SVG (`demo/produto-mochila-*.svg`) e o visualizador ligado, só se não houver foto de ângulo enviada (`ImagensDemo`).
- **Padrão Mercado Livre, parte 2 (20/12/2026, etapas A a D, um PR cada):** A) rodapé e cartões de missão brancos; degradê de 120 px (64 px no celular) na base de todos os banners, descendo até o fundo da página (`.lc-banner-degrade`, cor em `--lc-fundo-pagina`, fora da lista escura de `level-brand.css` para um banner escuro em página clara herdar o fundo claro); banners sem botões, o banner inteiro é o link (no passe, a barra de nível leva às missões); botões dos atalhos da página inicial 30% menores. B) passe compacto na página inicial, logo abaixo dos atalhos (`PasseInicio` em `passe-inicio.js`, sem a trilha): nível, barra de XP e fim da temporada; prêmios prontos com "Receber" (ou "Escolher", quando há várias opções); próximo prêmio; sem conta, convite com os três melhores prêmios. C) cabeçalho copiado do Mercado Livre (`cabecalho.css`, carregado por último; cores `--lc-cabecalho-*` em `level-brand.css`): verde da marca no lugar do amarelo deles, 100 px, conteúdo de 1200 px, busca 588×40, links de 14 px. Linha 1: marca, busca e o selo "PassLevel" (325×39, no lugar do meli+; `HudNivel` em `jogo.js`, mantém a classe `lc-hud` usada pelo tour e pelo voo do XP; brilho só com transform). Linha 2: "Enviar para", links e, à direita, avatar e nome, Compras, Favoritos, sino e carrinho (sem conta: "Crie a sua conta", "Entre", "Compras"). Menu do perfil de 304 px com a faixa PassLevel (`MenuPerfil` e `FaixaPassLevel` em `cabecalho.js`; a faixa também no menu do celular); "Administração" saiu da barra e foi para esse menu. Menu "Favoritos" com foto, preço e "Excluir", buscado só ao abrir (`FavoritesMenu` em `favoritos.js`). O resumo do passe (`useResumoPasse`) é um só por página, para o selo e a faixa não pedirem duas vezes. No celular, o layout de `visual.css` segue igual, só que claro. D) funções da conta que faltam, só o que roda localmente, em partes: D1 segurança; D2 duas etapas do cliente e troca de e-mail; D3 opiniões, perguntas e comunicações; D4 cupons, histórico de navegação e foto de perfil; D5 reclamações.
  - **D1 (segurança da conta):** `conta_eventos` (V52) guarda logins, login por aparelho novo, senha alterada e sessões encerradas, por 12 meses (`AcessoContaService`, chamado pelo login em `SecurityConfig` sem nunca impedir o login). Só o rótulo do aparelho (`Dispositivo`: "Chrome no Linux"), o IP cortado ("189.12.*.*") e o SHA-256 da sessão; nunca o identificador da sessão. Meu perfil → Segurança (`seguranca-conta.js`, `/api/account/security`) lista os aparelhos conectados (as sessões do `SessionRegistry`, no máximo 2 por conta como antes) com "Encerrar" e "Sair de todos os outros", e a atividade recente. Aparelho novo (rótulo nunca visto em login da conta; o primeiro login não conta) manda o e-mail "Novo acesso à sua conta" (`EmailTipo.NOVO_ACESSO`); trocar a senha pelo perfil agora também manda "Sua senha foi alterada". A sessão em memória vale para um servidor só, como no plano da seção 10. Uma conta não alcança a sessão de outra (`SegurancaContaIntegrationTest`).
  - **D2 (duas etapas do cliente e troca de e-mail; decidido em 21/12/2026: código sempre ligado):** o aparelho confirmado guarda o cookie `lc_aparelho` (aleatório, HttpOnly, 1 ano); o banco guarda só o SHA-256 em `conta_eventos.aparelho_hash` (V53). Cliente que entra por aparelho sem esse cookie conhecido (menos no primeiro login da conta) fica com a sessão pendente até digitar o código de 6 dígitos enviado ao e-mail, em `/verificar-acesso` (`VerificacaoAparelhoService`, página Thymeleaf `auth/verificar-acesso.html`). Pendente, `VerificacaoAparelhoFilter` fecha tudo por padrão (páginas vão para o código, API recebe 401). O código usa `CodigoSessao`, a mesma peça do código do admin (hash com sal na sessão, 10 min, 5 tentativas, reenvio após 1 min). Código certo troca o identificador da sessão e registra a entrada; errado fica na atividade. Equipe não pede o código na loja (o painel tem o próprio) e recebe o aviso "Novo acesso". Liga e desliga em `app.conta.verificacao-aparelho` (padrão ligado). Nos testes de tela, `confirmarAparelho` (`e2e/admin.js`) lê o código. Troca de e-mail (só cliente; equipe troca em Equipe): pede a senha; o link vai para o endereço novo (`email_trocas`, V53, 30 min, uso único, 3 pedidos por dia) e o antigo é avisado no pedido e na troca (`EmailTrocaService`, `/confirmar-troca-email`). Trocado: e-mail novo já confirmado, sessões encerradas e autoria dos registros passada para o e-mail novo (`PrivacidadeService.autoriaParaNovoEmail`).
  - **D3 (opiniões, perguntas e comunicações):** três páginas da conta em `conta-opinioes.js` (sob demanda; `opinioes.js` é outro arquivo, as opiniões da página do produto), API em `ContaOpinioesApiController` e `MinhasOpinioesService`. `/conta/opinioes`: pendentes (produtos de pedidos que já podem ser avaliados, `AvaliacaoService.podePedirAvaliacao`) e feitas; editar usa o formulário do produto (`?avaliar=1`); excluir apaga fotos e votos. O XP de avaliação só conta uma vez por produto, mesmo depois de excluir e avaliar de novo (recibo `review-<produto>`). `/conta/perguntas`: perguntas do cliente com a resposta; só a pendente pode ser excluída; a oculta aparece como "Não publicada", sem resposta. `/conta/comunicacoes`: o cliente desliga só e-mails não essenciais (pedidos de avaliação, respostas às perguntas e favoritos com desconto, este usando `usuarios.aviso_desconto_em`); a escolha fica em `email_preferencias` (V54) e `EmailService.render` não envia o que foi desligado (`ComunicacoesService.GRUPOS`). Segurança, pedidos, pagamento, trocas, reembolsos e atendimento ficam sempre ligados; o Correio recebe tudo.
  - **D4 (cupons, histórico e foto de perfil):** páginas em `conta-cupons.js` (sob demanda). `/conta/cupons` junta os cupons pessoais do Baú (`/api/pass/rewards`) e os de campanha mostrados na loja (`/api/store/coupons`), em "Ativos" e "Usados e vencidos", com copiar e "Usar" (leva o código ao carrinho). `/conta/historico`: o histórico fica só no navegador (`vistos.js`, até 60 itens com a data, formato antigo aceito), agrupado por dia, com excluir, apagar tudo e pausar; nada vai para o servidor. Foto de perfil em Meu perfil (`FotoPerfilService`, `/api/account/avatar`, `usuarios.foto_perfil`, V55): recortada no centro em quadrado de até 256 px e regravada em JPG (sem metadados), em `storage/perfis`; só o dono vê (cabeçalho, menu e conta, componente `Avatar` em `cabecalho.js`); nunca entra no perfil público nem nas avaliações (isso pediria moderação). Trocar ou remover apaga o arquivo depois do commit; excluir a conta também. Imagem corrompida é recusada com mensagem (antes dava erro 500).
  - **D5 (reclamações):** `/conta/reclamacoes` (`ReclamacoesPage` em `conta-opinioes.js`; `GET /api/account/claims`, `MinhasReclamacoesService`, só leitura, sem tabela nova) junta, de todos os pedidos da conta, as reclamações de pedido não recebido e as trocas e devoluções, em "Em andamento" e "Encerradas", com a situação, o prazo da loja e a resposta. "Tive um problema com uma compra" lista os pedidos pagos e leva à página do pedido, onde ficam abrir a reclamação, a troca ou devolução e o atendimento (os fluxos de antes, sem mudança).
- **Cabeçalho e celular (16/12/2026):** cabeçalho escuro com linha em degradê da marca. No celular: cabeçalho de uma linha, menu em tela cheia e produtos em linha (`visual.css`).
- **Página de produto (16/12/2026):** cópia da estrutura e dos espaçamentos do Mercado Livre, medidos no site (`produto.css`, `produto-blocos.js`). Com desconto no Pix, o preço do Pix é o destaque e o do cartão vem logo abaixo.
- **Área da conta (16/12/2026):** menu lateral fixo em `/conta`, `/perfil` e `/pedidos`, cartões e lista de compras medidos no Mercado Livre (`conta.css`, `AccountLayout` em `conta.js`). Dados e senha ficam em telas separadas (`/perfil` e `/perfil?aba=seguranca`).
- **Compra sem atrito (16/12/2026):** o CEP preenche o endereço, que fica salvo na conta (o cliente pode desmarcar); pedido só digital não pede endereço; a conta nova já entra; a sacola se ajusta ao estoque. Sinônimos da busca ficam em `SinonimosBusca.java`.
- **Depois da compra (16/12/2026):** checkout em etapas (`checkout.js`); a chegada aparece em datas (`EstimativaEntrega`) e a frase principal do pedido vem de `SituacaoPedido`; o número é curto (`LC-` + 8). Pix e cartão podem ser trocados até o pagamento, com os preços guardados na compra (`FormaPagamentoService`). Devolução guiada em `devolucao.js`: arrependimento e "não serviu" até 7 dias; os outros motivos aceitam troca até 90.
- **Vitrine e sacola (16/12/2026):** filtros de um toque com contagem (`FacetasService`, mesmas condições de `ProdutoRepository.FILTRO`: mudou um, mude o outro); página `/ofertas`; cupom de campanha só aparece na loja com "Mostrar na loja" marcado no admin; "Salvar para depois" fica em `sacola_itens.salvo`; frete por CEP na sacola sem login; "Foi útil" com um voto por cliente (`OpiniaoService`). Estilos em `vitrine.css`.
- **Pontuação ×100 (21/12/2026):** XP e pontos VIP na casa das dezenas de milhares; o menor ganho é 1.500 XP (favoritar). Desde a V58 o XP de cada nível cresce (curva abaixo) e a compra rende 5.000 XP por real. A V56 multiplicou por 100 tudo o que estava gravado (saldos, histórico, temporadas, missões, eventos, níveis VIP, ajustes e configuração); o equilíbrio não mudou. Evento: 10 XP por real × multiplicador (medidor próprio do evento, separado do passe). Na tela, XP e pontos sempre com `pontos()` de `common.js` ("15.000"); no servidor, `Pontos.formatar`. Quem lê o número de uma mensagem ("+1.500 XP") tira os pontos antes.
- **Logo (22/12/2026, substitui o "LVL" de 21/12):** L grosso em degradê verde cujo traço vertical termina numa seta para cima (a perna do L normal), com uma sombra sólida atrás que dá volume, sobre hexágono preto em degradê. Na loja balança devagar em perspectiva (efeito 3D, só transform, parado com movimento reduzido; `cabecalho.css`). Desenho único em `static/app/marca.svg` (também `favicon.svg`, ícone de todas as páginas); na loja vai embutido (`MARCA` em `experience.js`, cores `--lc-marca-*` em `level-brand.css`); admin, verificação, páginas legais e navbar usam o arquivo; e-mails usam `marca-email.png` (programas de e-mail não mostram SVG). Mudou o desenho: atualize os três.
- **Raridade (21/12/2026):** só o lendário tem borda colorida e brilho no card; épico, raro e comum ficam neutros. A raridade aparece numa etiqueta brilhante em cima da arte (`EtiquetaRaridade` em `jogo.js`, estilos no fim de `jogo.css`): sempre nos prêmios físicos; nos digitais, só se o produto digital da opção tem raridade e "mostrar etiqueta" marcados no admin (`produtos.raridade` e `raridade_etiqueta`, V57). A raridade do produto digital vale no lugar da do prêmio (`TrilhaPasse.destaque(recompensa, escolhas)` e `etiqueta`).
- **PassLevel na página inicial (21/12/2026):** (desde 22/12/2026 o card do lendário e a moeda "R$ 1" saíram; ver "Comparação do passe e PassLevel do início") `passe-inicio.js` e `passe-inicio.css` (no `index.html`). Painel preto (`.lc-jogo-painel`) com hexágonos verdes à direita; foto do jogador num anel hexagonal que gira e o VIP atual (`GET /api/account/vip/resumo`); nível e XP; prontos para receber ou próximo prêmio; card do lendário do Premium com brilho (`lendarioPremium` em `passe-dados.js`): sem Premium, o primeiro físico da trilha Premium ("Recompensa ao adquirir o passe", "Já é seu ao comprar" se o nível dele já foi alcançado) com o botão de compra; com Premium, "Chegue ao nível 30 e escolha entre A e B". A venda abre com pagamento real ou simulação local (`VendaPremium`, `compraPremium` em `/api/auth/me`). Demonstração: físicos lendários nos níveis 1 (garrafa) e 15 (headset) do Premium, além do 30.
- **Página do passe (21/12/2026):** título "PassLevel" (o nome aparece assim na loja inteira). Desde 21/12/2026 o banner volta a ter só a arte animada; a compra fica nos cards do começo da trilha e em `/passe/premium`. Enquanto a trilha carrega, ela guarda o lugar (`.lc-rail-carregando`). Baús das trilhas em `passe-arte.js` (desde 21/12/2026, no último nível): gratuita de madeira, aberta (`BauMadeiraAberta`); Premium dourado, aberto, com luz e até 3 miniaturas dos lendários da trilha (`BauDourado`), sempre colorido mesmo bloqueado. "Requer X XP" só no próximo nível a liberar. Últimos ganhos: só os de hoje (até 5), com link para `/passe/historico` (`passe-historico.js`, `GET /api/pass/history?dias=` ou `?de=&ate=`, de todas as temporadas, até 90 dias e 300 registros, agrupado por dia). "Hoje" é sempre o dia da loja (fuso do servidor, `APP_TIMEZONE`): cada ganho vem com `hoje` e os atalhos pedem `dias`; nunca comparar com o relógio do navegador.
- **Mapa do tesouro (21/12/2026):** no lugar de "Melhores recompensas da temporada", na página do passe (`MapaTesouro` em `passe-mapa.js`, estilos em `passe-mapa.css`, no `index.html`). Caminho sinuoso em SVG com os níveis da temporada, a parte já percorrida em verde, a foto do jogador num pino hexagonal no nível atual e os prêmios lendários (um por nível, Premium antes do gratuito; na demonstração, 1, 15 e 30) flutuando com brilho e faíscas; um X marca o último. Rola para os lados e abre no nível atual. Sem conta: o mapa sem o pino e o convite para entrar.
- **Banner de Missões (21/12/2026):** arte SVG animada como a do passe e a dos eventos (`BannerMissoesArte` em `passe-arte.js`, estilos no fim de `passe.css`): alvo azul com anéis girando, o check que aparece e faíscas subindo; some no celular. O alvo parado saiu de `demo/fundo-missoes.svg`.
- **E-mail com os ganhos (21/12/2026):** o e-mail "Pagamento aprovado" traz o bloco PassLevel (fragmento `ganhos` em `email/partes.html`, dados em `service/email/GanhosEmail.java`): XP e pontos VIP que o pedido rendeu (os gravados, não uma estimativa), nível com barra, VIP atual e links para o passe e o VIP. Por isso esse e-mail é montado depois do commit, numa transação só de leitura separada, relendo o pedido (`EmailService.enviarAtualizacaoStatus`): uma falha no bloco nunca desfaz o pagamento, e sem ganhos o bloco some.
- **Revisão geral do plano "passe e marca" (21/12/2026):** espaço guardado medido no celular (390 px) e no computador para a página não pular: PassLevel do início (`.lc-pl-reserva`, também no `fallback` do `Suspense` em `main.js`; no celular os prêmios prontos ficam numa fila lateral de altura fixa), banner e trilha do passe, e `/eventos` (aviso e selos, com e sem conta). CLS medido depois: 0,003 no início e no passe, 0,005 a 0,009 em missões e histórico, 0 em eventos. Mudou um bloco que carrega depois? Meça de novo (`PerformanceObserver` de `layout-shift`, CPU 6x mais lenta). Saíram `RewardCard`, `RewardCardVazio`, os estilos de "melhores recompensas" e o baú prata.
- **Curva de XP, missões e compra (21/12/2026, V58):** decidido com o cliente: o passe pede 600.000 XP para os 30 níveis, crescendo a cada nível (nível 1 = 5.000, 15 = 18.700, 30 = 37.700). Tudo passa por `CurvaXp` (`model/CurvaXp.java`, `temporada.curva()`): nunca multiplique nível × `xpPorNivel`. A temporada guarda o XP de cada nível em `passe_temporadas.xp_niveis`; vazio = todo nível igual a `xp_por_nivel` (temporadas antigas). Na resposta do passe, `xpPorNivel` é o XP do nível em andamento. Temporada nova e rascunho do editor geram a curva com total = níveis × média (`app.pass.xp-per-level`, padrão 20.000). Missões grátis: ~10 mil por dia, 40 mil por semana e 150 mil no mês; Premium: cinco do mês, duas lendárias de 200 mil (`passe_missoes_template.lendaria`, só visual) e três de 100 mil, só de check-in, ver produto e carrinho. Compra: 5.000 XP por real, sem teto por pedido (decidido; `PasseService.xpDaCompra`), o passe não passa do total. A barra de nível do início e do passe é `ProgressoNivel` (`jogo.js`): "XP atual / XP do próximo nível", a porcentagem e quanto falta.
- **Banners, trilha e Premium (21/12/2026):** as artes do passe, das missões e dos eventos têm o mesmo tamanho (300 × 225) e o mesmo lugar (`com-arte` e `lc-banner-arte`, fim de `passe.css`); só a de eventos diz "+XP" (passe: "LVL UP!", missões: "FEITO!"). O card de compra saiu do banner do passe. A trilha (`passe-trilha.js`, `passe-trilha.css`) tem o título num cartaz pendurado no banner, cards do Premium e do gratuito no começo, e o último nível fixo à direita com os baús abertos (dourado e madeira, `BauMadeiraAberta`) e as opções. Prêmio com várias opções abre `EscolhaPremio` (`passe-escolha.js`): fotos, 3D/zoom por opção (`opcoes[].imagemUrl` e `angulos`) e confirmação de que não dá para trocar. A janela de comparação (`passe-premium.js`, `passe-premium.css`; antes a página `/passe/premium`) compara as trilhas com os números da temporada. Demonstração: lendário grátis no nível 30 (caixa de som ou relógio). PassLevel do início: card de compra com moldura dourada girando, fita e vantagens, e a moeda "R$ 1 = 5.000 XP" (`XP_POR_REAL` em `passe-inicio.js`, igual ao do servidor).
- **Cabeçalho preto (teste de 21/12/2026):** fundo preto com hexágonos verdes caindo, como o PassLevel do início (`.lc-nav-hex` em `layout.js`, fim de `cabecalho.css`; cores em `--lc-cabecalho-*`, com as antigas anotadas no comentário de `level-brand.css` para voltar).
- **Eventos (22/12/2026, etapas 1 a 3, um PR cada):**
  - **Tipos** (`TipoEvento`, `eventos_semanais.tipo`, V59): Corrida XP, Missão da Comunidade, Semana de Ofertas e Combo Level (antes "Combo da Sorte": o nome mudou para não sugerir sorteio, regra 7) formam o fluxo fixo do mês, um por semana; além deles, especiais e sazonais. Os eventos antigos viraram especiais. O admin escolhe o tipo ao criar.
  - **Regras de cada tipo:** só a Missão da Comunidade tem regra própria. Corrida XP, Semana de Ofertas e Combo Level ainda usam a regra comum (XP multiplicado nas compras do período); a mecânica de cada um será decidida depois com o cliente. Não inventar.
  - **Ranking semanal/mensal:** citado pelo cliente para decidir depois. Continua fora do MVP e, se entrar, só reconhecimento, sem prêmio por posição (seção 8, "Ranking").
  - **Demonstração** (`EventosDemoService`, só com `DEMO_DATA_ENABLED`): os 4 fixos nos dias 1, 8, 15 e 22 do mês atual e do seguinte, 7 dias cada, e um sazonal de fim de ano em dezembro. Valores e textos marcados "Exemplo:".
  - **Sem limite por cliente (22/12/2026):** nenhum evento limita o XP por cliente (`EventoSemanalService.SEM_LIMITE`).
  - **Página `/eventos`** (`eventos-pagina.js`, `eventos-tipos.js`, `eventos-pagina.css`): banner em carrossel igual ao da página inicial (`BannerCarousel`, agora em `carrossel.js`; abertura fixa e depois os eventos ao vivo e os próximos, com arte por tipo em `demo/banner-evento-*.svg`), calendário do mês com hoje marcado (`FluxoDoMes`), cartões por tipo em "Acontecendo agora", "Em breve" e "Encerrados recentemente", os tipos e o "Como funciona". Os cards de selos e do evento ao vivo saíram; a coleção de selos foi para a aba Progresso do perfil. Cores por tipo em `level-brand.css` (`data-tema="ev-<tipo>"`). No menu, "Eventos" fica em destaque, com chama e um ponto quando há evento ao vivo (`LinkEventos` em `layout.js`). Desde 22/12/2026 (etapa 2): cartões largos, um por linha no computador; faixa branca com os produtos escolhidos pelo admin e a etiqueta "Nx XP" (`evento_produtos`, V62, até 12 SKUs, variação vira o principal; Admin → Eventos → Produtos; `GET /api/events/products`). É só vitrine: o XP do evento continua valendo na compra inteira. "Como funciona" com passos e perguntas frequentes.
  - **Curtidas e avaliações** (`evento_opinioes`, V60, `EventoOpiniaoService`, `eventos-opiniao.js`): uma curtida e uma nota de 1 a 5 com comentário opcional (até 500 caracteres) por cliente e evento; a nova troca a anterior. Nota só depois do início; curtir vale antes. Equipe não opina. Na loja aparecem curtidas e média; Serve para entender o público, sem XP. **Comentários públicos (V63, etapa 3):** todos leem, ordenados por "Mais relevantes" (curtidas, depois os mais novos) ou "Mais recentes" (`GET /api/events/{id}/comments`, até 100). Publicam na hora, com o filtro de palavrões (`NomeExibicao.comentarioImproprio`); quem tem conta curte o comentário dos outros (`evento_opiniao_curtidas`), não responde, só escreve o próprio. O admin oculta (`evento_opinioes.oculta`) e o autor é avisado no Correio.
  - **Missão da Comunidade** (V61 e V64, `ComunidadeService`, `ComunidadeApiController`, `eventos-comunidade.js`, admin em `AdminComunidadeController`):
    - Meta de compras aprovadas da loja inteira no período (todas as contas; não contam canceladas, recompensas, trocas nem a compra do Premium). Marcos em 25%, 50%, 75% e 100%, cada um com o mesmo XP para todos que participam.
    - **Participa quem compra (22/12/2026):** basta 1 compra aprovada no período, sem botão. Quem só entrou num grupo e não comprou não recebe prêmio.
    - **Linhas de chegada com prêmios (V64, `ComunidadeLinhasService`):** cada linha (25/50/75/100% e a meta do grupo, marco 0) dá XP e, se o admin quiser, um cupom pessoal **ou** um produto físico/digital (Admin → Missão e grupos → Prêmios das linhas, só antes da largada). Cupom pessoal = cupom de campanha com `dono_id` (`CupomCampanhaService.criarPessoal`, uso único, 30 dias, só a dona usa, fora da lista do admin). Produto vai para o Baú como "Receber" (`BauService.receberComunidade`): o físico separa o estoque nesse clique e segue para a entrega; o digital vira um pedido de recompensa de valor zero liberado na hora (`DigitalService.entregarPremio`).
    - **Pódio do grupo (`ComunidadePodioService`, `eventos-podio.js`):** grupos de até 6 (`GRUPO_MAXIMO`). Card pequeno com criar / tenho um código / entrar num aberto; o clique abre a janela com o pódio (por XP do evento, depois compras e entrada; só reconhecimento, sem prêmio por posição), vagas livres, mensagens e as recompensas. A foto de perfil só aparece para quem está no mesmo grupo (`/api/account/events/{id}/group-photo/{codigo}`); o admin remove foto imprópria em Ver como cliente e o cliente é avisado.
    - Grupos até a largada: criar (nome filtrado por `NomeExibicao`), entrar por código ou, sem código, no grupo aberto mais antigo com vaga. É um preenchimento em ordem, não sorteio (regra 7). Meta de compras do grupo com XP igual para cada membro. Depois da largada só dá para participar sozinho; o último que sai do grupo o apaga.
    - Prêmios entregues de hora em hora, até 7 dias depois do fim, e pelo botão do admin: um recibo por cliente e marco (`evento_comunidade_premios`, marco 0 = meta do grupo), conta travada, XP pelo `creditarBonus` (referência `COMUNIDADE-<evento>-<marco>`) e aviso no Correio.
    - Regras editáveis só antes da largada; sem regras gravadas valem as de exemplo (`ComunidadeService.padrao`: 20 compras, grupos de 6, meta de 3 por grupo, 10.000 XP por marco, 20.000 pela meta do grupo).
    - Reembolso depois do prêmio **não** retira o XP da missão (o prêmio é coletivo); a compra com reembolso total deixa de contar na meta. Pendente de confirmação com o cliente.
- **Comparação do passe e PassLevel do início (22/12/2026, etapas 5 e 6):**
  - A página `/passe/premium` saiu: "Comparar trilhas" e "Ver diferenças" abrem a janela `ComparacaoPasse` (`passe-premium.js`), carregada sob demanda pela trilha. `/passe/premium` redireciona para `/passe?comparar=1`, que abre a janela e tira o parâmetro da URL. Topo escuro com as duas trilhas (`.lc-jogo-painel` dentro do `.lc-dialog`, que é claro), "O que muda" em cartões brancos, lendários físicos com foto.
  - **Moedas D, P e S** (`Moeda` em `passe-premium.js`, cores `--lc-moeda-*`): moedas próprias da loja, só ilustração marcada "Exemplo"; nomes e valores reais ainda não definidos pelo cliente.
  - Trilha com fundo meio escuro animado (`--lc-trilha-*`, fim de `passe-trilha.css`); o botão do visualizador na trilha é um olho pequeno e só aparece nos lendários.
  - PassLevel do início: o card do lendário deu lugar ao mini mapa do progresso (`passe-minimapa.js`, com a compra do Premium embaixo para quem não tem); a moeda "R$ 1" virou a frase "Compras também sobem o passe" com um exemplo (`XP_POR_REAL` em `passe-inicio.js`, igual ao do servidor).
- **Marketplace com vendedores terceiros (decidido em 22/12/2026; antecipa o que o Notion, página 21, deixava para V2/V3):**
  - Só empresa (CNPJ, MEI incluso), aprovada pelo dono antes do primeiro anúncio. A conta do vendedor continua sendo conta de cliente.
  - Comissão por categoria (`categorias.comissao_percentual`, Admin → Categorias; 12% de exemplo até os valores oficiais).
  - Envio escolhido por anúncio: o vendedor envia (rastreio no painel dele) ou o estoque fica na LEVEL (tipo Full). Pedido com vendedores diferentes = um pacote por vendedor.
  - XP, missões, eventos e VIP valem igual em produto de terceiro; o custo fica com a LEVEL.
  - Repasse manual (o admin marca pago, com comprovante) X dias depois da entrega confirmada (exemplo: 7, editável). Split automático do Mercado Pago é `⏳ SERVIDOR`.
  - Pós-venda: o vendedor responde no painel dele, com os prazos atuais; a LEVEL media e pode reembolsar, descontando do repasse.
  - Produtos de modelo vindos do ML: produtos reais com ficha e preço parecidos, descrição própria e ilustração "EXEMPLO" (nada de foto ou texto copiado).
  - **Etapa 1 (base):** `vendedores` (V65; `Vendedor`, `VendedorService`). CNPJ validado pelos dígitos (`Cnpj`), cifrado, com índice HMAC único; dados de recebimento cifrados, mostrados só com os 4 últimos caracteres. "Vender na LEVEL" em `/conta/vender` (`conta-vender.js`, `/api/account/seller`): pedir, acompanhar, corrigir e reenviar depois de recusado. Equipe não vende. Admin → Vendedores do marketplace (`/admin/vendedores`, só o dono): aprovar, recusar ou suspender com motivo (o vendedor é avisado no Correio) e selo de loja oficial.
  - **Etapa 2 (anúncios, V66):** `produtos.vendedor_id` e `envio_por` (`LEVEL` = Full, `VENDEDOR`). Painel do vendedor em Thymeleaf (`/vendedor/**`, `VendedorPainelController`, `templates/vendedor/`, só com loja aprovada; senão volta a `/conta/vender`). Anúncio só físico e sem variações (`VendedorAnuncioService`); SKU `V{id}-…`; XP extra, destaque e custo não são do vendedor. Estoque só por ajuste com motivo, autor = e-mail do vendedor. Suspender esconde os anúncios; reaprovar devolve os que estavam publicados.
  - **Etapa 3 (pacotes, V67):** o item guarda vendedor, envio e comissão (snapshot). Um `pedido_pacotes` por vendedor que envia; Full entra na expedição da LEVEL (`PedidoRepository.filaExpedicao` e `ExpedicaoService` só olham `envioPor = LEVEL`). Frete somado por pacote (`FreteService.cotar`, grupo 0 = LEVEL/Full); com um grupo só, igual a antes. O pedido vira Enviado quando todos os pacotes saíram (`VendedorVendasService.enviar`); o cliente vê os pacotes no acompanhamento.
  - **Etapa 4 (financeiro, V68):** na entrega, um lançamento por item (`vendedor_lancamentos`: preço normal × quantidade − comissão gravada, mais o frete do pacote quando o vendedor envia), liberado `loja_config.marketplace_dias_liberacao` dias depois (padrão 7, Admin → Repasses do marketplace). O dono registra o repasse com comprovante (`vendedor_repasses`, `VendedorFinanceiroService.repassar`); o vendedor vê o extrato em `/vendedor/financeiro`.
  - **Etapa 5 (pós-venda):** `/vendedor/reclamacoes` lista as reclamações e as devoluções dos itens dele e responde no atendimento do pedido (autor `loja:<nome>`, o cliente vê o nome da loja). Reembolso confirmado, manual ou pelo provedor, estorna do vendedor na mesma proporção (`ImpactoReembolsoService.aplicar` → `estornarReembolso`).
  - **Etapa 6 (loja):** reputação em `ReputacaoVendedorService` (termômetro de 5 faixas pela taxa de reclamações, devoluções e cancelamentos pagos sobre pedidos concluídos; menos de 5 = "Sem reputação ainda"; "LEVEL Líder" = faixa 5 e 50 unidades entregues, só reconhecimento). O detalhe do produto traz `vendedor` (nunca CNPJ, e-mail ou recebimento) e `envioPor`; a página do produto mostra "Vendido por", Full e o cartão do vendedor (`StoreCard` em `produto-blocos.js`, `vendedor-selo.js`). Loja pública em `/loja/{slug}` (`loja-vendedor.js`, `GET /api/store/sellers/{slug}`; suspensa = 404).
  - **Etapa 7 (exemplo):** `MarketplaceDemoService` (só com `DEMO_DATA_ENABLED`) cria a loja "Arena Parceira (exemplo)", sem login utilizável, e 6 produtos reais vendidos no ML (mouse, teclado, headset, controle, monitor e mousepad) com ficha e preço de referência parecidos, descrição própria começando por "Exemplo" e ilustrações `demo/mkt-*.svg` marcadas "EXEMPLO".
  - **Limites conhecidos:** reembolso antes da entrega não gera lançamento (ainda não havia); cupom da LEVEL não reduz o valor do vendedor; o frete do pacote não é estornado no reembolso; anúncio de vendedor sem variações e sem produto digital.
- **Dados falsos** (CNPJ e contatos do rodapé, banners, textos de exemplo): corrigidos só na etapa final, junto do deploy.

---

## 9. Regras de domínio que não podem quebrar

- XP de compra só é creditado após confirmação financeira **no servidor**. Nunca pelo retorno do navegador.
- Reembolso ou contestação recalcula XP, missões, VIP e eventos proporcionalmente.
- Cupom é pessoal, de uso único, e guarda as condições do momento do resgate.
- Temporada publicada não tem regras alteradas. Mudanças valem só para rascunhos e temporadas futuras.
- Ação de missão conta uma vez por recibo (usuário + missão + período + referência).
- Pedido guarda nome, SKU, imagem, preço e XP da compra (snapshot). Mudanças no catálogo não reescrevem pedidos antigos.
- Código digital já liberado nunca volta à venda.
- Nenhuma recompensa aleatória (regra 7).

---

## 10. Plano de migração para servidor (depois do MVP local completo)

**Escolha: um servidor virtual único na AWS Lightsail rodando o mesmo Docker Compose.**

Motivos: é o caminho mais barato e simples para este projeto. Preço mensal fixo, disco persistente para as imagens dos produtos e para o banco, e o mesmo `compose.yaml` que já funciona localmente. Serviços gerenciados separados (RDS, ECS, App Runner) custam mais e exigem mais configuração; só valem a pena com mais tráfego.

Plano mínimo:
1. Instância Lightsail com pelo menos **2 GB de RAM** (Java + PostgreSQL). Conferir o preço atual no site da AWS.
2. IP estático, domínio próprio e HTTPS automático com um proxy reverso (ex.: Caddy) na frente do app.
3. Firewall liberando só as portas 80 e 443 (e SSH restrito).
4. Perfil `prod`, `COOKIE_SECURE=true`, sem `APP_LOCAL_DEMO_ENABLED`, sem `DEMO_DATA_ENABLED`, sem Mailpit.
5. Backup diário do PostgreSQL (`pg_dump`) e do volume de imagens para um bucket S3, com teste de restauração.
6. Snapshots automáticos da instância.
7. Webhook do Mercado Pago apontando para o domínio HTTPS.

Antes de migrar, todos os itens P0 e P1 da seção 6 precisam estar resolvidos, e a lista da seção 13 precisa estar fechada.

---

## 11. Ordem de trabalho sugerida

### Fase A — e-commerce completo (local)
1. ✅ P0 da seção 6 (senha, webhook, perfil padrão).
2. ✅ Cadastro com CPF e confirmação de maioridade.
3. ✅ Termos de uso, política de privacidade e consentimento no cadastro.
4. ✅ Gestão de clientes no admin.
5. ✅ Cupons/promoções de campanha e relatórios/exportação (seção 5, Administração).
6. ✅ Indicadores da seção 7 (/admin/relatorios/indicadores, PR #17).
7. ✅ P1 da seção 6 (PRs #18–#21). Senha com letras, números e especial + indicador de força (PR #16).
8. ✅ Aplicar as decisões da seção 8: esconder a compra do Premium no primeiro teste (flag), e-mail de atendimento no rodapé.

### Fase B — gamificação
Etapas combinadas em 17/12/2026 (decisões na seção 8, "Gamificação"):
0. Base segura: riscos 17 e 18, limite contra acúmulo abusivo de XP e separar passe/missões/VIP/Baú do `main.js` em módulos sob demanda.
1. ✅ Motor visual: barra de XP animada, ganho de XP animado, tela de subida de nível, cartões de recompensa com destaque e barra de progresso no cabeçalho.
2. ✅ Passe redesenhado (trilha como mapa, destaques, contagem regressiva da temporada). Estilos em `passe.css`; a trilha usa `content-visibility` (30 níveis, só os visíveis são desenhados). Recompensas não resgatadas vão para o Baú no fim da temporada (feito na etapa 4).
3. ✅ Missões redesenhadas e novas (favoritar, completar perfil, confirmar e-mail, sequência de dias; avaliar já existia). Página em `missoes.js` (sob demanda), estilos em `passe.css`.
4. ✅ Baú como inventário e VIP como escada de níveis; páginas da conta ligadas à gamificação refeitas (início da conta, Baú, VIP, aba de progresso). Compra sempre destacada como a forma que mais rende XP e pontos VIP. Fim da temporada leva ao Baú o que não foi pego.
5. ✅ Eventos: faixa com contagem regressiva no topo da loja e coleção de selos no perfil.
6. ✅ Tutorial guiado (passe → missão fácil → XP → recompensa → Baú → VIP), com bônus fixo para quem conclui ou pula.
7. ✅ Admin: calendário, ver como cliente, ajuste manual de XP/VIP com motivo, textos e painel do tutorial e destaque das recompensas escolhido pelo admin.
8. ✅ Molduras, perfil de jogador e nome de exibição (parte 1), regulamento do programa (parte 2, rascunho) e teste final em celular fraco (parte 3, 19/12/2026). Pets e itens de avatar ficam num sprint separado.
   Teste final (CPU 6x mais lenta, 4G ruim, primeira visita, conta no nível 30 com a Coroa): CLS até 0,011 em todas as páginas da gamificação; molduras animadas a 56–60 quadros/s; tempo bloqueado de 0,5 a 0,9 s na conta, missões, Baú, VIP e perfil, e 1,2 s no passe (antes 0,6 a 1,7 s). Corrigidos: formatador de moeda caro (acima) e o passe pulando quando a trilha está completa (agora mostra "Todos os prêmios liberados" no lugar do próximo prêmio). Pets e itens de avatar ficam num sprint separado.

### Fase C — servidor (por último)
11. Resolver a lista `⏳ SERVIDOR` da seção 13 (inclui validar o pagamento real do Mercado Pago).
12. Migração para o servidor (seção 10).

---

## 12. Onde está o resto da documentação

- `README.md` — instalação, testes e operação da beta.
- `docs/PAGAMENTOS_E_PASSE.md` — regras do passe, variáveis e operação de pagamentos.
- Notion, página **"LEVEL — Fase 0 (Documentação Mestra)"** — visão, orçamento, nicho, riscos e decisões de negócio. Se o Notion estiver conectado, consulte antes de decidir algo da seção 8. **Em caso de conflito, o código atual descreve o que existe; o Notion descreve o que foi decidido. Aponte o conflito em vez de escolher sozinho.**

---

## 13. Pendências que dependem de servidor real (`⏳ SERVIDOR`)

Não bloqueiam o trabalho local. Ao criar uma pendência nova deste tipo, acrescente-a aqui e avise no resumo da tarefa.

| Pendência | Origem | O que falta |
|---|---|---|
| Pagamento real Mercado Pago (PIX/cartão) | Seção 5, P0.2 | Credenciais de teste + webhook em URL HTTPS pública |
| Proxy confiável para IP do cliente | P1.5 | Configurar o proxy da hospedagem e restringir `X-Forwarded-For` a ele |
| Cookie seguro e HTTPS | Seção 10 | Domínio + certificado; `COOKIE_SECURE=true` |
| E-mail transacional real | Seção 8 | Provedor definido + domínio com SPF/DKIM (localmente usa Mailpit). A recuperação de senha liga sozinha quando há servidor de e-mail (`SPRING_MAIL_HOST`); conferir `APP_URL` com o domínio final, porque o link sai dele |
| Login com Google (se aprovado) | Seção 8 | URL de retorno no domínio final |
| Backup externo e snapshots | Seção 10 | Bucket S3 e rotina com teste de restauração |
| Estorno real pelo Mercado Pago | Seção 8 (pós-venda) | API de reembolsos do MP; hoje o reembolso aprovado (manual ou automático) só é confirmado por simulação local, e em produção fica pendente com alerta ao admin |
| Tela do Mercado Pago no pedido com preço de Pix | PR #40 | Conferir com credenciais de teste: cartão oculto; o saldo em conta do comprador não pode ser excluído pela API |
| Link de pagamento anterior ao trocar Pix e cartão | Parte 2 da jornada | Conferir com credenciais de teste se o Mercado Pago encerra o link antigo; se falhar, o pagamento cai na conciliação por valor diferente |
| Google e prévias de link | Bloco 1 (17/12/2026) | Definir `APP_URL` com o domínio final (endereços do `sitemap.xml`, canônicos e prévias saem dele); enviar o sitemap ao Google Search Console e cadastrar no Google Merchant |
| Código de acesso ao painel (duas etapas) | Bloco 2 (17/12/2026) | Sem e-mail real configurado (SES), ninguém da equipe entra no admin em produção. Configurar o SES antes do deploy e testar o login do dono. Localmente o código vai para o Mailpit ou, sem e-mail, aparece na tela |
| Código de acesso do cliente (aparelho novo) | Etapa D2 (21/12/2026) | Mesmo caso do código do painel: sem e-mail real (SES), o cliente não recebe o código e não entra por um aparelho novo. Com `COOKIE_SECURE=true` o cookie `lc_aparelho` passa a ser só HTTPS; testar o login em aparelho novo e em aparelho conhecido no domínio final |
| Chave de criptografia em produção | Segurança (17/12/2026) | Gerar `APP_CRIPTO_CHAVE` só para produção, guardar como segredo do servidor e com cópia fora dele (gerenciador de senhas ou AWS Secrets Manager), separada do backup do banco. Perdida a chave, CPF e códigos digitais não abrem. Testar a restauração do backup com a chave |
| HSTS e TLS | Segurança (17/12/2026) | O Spring envia HSTS sozinho em HTTPS; conferir no domínio final com o Caddy e, estável, cadastrar o domínio no preload. TLS só 1.2+ |
| Alertas de dependências | Segurança (17/12/2026) | Ligar o Dependabot (alertas e atualizações de segurança) nas configurações do GitHub |
| Código de postagem automático na devolução | PR #38 | Hoje a loja digita o código; gerar pela API de envio (Melhor Envio/Correios) |
| Repasse automático ao vendedor (split) | Marketplace (22/12/2026) | Hoje o repasse é manual com comprovante; o split do Mercado Pago exige conta de marketplace e credenciais reais |

### Antes do deploy (não depende de servidor, mas precisa ser revisto)

| Item | O que fazer |
|---|---|
| Dados falsos da vitrine | Trocar CNPJ, endereço, contatos, banners e promessas de exemplo pelos reais |
| Tabela de frete | Trocar os valores de exemplo (V20) pelos custos reais em Admin → Frete |
| Imagens e banners de exemplo | Trocar as ilustrações de `static/app/demo` pelas fotos reais (envio no admin) e os banners de exemplo de `StorefrontService` (promoção, lançamento, parceria NovaForge e CineVerso) por campanhas reais. Prévia de link com imagem SVG não aparece no WhatsApp: produto real precisa de foto em JPG/WebP |
| Marketplace | Comissão por categoria (12% de exemplo), dias de liberação do repasse (7 de exemplo) e a loja "Arena Parceira (exemplo)" com seus 6 produtos: definir os valores oficiais e tirar o exemplo (desligar `DEMO_DATA_ENABLED`) |
| Regulamento do programa | Revisão jurídica, valores oficiais de XP/VIP/prêmios e o prazo de aviso de encerramento ("A DEFINIR") em `/regulamento` |
