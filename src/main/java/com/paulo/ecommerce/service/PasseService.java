package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.PasseClaimResponse;
import com.paulo.ecommerce.dto.api.PasseDashboardResponse;
import com.paulo.ecommerce.dto.api.PasseDashboardResponse.ProdutoAvaliavel;
import com.paulo.ecommerce.dto.api.PasseHistoricoXpResponse;
import com.paulo.ecommerce.dto.api.PasseMissaoResponse;
import com.paulo.ecommerce.dto.api.PasseNivelResponse;
import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.CurvaXp;
import com.paulo.ecommerce.model.PasseAcaoTipo;
import com.paulo.ecommerce.model.PasseMissaoProgresso;
import com.paulo.ecommerce.model.PasseMissaoTemplate;
import com.paulo.ecommerce.model.PasseOrigemXpTipo;
import com.paulo.ecommerce.model.PassePeriodicidade;
import com.paulo.ecommerce.model.PasseProgressoUsuario;
import com.paulo.ecommerce.model.PasseRecompensaNivel;
import com.paulo.ecommerce.model.PasseRecompensaResgate;
import com.paulo.ecommerce.model.PasseTemporada;
import com.paulo.ecommerce.model.PasseXpHistorico;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PasseMissaoProgressoRepository;
import com.paulo.ecommerce.repository.PasseMissaoTemplateRepository;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseRecompensaNivelRepository;
import com.paulo.ecommerce.repository.PasseRecompensaResgateRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasseService {
  @org.springframework.beans.factory.annotation.Autowired private CadastroTitular titular;
  @org.springframework.beans.factory.annotation.Autowired private MissaoGestaoService gestaoMissoes;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.PasseMissaoAcaoRepository acoesMissoes;
  @org.springframework.beans.factory.annotation.Autowired private FidelidadeService fidelidade;
  @org.springframework.beans.factory.annotation.Autowired private BauService bau;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.RecompensaOpcaoRepository opcoes;
  @org.springframework.beans.factory.annotation.Autowired private TrilhaPasse trilha;
  @org.springframework.beans.factory.annotation.Autowired private SequenciaDias sequencia;
  @org.springframework.beans.factory.annotation.Autowired private TutorialPasse tutorialPasse;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.GamificacaoAjusteRepository ajustes;
  @org.springframework.beans.factory.annotation.Autowired private HistoricoXpPasse historicoXp;

  @org.springframework.beans.factory.annotation.Autowired private NotificacaoService notificacoes;

  private static final Locale LOCALE_PT_BR = Locale.forLanguageTag("pt-BR");
  private static final DateTimeFormatter DATE_TIME_FORMATTER =
      DateTimeFormatter.ofPattern("dd/MM HH:mm");

  @org.springframework.beans.factory.annotation.Autowired
  private com.paulo.ecommerce.repository.PasseEventoRepository eventoRepository;

  @org.springframework.beans.factory.annotation.Autowired
  private com.paulo.ecommerce.repository.PedidoRepository pedidoRepository;



  @org.springframework.beans.factory.annotation.Value("${app.pass.total-levels:30}")
  private int niveisNovasTemporadas;

  // Média por nível; a curva cresce a cada nível e soma niveis × média (30 × 20.000 = 600.000).
  @org.springframework.beans.factory.annotation.Value("${app.pass.xp-per-level:20000}")
  private int xpNivelNovasTemporadas;

  @org.springframework.beans.factory.annotation.Value("${app.pass.coupon-value:10.00}")
  private BigDecimal valorCupom;

  @org.springframework.beans.factory.annotation.Value("${app.pass.coupon-minimum:100.00}")
  private BigDecimal minimoCupom;

  private final PasseTemporadaRepository temporadaRepository;
  private final PasseRecompensaNivelRepository recompensaRepository;
  private final PasseMissaoTemplateRepository missaoTemplateRepository;
  private final PasseMissaoProgressoRepository missaoProgressoRepository;
  private final PasseProgressoUsuarioRepository progressoUsuarioRepository;
  private final PasseXpHistoricoRepository xpHistoricoRepository;
  private final PasseRecompensaResgateRepository recompensaResgateRepository;
  private final UsuarioRepository usuarioRepository;
  private final ProdutoRepository produtoRepository;

  public PasseService(
      PasseTemporadaRepository temporadaRepository,
      PasseRecompensaNivelRepository recompensaRepository,
      PasseMissaoTemplateRepository missaoTemplateRepository,
      PasseMissaoProgressoRepository missaoProgressoRepository,
      PasseProgressoUsuarioRepository progressoUsuarioRepository,
      PasseXpHistoricoRepository xpHistoricoRepository,
      PasseRecompensaResgateRepository recompensaResgateRepository,
      UsuarioRepository usuarioRepository,
      ProdutoRepository produtoRepository) {
    this.temporadaRepository = temporadaRepository;
    this.recompensaRepository = recompensaRepository;
    this.missaoTemplateRepository = missaoTemplateRepository;
    this.missaoProgressoRepository = missaoProgressoRepository;
    this.progressoUsuarioRepository = progressoUsuarioRepository;
    this.xpHistoricoRepository = xpHistoricoRepository;
    this.recompensaResgateRepository = recompensaResgateRepository;
    this.usuarioRepository = usuarioRepository;
    this.produtoRepository = produtoRepository;
  }

  /** XP de uma compra aprovada: {@value #XP_POR_REAL} por real, sem teto (limite técnico de 100 milhões). */
  public static final int XP_POR_REAL = 5_000;

  public static int xpDaCompra(BigDecimal totalPedido) {
    long xp = totalPedido.max(BigDecimal.ZERO).multiply(BigDecimal.valueOf(XP_POR_REAL)).longValue();
    return (int) Math.max(XP_POR_REAL, Math.min(100_000_000L, xp));
  }

  @Transactional
  public void garantirPasseAtual() {
    YearMonth yearMonth = YearMonth.now();
    PasseTemporada temporada =
        temporadaRepository
            .findByAnoAndMes(yearMonth.getYear(), yearMonth.getMonthValue())
            .orElseGet(() -> criarTemporada(yearMonth));

    if (temporada.isGerenciada()) return;
    criarRecompensas(temporada);
    criarMissoes(temporada);
    criarMissoesPremium(temporada);
  }

  @Transactional
  public PasseDashboardResponse carregarDashboard(String emailUsuario) {
    PasseTemporada temporada = obterPasseAtual();
    Usuario usuario = buscarUsuario(emailUsuario);
    PasseProgressoUsuario progressoUsuario = obterOuCriarProgresso(usuario, temporada);
    List<PasseRecompensaNivel> recompensas =
        recompensaRepository.findByTemporadaIdOrderByNivelAsc(temporada.getId());
    List<PasseMissaoTemplate> templates =
        missaoTemplateRepository
            .findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(
                temporada.getId());
    templates = templates.stream().filter(gestaoMissoes::ativaHoje)
        .filter(template -> !UNICAS_POR_CONTA.contains(template.getAcaoTipo())
            || !eventoRepository.existsByUsuarioIdAndAcaoAndDiaBefore(usuario.getId(), template.getAcaoTipo(), temporada.getInicioEm()))
        .toList();
    Map<Long, PasseMissaoProgresso> progressoMap =
        carregarProgressoMissao(usuario, temporada, templates);

    LocalDateTime agora = LocalDateTime.now();
    LocalDateTime premiumValidoAte = validadePremium(usuario, temporada, agora);
    boolean premiumAtivoAgora = premiumValidoAte != null;
    // Curva de XP (V58): o "xpPorNivel" da resposta é o XP do nível em andamento (cresce a cada nível).
    var curva = temporada.curva();
    int xpPorNivel = curva.passoAtual(progressoUsuario.getXpTotal());
    int xpNoNivelAtual = curva.noPasso(progressoUsuario.getXpTotal());
    int xpParaProximoNivel = curva.faltam(progressoUsuario.getXpTotal());
    java.util.Set<Long> resgatadas =
        recompensaResgateRepository
            .findByUsuarioIdAndTemporadaId(usuario.getId(), temporada.getId())
            .stream()
            .map(resgate -> resgate.getRecompensa().getId())
            .collect(Collectors.toSet());

    List<PasseNivelResponse> niveis = trilha.niveis(recompensas, curva, progressoUsuario.getXpTotal(), premiumAtivoAgora, resgatadas);

    boolean avaliacaoPendente = templates.stream()
        .anyMatch(template -> template.getAcaoTipo() == PasseAcaoTipo.REVIEW_SUBMITTED
            && !Boolean.TRUE.equals(progressoMap.get(template.getId()).getConcluida()));
    List<ProdutoAvaliavel> produtosParaAvaliar = avaliacaoPendente
        ? produtoRepository.buscarParaAvaliar(usuario.getId(), null, PageRequest.of(0, 4)).stream()
            .map(produto -> new ProdutoAvaliavel(produto.getId(), produto.getNome(),
                produto.getImagemUrl(), produto.getPreco(), produto.getEstoque(), produto.getDescricaoCurta()))
            .toList()
        : List.of();
    Long produtoParaAvaliar = produtosParaAvaliar.isEmpty() ? null : produtosParaAvaliar.get(0).id();

    List<PasseMissaoResponse> missoesDiarias =
        buildMissaoResponses(templates, progressoMap, PassePeriodicidade.DIARIA, produtoParaAvaliar);
    List<PasseMissaoResponse> missoesSemanais =
        buildMissaoResponses(templates, progressoMap, PassePeriodicidade.SEMANAL, produtoParaAvaliar);
    List<PasseMissaoResponse> missoesMensais =
        buildMissaoResponses(templates, progressoMap, PassePeriodicidade.MENSAL, produtoParaAvaliar);
    List<PasseHistoricoXpResponse> historico = historicoXp.ultimos(usuario.getId(), temporada.getId());

    return new PasseDashboardResponse(
        premiumAtivoAgora,
        precoTemporada(temporada),
        premiumValidoAte,
        temporada.getNome(),
        temporada.getInicioEm().format(DateTimeFormatter.ofPattern("dd/MM"))
            + " a "
            + temporada.getFimEm().format(DateTimeFormatter.ofPattern("dd/MM")),
        progressoUsuario.getXpTotal(),
        progressoUsuario.getNivelAtual(),
        temporada.getTotalNiveis(),
        xpPorNivel,
        xpNoNivelAtual,
        xpParaProximoNivel,
        niveis,
        missoesDiarias,
        missoesSemanais,
        missoesMensais,
        historico,
        produtosParaAvaliar,
        temporada.getFimEm(),
        sequencia.dias(usuario.getId()),
        tutorialPasse.pendente(usuario),
        vipDoPasse());
  }

  private PasseDashboardResponse.VipDoPasse vipDoPasse() {
    var cfg = fidelidade.config();
    return new PasseDashboardResponse.VipDoPasse(cfg.pontosMissao, cfg.bonusPasseTemporada, cfg.bonusPrimeiroPasse);
  }

  /** Histórico completo de XP da conta entre dois dias (página /passe/historico). */
  @Transactional(readOnly = true)
  public com.paulo.ecommerce.dto.api.PasseHistoricoPeriodoResponse historicoXp(String email, java.time.LocalDate de,
      java.time.LocalDate ate, Integer dias) {
    // "Hoje" é o dia da loja (fuso do servidor), não o do navegador.
    var hoje = java.time.LocalDate.now();
    if (de == null && ate == null) {
      int n = dias == null ? 30 : dias;
      if (n < 1 || n > 90) throw new IllegalArgumentException("Escolha um período de até 90 dias.");
      ate = hoje;
      de = hoje.minusDays(n - 1L);
    }
    // Só leitura: sem travar a conta (a trava pede uma transação que escreve).
    var usuario = usuarioRepository.findByEmail(email).orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));
    var itens = historicoXp.periodo(usuario.getId(), de, ate);
    return new com.paulo.ecommerce.dto.api.PasseHistoricoPeriodoResponse(de.toString(), ate.toString(), hoje.toString(), itens);
  }

  @Transactional
  public Map<String, Object> visualizarMissoes() {
    var temporada = obterPasseAtual();
    var templates = missaoTemplateRepository.findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(temporada.getId()).stream().filter(gestaoMissoes::ativaHoje).toList();
    return Map.of("premiumAtivo", false,
        "missoesDiarias", buildMissaoResponses(templates, Map.of(), PassePeriodicidade.DIARIA, null),
        "missoesSemanais", buildMissaoResponses(templates, Map.of(), PassePeriodicidade.SEMANAL, null),
        "missoesMensais", buildMissaoResponses(templates, Map.of(), PassePeriodicidade.MENSAL, null),
        "produtosParaAvaliar", List.of());
  }

  @Transactional
  public List<PasseNivelResponse> visualizarTrilha() {
    PasseTemporada temporada = obterPasseAtual();
    return trilha.niveis(recompensaRepository.findByTemporadaIdOrderByNivelAsc(temporada.getId()), temporada.curva(), 0, false, java.util.Set.of());
  }

  @Transactional(readOnly = true)
  public List<PasseMissaoResponse> missoesDeAvaliacao(String email, Long produtoId) {
    Usuario usuario = usuarioRepository.findByEmail(email)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", 0L));
    if (produtoRepository.buscarParaAvaliar(usuario.getId(), produtoId, PageRequest.of(0, 1)).isEmpty()) {
      return List.of();
    }

    YearMonth mes = YearMonth.now();
    var temporada = temporadaRepository.findByAnoAndMes(mes.getYear(), mes.getMonthValue());
    if (temporada.isEmpty() || !temporada.get().disponivel()) return List.of();
    return missaoTemplateRepository
        .findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(temporada.get().getId())
        .stream()
        .filter(template -> template.getAcaoTipo() == PasseAcaoTipo.REVIEW_SUBMITTED)
        .filter(template -> gestaoMissoes.aceita(template,"review-"+produtoId))
        .map(template -> {
          var periodo = resolverPeriodo(template.getPeriodicidade());
          var progresso = missaoProgressoRepository.findByUsuarioIdAndTemplateIdAndPeriodoInicio(
              usuario.getId(), template.getId(), periodo.inicio());
          return toMissaoResponse(template, progresso.orElse(null), periodo, produtoId);
        })
        .filter(missao -> !missao.concluida())
        .toList();
  }

  @Transactional(readOnly=true)
  public List<PasseMissaoResponse> missoesDoProduto(String email,Long produtoId){
    var usuario=usuarioRepository.findByEmail(email).orElseThrow();var mes=YearMonth.now();
    var atual=temporadaRepository.findByAnoAndMes(mes.getYear(),mes.getMonthValue());if(atual.isEmpty()||!atual.get().disponivel())return List.of();
    var t=atual.get();boolean premium=validadePremium(usuario,t,LocalDateTime.now())!=null;
    return missaoTemplateRepository.findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(t.getId()).stream()
      .filter(m->m.getAcaoTipo()==PasseAcaoTipo.VIEW_PRODUCT||m.getAcaoTipo()==PasseAcaoTipo.ADD_TO_CART)
      .filter(m->!m.isPremium()||premium).filter(m->gestaoMissoes.aceita(m,"produto-"+produtoId))
      .map(m->{var periodo=resolverPeriodo(m.getPeriodicidade());return toMissaoResponse(m,missaoProgressoRepository.findByUsuarioIdAndTemplateIdAndPeriodoInicio(usuario.getId(),m.getId(),periodo.inicio()).orElse(null),periodo,null);})
      .filter(m->!m.concluida()).toList();
  }

  @Transactional
  public void registrarAcaoNavegador(String email, PasseAcaoTipo acao, String referencia) {
    Usuario usuario = buscarUsuario(email);
    if (acao != PasseAcaoTipo.CHECKIN
        && acao != PasseAcaoTipo.VIEW_PRODUCT
        && acao != PasseAcaoTipo.ADD_TO_CART)
      throw new IllegalArgumentException("Ação reservada ao servidor.");
    String ref = "checkin";
    if (acao != PasseAcaoTipo.CHECKIN) {
      if (referencia == null || !referencia.matches("(?:product|cart|buy-now)-[0-9]{1,18}"))
        throw new IllegalArgumentException("Produto inválido.");
      Long id = Long.parseLong(referencia.substring(referencia.lastIndexOf('-') + 1));
      Produto produto =
          produtoRepository
              .findById(id)
              .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
      if (!produto.publicado() || produto.getProdutoPrincipalId()!=null && !produtoRepository.findById(produto.getProdutoPrincipalId()).map(Produto::publicado).orElse(false)) throw new IllegalArgumentException("Produto indisponível.");
      ref = "produto-" + id;
    }
    LocalDate dia = LocalDate.now();
    if (eventoRepository.existsByUsuarioIdAndDiaAndAcaoAndReferencia(
        usuario.getId(), dia, acao, ref)) return;
    var event = new com.paulo.ecommerce.model.PasseEvento();
    event.usuarioId = usuario.getId();
    event.dia = dia;
    event.acao = acao;
    event.referencia = ref;
    eventoRepository.save(event);
    registrarAcao(email, acao, 1, ref);
    if (acao == PasseAcaoTipo.CHECKIN) {
      eventoRepository.flush();
      registrarAcao(email, PasseAcaoTipo.STREAK_DAYS, sequencia.dias(usuario.getId()), "sequencia");
    }
  }

  /** Há missão ativa hoje com esta ação na temporada atual (consulta sem travar a conta). */
  @Transactional(readOnly = true)
  public boolean temMissaoAtiva(PasseAcaoTipo acao) {
    YearMonth mes = YearMonth.now();
    var atual = temporadaRepository.findByAnoAndMes(mes.getYear(), mes.getMonthValue());
    if (atual.isEmpty() || !atual.get().disponivel()) return false;
    return missaoTemplateRepository
        .findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(atual.get().getId()).stream()
        .anyMatch(template -> template.getAcaoTipo() == acao && gestaoMissoes.ativaHoje(template));
  }

  /**
   * Conta a ação nas missões ativas e devolve em quantas ela avançou. Na sequência de dias, {@code valor} é a
   * sequência atual (o progresso vira esse número), não um acréscimo.
   */
  @Transactional
  public int registrarAcao(
      String emailUsuario, PasseAcaoTipo acaoTipo, int valor, String referencia) {
    int avancou = 0;
    PasseTemporada temporada = obterPasseAtual();
    Usuario usuario = buscarUsuario(emailUsuario);
    List<PasseMissaoTemplate> templates =
        missaoTemplateRepository
            .findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(temporada.getId())
            .stream()
            .filter(template -> template.getAcaoTipo() == acaoTipo)
            .toList();

    for (PasseMissaoTemplate template : templates) {
      if (!gestaoMissoes.aceita(template,referencia)) continue;
      if (template.isPremium() && validadePremium(usuario, temporada, LocalDateTime.now()) == null) continue;
      PeriodoPeriodo periodo = resolverPeriodo(template.getPeriodicidade());
      PasseMissaoProgresso progresso =
          missaoProgressoRepository
              .findByUsuarioIdAndTemplateIdAndPeriodoInicio(
                  usuario.getId(), template.getId(), periodo.inicio())
              .orElseGet(() -> criarProgressoMissao(usuario, temporada, template, periodo));

      if (Boolean.TRUE.equals(progresso.getConcluida())) {
        continue;
      }

      if(valor<=0) continue;
      if(referencia==null||referencia.isBlank()||referencia.length()>120)throw new IllegalArgumentException("Referência de ação inválida.");
      String refUnica=referencia+(POR_DIA.contains(acaoTipo)?":"+LocalDate.now():"");
      if(acoesMissoes.existsByUsuarioIdAndTemplateIdAndPeriodoInicioAndReferencia(usuario.getId(),template.getId(),periodo.inicio(),refUnica))continue;
      var recibo=new com.paulo.ecommerce.model.PasseMissaoAcao();recibo.usuarioId=usuario.getId();recibo.templateId=template.getId();recibo.periodoInicio=periodo.inicio();recibo.referencia=refUnica;acoesMissoes.save(recibo);
      int incremento = Math.max(valor, 0);
      int novoProgresso = acaoTipo == PasseAcaoTipo.STREAK_DAYS
          ? Math.max(progresso.getProgressoAtual(), Math.min(template.getMetaValor(), incremento))
          : (int) Math.min(template.getMetaValor(), (long) progresso.getProgressoAtual() + incremento);
      progresso.setProgressoAtual(novoProgresso);
      avancou++;

      if (novoProgresso >= template.getMetaValor()) {
        progresso.setConcluida(Boolean.TRUE);
        progresso.setConcluidaEm(LocalDateTime.now());
        if (!Boolean.TRUE.equals(progresso.getRecompensaEntregue())) {
          entregarXpMissao(usuario, temporada, template, periodo);
          progresso.setRecompensaEntregue(Boolean.TRUE);
          progresso.setRecompensaEntregueEm(LocalDateTime.now());
        }
      }

      missaoProgressoRepository.save(progresso);
    }
    return avancou;
  }

  /** Ações que contam no máximo uma vez por dia em cada missão (com a mesma referência). */
  private static final java.util.Set<PasseAcaoTipo> POR_DIA = java.util.EnumSet.of(PasseAcaoTipo.CHECKIN,
      PasseAcaoTipo.VIEW_PRODUCT, PasseAcaoTipo.ADD_TO_CART, PasseAcaoTipo.FAVORITE_ADDED, PasseAcaoTipo.STREAK_DAYS);
  /** Missões que cada conta faz uma única vez, mesmo que voltem em outras temporadas. */
  static final java.util.Set<PasseAcaoTipo> UNICAS_POR_CONTA =
      java.util.EnumSet.of(PasseAcaoTipo.PROFILE_COMPLETED, PasseAcaoTipo.EMAIL_CONFIRMED);

  @Transactional
  public void registrarXpCompraAprovada(
      String emailUsuario, Long pedidoId, BigDecimal totalPedido) {
    registrarXpCompraAprovada(emailUsuario,pedidoId,totalPedido,0);
  }
  @Transactional
  public void registrarXpCompraAprovada(String emailUsuario,Long pedidoId,BigDecimal totalPedido,int xpExtra) {
    garantirPasseAtual();
    var mes = YearMonth.now();
    var vigente = temporadaRepository.findByAnoAndMes(mes.getYear(),mes.getMonthValue());
    if(vigente.isEmpty() || !vigente.get().disponivel()) return;
    PasseTemporada temporada = vigente.get();
    Usuario usuario = buscarUsuario(emailUsuario);
    String referencia = "PURCHASE-" + pedidoId;
    if (!xpHistoricoRepository
        .findByUsuarioIdAndOrigemTipoAndReferencia(
            usuario.getId(), PasseOrigemXpTipo.PURCHASE, referencia)
        .isEmpty()) {
      return;
    }

    // 5.000 XP por real pago, sem teto por pedido (decidido em 21/12/2026); o passe não passa do total da
    // temporada. O limite técnico só evita estouro de inteiro.
    int xpCompra = xpDaCompra(totalPedido);
    adicionarXp(
        usuario,
        temporada,
        Math.addExact(xpCompra,xpExtra),
        PasseOrigemXpTipo.PURCHASE,
        referencia,
        "Compra aprovada do pedido #" + pedidoId + (xpExtra>0?" · inclui "+Pontos.formatar(xpExtra)+" XP extra":""));

    registrarAcao(emailUsuario, PasseAcaoTipo.PURCHASE_APPROVED, 1, referencia);
    registrarAcao(
        emailUsuario,
        PasseAcaoTipo.SPEND_APPROVED_CENTS,
        totalPedido.multiply(new BigDecimal("100")).intValue(),
        referencia);
  }

  @Transactional
  public void estornarCompra(String email, Long pedidoId) {
    Usuario usuario = buscarUsuario(email);
    var registros =
        xpHistoricoRepository.findByUsuarioIdAndOrigemTipoAndReferencia(
            usuario.getId(), PasseOrigemXpTipo.PURCHASE, "PURCHASE-" + pedidoId);
    for (PasseXpHistorico registro : registros) {
      registro.setEstornado(true);
      xpHistoricoRepository.save(registro);
      PasseTemporada temporada = registro.getTemporada();
      var pedidos =
          pedidoRepository.findByUsuarioIdOrderByDataPedidoDesc(usuario.getId()).stream()
              .filter(
                  p ->
                      p.getStatus() != com.paulo.ecommerce.model.Pedido.Status.CANCELADO
                          && p.getTemporadaPasseId() == null && !p.isRecompensa()
                          && p.getPagamento() != null
                          && p.getPagamento().getStatus()
                              == com.paulo.ecommerce.model.Pagamento.StatusPagamento.APROVADO)
              .toList();
      for (PasseMissaoProgresso progresso :
          missaoProgressoRepository.findByUsuarioIdAndTemporadaId(
              usuario.getId(), temporada.getId())) {
        PasseMissaoTemplate template = progresso.getTemplate();
        if (template.getAcaoTipo() != PasseAcaoTipo.PURCHASE_APPROVED
            && template.getAcaoTipo() != PasseAcaoTipo.SPEND_APPROVED_CENTS) continue;
        var elegiveis =
            pedidos.stream()
                .filter(
                    p ->
                        p.getPagamento().getPagoEm() != null
                            && !p.getPagamento().getPagoEm().isBefore(progresso.getPeriodoInicio())
                            && p.getPagamento().getPagoEm().isBefore(progresso.getPeriodoFim()))
                .toList();
        int valor =
            template.getAcaoTipo() == PasseAcaoTipo.PURCHASE_APPROVED
                ? elegiveis.size()
                : elegiveis.stream()
                    .map(
                        p ->
                            p.getSubtotal()
                                .subtract(p.getDesconto())
                                .multiply(new BigDecimal("100")))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .min(BigDecimal.valueOf(template.getMetaValor()))
                    .intValueExact();
        progresso.setProgressoAtual(Math.min(template.getMetaValor(), valor));
        boolean completa = valor >= template.getMetaValor();
        progresso.setConcluida(completa);
        progresso.setRecompensaEntregue(completa);
        String ref = "MISSION-" + template.getCodigo() + "-" + progresso.getPeriodoInicio();
        fidelidade.reconciliarMissao(usuario.getId(), "MISSAO-" + temporada.getId() + "-" + ref, completa);
        xpHistoricoRepository
            .findByUsuarioIdAndTemporadaIdAndOrigemTipoAndReferencia(
                usuario.getId(), temporada.getId(), PasseOrigemXpTipo.MISSION, ref)
            .ifPresent(
                h -> {
                  h.setEstornado(!completa);
                  xpHistoricoRepository.save(h);
                });
        missaoProgressoRepository.save(progresso);
      }
      recalcularXp(usuario, temporada);
    }
  }

  public void recalcularXp(Usuario usuario, PasseTemporada temporada) {
    int total =
        (int)
            Math.min(
                Integer.MAX_VALUE,
                xpHistoricoRepository
                    .findByUsuarioIdAndTemporadaId(usuario.getId(), temporada.getId())
                    .stream()
                    .filter(h -> !h.isEstornado())
                    .mapToLong(PasseXpHistorico::xpLiquido)
                    .sum()
                    // Ajustes manuais da loja (etapa 7), que podem ser negativos.
                    + ajustes.somaXp(usuario.getId(), temporada.getId()));
    PasseProgressoUsuario progresso = obterOuCriarProgresso(usuario, temporada);
    progresso.setXpTotal(
        Math.max(0, Math.min(total, temporada.curva().total())));
    progresso.setNivelAtual(temporada.curva().nivelAtual(progresso.getXpTotal()));
    progressoUsuarioRepository.save(progresso);
  }

  @Transactional
  public PasseClaimResponse reclamarRecompensa(String emailUsuario, Long recompensaId) {
    return reclamarRecompensa(emailUsuario, recompensaId, null);
  }

  @Transactional
  public PasseClaimResponse reclamarRecompensa(String emailUsuario, Long recompensaId, Long produtoId) {
    PasseTemporada temporada = obterPasseAtual();
    Usuario usuario = buscarUsuario(emailUsuario);
    PasseRecompensaNivel recompensa =
        recompensaRepository
            .findById(recompensaId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Recompensa", recompensaId));

    if (!recompensa.getTemporada().getId().equals(temporada.getId()))
      throw new IllegalArgumentException("Esta recompensa não pertence à temporada atual.");
    if (exigePremium(recompensa) && validadePremium(usuario, temporada, LocalDateTime.now()) == null)
      throw new IllegalStateException("Esta recompensa exige passe premium ativo.");
    int xpNecessario = temporada.curva().necessario(recompensa.getNivel());
    PasseProgressoUsuario progresso = obterOuCriarProgresso(usuario, temporada);
    if (progresso.getXpTotal() < xpNecessario) {
      throw new IllegalStateException("Recompensa bloqueada.");
    }

    boolean primeiroResgate = recompensaResgateRepository
        .findByUsuarioIdAndRecompensaId(usuario.getId(), recompensaId)
        .map(r -> r.getCodigoEntrega() == null).orElse(true);
    PasseRecompensaResgate resgate = montarResgate(usuario, temporada, recompensa);
    var escolhas = opcoes.findByRecompensaIdOrderByIdAsc(recompensaId);
    Long itemBauId = null;
    if (!escolhas.isEmpty()) {
      var escolha = escolhas.stream().filter(o -> o.produto.getId().equals(produtoId))
          .findFirst().orElseThrow(() -> new IllegalArgumentException("Escolha o produto da recompensa."));
      itemBauId = bau.conceder(usuario.getId(), "PASSE-" + recompensaId,
          escolha.produto.nomeCompra(), escolha.produto).id;
    }
    recompensaResgateRepository.save(resgate);
    if (primeiroResgate)
      notificacoes.registrar(usuario.getId(), "Recompensa do passe resgatada", recompensa.getTitulo(), "/passe");
    return new PasseClaimResponse(
        resgate.getCodigoEntrega(), recompensa.getTitulo(), recompensa.getDescricao(), itemBauId);
  }

  /**
   * Resgate de uma recompensa (novo ou o já existente), com código de entrega e as condições do cupom
   * no momento. Usado pelo botão "pegar" e pelo fechamento da temporada (FimTemporadaService).
   */
  PasseRecompensaResgate montarResgate(
      Usuario usuario, PasseTemporada temporada, PasseRecompensaNivel recompensa) {
    PasseRecompensaResgate resgate =
        recompensaResgateRepository
            .findByUsuarioIdAndRecompensaId(usuario.getId(), recompensa.getId())
            .orElseGet(
                () -> {
                  var novo = new PasseRecompensaResgate();
                  novo.setUsuario(usuario);
                  novo.setTemporada(temporada);
                  novo.setRecompensa(recompensa);
                  novo.setPremiumNecessario(exigePremium(recompensa));
                  return novo;
                });
    if (resgate.getCodigoEntrega() == null)
      resgate.setCodigoEntrega(
          "LC-"
              + java.util
                  .UUID
                  .randomUUID()
                  .toString()
                  .replace("-", "")
                  .toUpperCase(java.util.Locale.ROOT));
    if ("Cupom".equals(recompensa.getTipoDigital()) && resgate.getValorCupom() == null) {
      if (valorCupom == null
          || valorCupom.signum() <= 0
          || minimoCupom == null
          || minimoCupom.compareTo(valorCupom) < 0)
        throw new IllegalStateException("Configuração de cupom inválida.");
      resgate.setValorCupom(valorCupom);
      resgate.setMinimoCupom(minimoCupom);
    }
    return resgate;
  }

  /** Se o cliente tinha o Premium desta temporada até o último dia dela. */
  boolean premiumAteOFim(Usuario usuario, PasseTemporada temporada) {
    return validadePremium(usuario, temporada, temporada.getFimEm().atTime(23, 59, 59)) != null;
  }

  @Transactional
  public List<Map<String, Object>> colecao(String email) {
    Usuario usuario = buscarUsuario(email);
    var resgates = recompensaResgateRepository.findByUsuarioId(usuario.getId());
    Map<Long, List<com.paulo.ecommerce.model.RecompensaOpcao>> escolhasPorRecompensa = resgates.isEmpty() ? Map.of()
        : opcoes.findByRecompensaIdInOrderByIdAsc(resgates.stream().map(r -> r.getRecompensa().getId()).distinct().toList())
            .stream().collect(java.util.stream.Collectors.groupingBy(o -> o.recompensa.getId()));
    return resgates.stream()
        .map(
            r -> {
              var escolhas = escolhasPorRecompensa.getOrDefault(r.getRecompensa().getId(), List.of());
              Map<String, Object> item = new java.util.LinkedHashMap<>();
              item.put("id", r.getRecompensa().getId());
              item.put("titulo", r.getRecompensa().getTitulo());
              item.put("tipo", r.getRecompensa().getTipoDigital());
              item.put("valor", r.getValorCupom());
              item.put("minimo", r.getMinimoCupom());
              item.put("validade", "Cupom".equals(r.getRecompensa().getTipoDigital())
                  ? r.getTemporada().getFimEm().plusDays(30).toString() : null);
              item.put(
                  "codigo",
                  r.getCodigoEntrega() == null ? "Resgate anterior" : r.getCodigoEntrega());
              item.put(
                  "usado",
                  r.getPedidoUtilizado() != null
                      && r.getPedidoUtilizado().getStatus()
                          != com.paulo.ecommerce.model.Pedido.Status.CANCELADO);
              item.put("ativo", beneficioAtivo(usuario, r));
              item.put("categoria", TrilhaPasse.categoria(r.getRecompensa().getTipoDigital()));
              item.put("destaque", TrilhaPasse.destaque(r.getRecompensa(), escolhas));
              item.put("etiqueta", TrilhaPasse.etiqueta(r.getRecompensa(), escolhas));
              item.put("nivel", r.getRecompensa().getNivel());
              item.put("temporada", r.getTemporada().getNome());
              item.put("automatico", r.isAutomatico());
              return item;
            })
        .toList();
  }

  private boolean beneficioAtivo(Usuario usuario, PasseRecompensaResgate resgate) {
    var progresso = progressoUsuarioRepository.findByUsuarioIdAndTemporadaId(
        usuario.getId(), resgate.getTemporada().getId());
    boolean premium = resgate.getPremiumNecessario() == null
        ? !gratuita(resgate.getRecompensa().getNivel())
        : resgate.getPremiumNecessario();
    // Guardado pelo fim da temporada: vale como resgatado no último dia dela.
    LocalDateTime resgatadoEm = resgate.getCriadoEm() == null || resgate.isAutomatico()
        ? resgate.getTemporada().getFimEm().atTime(23, 59)
        : resgate.getCriadoEm();
    return (!"Cupom".equals(resgate.getRecompensa().getTipoDigital())
            || !LocalDate.now().isAfter(resgate.getTemporada().getFimEm().plusDays(30)))
        && progresso.isPresent()
        && progresso.get().getXpTotal()
            >= resgate.getTemporada().curva().necessario(resgate.getRecompensa().getNivel())
        && (!premium || validadePremium(usuario, resgate.getTemporada(), resgatadoEm) != null);
  }

  @Transactional
  public BigDecimal usarCupom(
      Usuario usuario, String codigo, com.paulo.ecommerce.model.Pedido pedido) {
    var resgate = validarCupom(usuario, codigo, pedido.getSubtotal());
    resgate.setPedidoUtilizado(pedido);
    recompensaResgateRepository.save(resgate);
    return resgate.getValorCupom();
  }

  public BigDecimal consultarDescontoCupom(Usuario usuario, String codigo, BigDecimal subtotal) {
    return validarCupom(usuario, codigo, subtotal).getValorCupom();
  }

  private PasseRecompensaResgate validarCupom(Usuario usuario, String codigo, BigDecimal subtotal) {
    var resgate =
        recompensaResgateRepository
            .findByUsuarioIdAndCodigoEntrega(
                usuario.getId(), codigo.trim().toUpperCase(java.util.Locale.ROOT))
            .orElseThrow(() -> new IllegalArgumentException("Cupom não encontrado nesta conta."));
    if (!"Cupom".equals(resgate.getRecompensa().getTipoDigital())
        || !beneficioAtivo(usuario, resgate))
      throw new IllegalArgumentException("Cupom indisponível ou expirado.");
    if (resgate.getPedidoUtilizado() != null
        && resgate.getPedidoUtilizado().getStatus()
            != com.paulo.ecommerce.model.Pedido.Status.CANCELADO)
      throw new IllegalArgumentException("Cupom já utilizado ou reservado em outro pedido.");
    if (resgate.getValorCupom() == null || resgate.getMinimoCupom() == null)
      throw new IllegalStateException("Resgate o cupom novamente para emitir as condições.");
    if (subtotal.compareTo(resgate.getMinimoCupom()) < 0) {
      var moeda = java.text.NumberFormat.getCurrencyInstance(LOCALE_PT_BR);
      throw new IllegalArgumentException("Este cupom exige " + moeda.format(resgate.getMinimoCupom()) + " em produtos.");
    }
    return resgate;
  }

  @Transactional
  public byte[] baixarBeneficio(String email, Long recompensaId) {
    Usuario usuario = buscarUsuario(email);
    var resgate =
        recompensaResgateRepository
            .findByUsuarioIdAndRecompensaId(usuario.getId(), recompensaId)
            .orElseThrow(() -> new IllegalArgumentException("Resgate este benefício primeiro."));
    if (!beneficioAtivo(usuario, resgate))
      throw new IllegalArgumentException("Benefício indisponível.");
    if ("Cupom".equals(resgate.getRecompensa().getTipoDigital()) || "Fisico".equals(resgate.getRecompensa().getTipoDigital()))
      throw new IllegalArgumentException("Use o código do cupom no checkout.");
    String svg =
        """
            <svg xmlns="http://www.w3.org/2000/svg" width="1600" height="900" viewBox="0 0 1600 900"><defs><linearGradient id="g"><stop stop-color="#0f172a"/><stop offset="1" stop-color="#1d4ed8"/></linearGradient></defs><rect width="1600" height="900" fill="url(#g)"/><circle cx="800" cy="400" r="180" fill="none" stroke="#93c5fd" stroke-width="12"/><text x="800" y="430" text-anchor="middle" fill="white" font-size="100">%d</text><text x="800" y="700" text-anchor="middle" fill="white" font-size="42">LEVEL COMMERCE</text></svg>
            """
            .formatted(resgate.getRecompensa().getNivel());
    return svg.getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }

  @Transactional
  public void aplicarTema(String email, Long recompensaId) {
    Usuario usuario = buscarUsuario(email);
    var resgate =
        recompensaResgateRepository
            .findByUsuarioIdAndRecompensaId(usuario.getId(), recompensaId)
            .orElseThrow(() -> new IllegalArgumentException("Resgate o tema primeiro."));
    if (!beneficioAtivo(usuario, resgate))
      throw new IllegalArgumentException("Benefício indisponível.");
    switch (resgate.getRecompensa().getTipoDigital()) {
      case "Tema" -> usuario.setTemaPasse("azul");
      case "Avatar" -> usuario.setAvatarPasse(recompensaId);
      case "Badge" -> usuario.setBadgePasse(recompensaId);
      default -> throw new IllegalArgumentException(
          "Este benefício deve ser baixado ou usado no checkout.");
    }
    usuarioRepository.save(usuario);
  }

  private boolean gratuita(int nivel) {
    return nivel % 3 == 0 || nivel == 1 || nivel % 5 == 0;
  }

  private boolean exigePremium(PasseRecompensaNivel recompensa) {
    return recompensa.isPremium();
  }

  private LocalDateTime validadePremium(Usuario usuario, PasseTemporada temporada, LocalDateTime referencia) {
    var fim = temporada.getFimEm().plusDays(1).atStartOfDay();
    if (!referencia.isBefore(fim)) return null;
    return pedidoRepository.pagamentosPasse(usuario.getId(), temporada.getId(), temporada.getInicioEm().atStartOfDay())
        .stream().filter(p -> p.getTemporadaPasseId().equals(temporada.getId()))
        .anyMatch(p -> p.getPagamento().getPagoEm() != null
            && !p.getPagamento().getPagoEm().isAfter(referencia)
            && p.getPagamento().getPagoEm().isBefore(fim)) ? fim : null;
  }

  /** O Premium desta temporada vale agora para esta pessoa. */
  public boolean premiumAtivo(Usuario usuario, PasseTemporada temporada) {
    return validadePremium(usuario, temporada, LocalDateTime.now()) != null;
  }

  public void validarTemporadaCompra(Long id) {
    var temporada = temporadaRepository.findById(id).orElseThrow();
    if (!temporada.disponivel())
      throw new IllegalStateException("A temporada deste pedido encerrou. O pagamento exige conciliação.");
  }

  @Transactional
  public Long criarPedidoPremium(String email) {
    Usuario usuario = buscarUsuario(email);
    titular.verificar(usuario);
    PasseTemporada temporada = obterPasseAtual();
    if (validadePremium(usuario, temporada, LocalDateTime.now()) != null)
      throw new IllegalStateException("Seu Passe Premium já está ativo.");
    var aberto = pedidoRepository.findFirstByUsuarioIdAndPasseMensalTrueAndStatusAndDataPedidoAfterOrderByIdDesc(
        usuario.getId(), com.paulo.ecommerce.model.Pedido.Status.PENDENTE, LocalDateTime.now().minusHours(24));
    if (aberto.isPresent() && temporada.getId().equals(aberto.get().getTemporadaPasseId())) return aberto.get().getId();
    Produto produto =
        produtoRepository
            .findBySku("PASSE-MENSAL-" + temporada.getSlug())
            .orElseGet(
                () -> {
                  Produto virtual = new Produto();
                  virtual.setNome("Passe Premium · " + temporada.getNome());
                  virtual.setTipo(Produto.Tipo.DIGITAL);
                  virtual.setSku("PASSE-MENSAL-" + temporada.getSlug());
                  virtual.setPreco(precoTemporada(temporada));
                  virtual.setAtivo(false);
                  virtual.setEstoque(0);
                  return produtoRepository.save(virtual);
                });
    var pedido = new com.paulo.ecommerce.model.Pedido();
    pedido.setUsuario(usuario);
    pedido.setTemporadaPasseId(temporada.getId());
    pedido.setPasseMensal(true);
    pedido.setNumero(NumeroPedido.novo("PP"));
    pedido.setSubtotal(precoTemporada(temporada));
    pedido.setFrete(BigDecimal.ZERO);
    pedido.setTotal(precoTemporada(temporada));
    pedido.setEnderecoEntrega("Entrega digital na conta");
    var item = new com.paulo.ecommerce.model.ItemPedido();
    item.setPedido(pedido);
    item.setProduto(produto);
    item.setQuantidade(1);
    item.setPrecoUnitario(precoTemporada(temporada));
    pedido.setItens(List.of(item));
    return pedidoRepository.save(pedido).getId();
  }

  private List<PasseMissaoResponse> buildMissaoResponses(
      List<PasseMissaoTemplate> templates,
      Map<Long, PasseMissaoProgresso> progressoMap,
      PassePeriodicidade periodicidade,
      Long produtoParaAvaliar) {
    return templates.stream()
        .filter(template -> template.getPeriodicidade() == periodicidade)
        .map(template -> toMissaoResponse(template, progressoMap.get(template.getId()),
            resolverPeriodo(periodicidade), produtoParaAvaliar))
        .toList();
  }

  private PasseMissaoResponse toMissaoResponse(PasseMissaoTemplate template,
      PasseMissaoProgresso progresso, PeriodoPeriodo periodo, Long produtoParaAvaliar) {
    CtaMissao cta = resolverCta(template.getAcaoTipo(), produtoParaAvaliar);
    if(template.getProdutoId()!=null)cta=new CtaMissao(template.getAcaoTipo()==PasseAcaoTipo.REVIEW_SUBMITTED?"Avaliar":"Ver produto","/produto/"+template.getProdutoId()+(template.getAcaoTipo()==PasseAcaoTipo.REVIEW_SUBMITTED?"?avaliar=1":""));
    else if(template.getCategoriaId()!=null)cta=new CtaMissao("Ver categoria","/catalogo?categoriaId="+template.getCategoriaId());
    else if(template.getEventoId()!=null&&template.getAcaoTipo()==PasseAcaoTipo.CHECKIN)cta=new CtaMissao("Ver evento","/eventos");
    var fimTemporada = template.getTemporada().getFimEm().plusDays(1).atStartOfDay();
    var fim = periodo.fim().isAfter(fimTemporada) ? fimTemporada : periodo.fim();
    if(template.getFimEm()!=null&&fim.isAfter(template.getFimEm().plusDays(1).atStartOfDay()))fim=template.getFimEm().plusDays(1).atStartOfDay();
    return new PasseMissaoResponse(
        template.getId(), template.getPeriodicidade().name(), template.getAcaoTipo().name(),
        template.getTitulo(), template.getDescricao(),
        progresso == null ? 0 : progresso.getProgressoAtual(), template.getMetaValor(),
        template.getXpRecompensa(), progresso != null && Boolean.TRUE.equals(progresso.getConcluida()),
        fim.format(DATE_TIME_FORMATTER), cta.label(), cta.href(), template.isPremium(),template.isEspecial(),template.isLendaria());
  }

  private Map<Long, PasseMissaoProgresso> carregarProgressoMissao(
      Usuario usuario, PasseTemporada temporada, List<PasseMissaoTemplate> templates) {
    return templates.stream()
        .map(
            template -> {
              PeriodoPeriodo periodo = resolverPeriodo(template.getPeriodicidade());
              return missaoProgressoRepository
                  .findByUsuarioIdAndTemplateIdAndPeriodoInicio(
                      usuario.getId(), template.getId(), periodo.inicio())
                  .orElseGet(
                      () ->
                          missaoProgressoRepository.save(
                              criarProgressoMissao(usuario, temporada, template, periodo)));
            })
        .collect(
            Collectors.toMap(progresso -> progresso.getTemplate().getId(), progresso -> progresso));
  }

  private BigDecimal precoTemporada(PasseTemporada t){return t.getPreco()==null?fidelidade.config().precoPasse:t.getPreco();}

  /** XP atual da conta na temporada (para limitar ajustes manuais). */
  public int xpAtual(Usuario usuario, PasseTemporada temporada) {
    return obterOuCriarProgresso(usuario, temporada).getXpTotal();
  }

  /** Temporada do mês, se estiver disponível; null fora de temporada. */
  public PasseTemporada temporadaDisponivel() {
    var mes = YearMonth.now();
    return temporadaRepository.findByAnoAndMes(mes.getYear(), mes.getMonthValue())
        .filter(PasseTemporada::disponivel).orElse(null);
  }

  private PasseTemporada obterPasseAtual() {
    garantirPasseAtual();
    YearMonth yearMonth = YearMonth.now();
    var atual = temporadaRepository.findByAnoAndMes(yearMonth.getYear(), yearMonth.getMonthValue())
        .orElseThrow(() -> new IllegalStateException("Passe mensal atual nao encontrado."));
    if (!atual.disponivel()) throw new IllegalStateException("O passe desta temporada ainda não está disponível.");
    return atual;
  }

  private Usuario buscarUsuario(String emailUsuario) {
    return usuarioRepository
        .findLockedByEmail(emailUsuario)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));
  }

  private PasseProgressoUsuario obterOuCriarProgresso(Usuario usuario, PasseTemporada temporada) {
    return progressoUsuarioRepository
        .findByUsuarioIdAndTemporadaId(usuario.getId(), temporada.getId())
        .orElseGet(
            () -> {
              PasseProgressoUsuario progresso = new PasseProgressoUsuario();
              progresso.setUsuario(usuario);
              progresso.setTemporada(temporada);
              return progressoUsuarioRepository.save(progresso);
            });
  }

  private PasseMissaoProgresso criarProgressoMissao(
      Usuario usuario,
      PasseTemporada temporada,
      PasseMissaoTemplate template,
      PeriodoPeriodo periodo) {
    PasseMissaoProgresso progresso = new PasseMissaoProgresso();
    progresso.setUsuario(usuario);
    progresso.setTemporada(temporada);
    progresso.setTemplate(template);
    progresso.setPeriodoInicio(periodo.inicio());
    progresso.setPeriodoFim(periodo.fim());
    return progresso;
  }

  private void entregarXpMissao(
      Usuario usuario,
      PasseTemporada temporada,
      PasseMissaoTemplate template,
      PeriodoPeriodo periodo) {
    String referencia = "MISSION-" + template.getCodigo() + "-" + periodo.inicio();
    fidelidade.creditar(usuario.getId(), "MISSAO-" + temporada.getId() + "-" + referencia,
        fidelidade.config().pontosMissao, null);
    adicionarXp(
        usuario,
        temporada,
        template.getXpRecompensa(),
        PasseOrigemXpTipo.MISSION,
        referencia,
        template.getTitulo());
  }

  public record GanhoBonus(int xp, int nivelAnterior, int nivelAtual, boolean recompensaLiberada) {}

  /**
   * XP fixo e único (referência própria) na temporada atual, como o bônus do tutorial. Quem chama já
   * travou a conta. Diz se algum prêmio gratuito foi liberado pelos níveis ganhos.
   */
  @Transactional
  public GanhoBonus creditarBonus(Usuario usuario, int xp, String referencia, String descricao) {
    PasseTemporada temporada = obterPasseAtual();
    PasseProgressoUsuario antes = obterOuCriarProgresso(usuario, temporada);
    int xpAntes = antes.getXpTotal();
    int nivelAntes = antes.getNivelAtual();
    if (xp > 0) adicionarXp(usuario, temporada, xp, PasseOrigemXpTipo.MISSION, referencia, descricao);
    PasseProgressoUsuario depois = obterOuCriarProgresso(usuario, temporada);
    int nivelDepois = depois.getNivelAtual();
    boolean premio = nivelDepois > nivelAntes && recompensaRepository.findByTemporadaIdOrderByNivelAsc(temporada.getId())
        .stream().anyMatch(r -> !r.isPremium() && r.getNivel() > nivelAntes && r.getNivel() <= nivelDepois);
    return new GanhoBonus(depois.getXpTotal() - xpAntes, nivelAntes, nivelDepois, premio);
  }

  private void adicionarXp(
      Usuario usuario,
      PasseTemporada temporada,
      int xp,
      PasseOrigemXpTipo origemTipo,
      String referencia,
      String descricao) {
    var existente =
        xpHistoricoRepository.findByUsuarioIdAndTemporadaIdAndOrigemTipoAndReferencia(
            usuario.getId(), temporada.getId(), origemTipo, referencia);
    if (existente.isPresent()) {
      if (existente.get().isEstornado()) {
        existente.get().setEstornado(false);
        xpHistoricoRepository.save(existente.get());
        recalcularXp(usuario, temporada);
      }
      return;
    }

    PasseProgressoUsuario progressoUsuario = obterOuCriarProgresso(usuario, temporada);
    var curva = temporada.curva();
    int xpTotal = (int) Math.min(curva.total(), (long) progressoUsuario.getXpTotal() + xp);
    int xpAnterior = progressoUsuario.getXpTotal();
    int nivelAnterior = progressoUsuario.getNivelAtual();
    int xpCreditado = xpTotal - xpAnterior;
    progressoUsuario.setXpTotal(xpTotal);
    progressoUsuario.setNivelAtual(curva.nivelAtual(xpTotal));
    progressoUsuario.setUltimoGanhoXpEm(LocalDateTime.now());
    progressoUsuarioRepository.save(progressoUsuario);

    PasseXpHistorico historico = new PasseXpHistorico();
    historico.setUsuario(usuario);
    historico.setTemporada(temporada);
    historico.setOrigemTipo(origemTipo);
    historico.setReferencia(referencia);
    historico.setXpGanho(xp);
    historico.setDescricao(descricao);
    xpHistoricoRepository.save(historico);
    if (xpCreditado > 0) {
      String mensagem = "+" + Pontos.formatar(xpCreditado) + " XP · " + descricao;
      if (progressoUsuario.getNivelAtual() > nivelAnterior) {
        mensagem += " · Nível " + progressoUsuario.getNivelAtual() + " alcançado";
      }
      if (curva.liberados(xpTotal) > curva.liberados(xpAnterior)
          && premioLiberado(usuario, temporada, curva.liberados(xpAnterior), curva.liberados(xpTotal))) {
        mensagem += " · Recompensa disponível";
      }
      notificacoes.registrar(usuario.getId(), "XP recebido", mensagem, "/passe");
    }
  }

  private boolean premioLiberado(Usuario usuario, PasseTemporada temporada, int nivelAntes, int nivelDepois) {
    var resgatados = recompensaResgateRepository.findByUsuarioIdAndTemporadaId(usuario.getId(), temporada.getId())
        .stream().map(resgate -> resgate.getRecompensa().getId()).collect(Collectors.toSet());
    boolean premium = validadePremium(usuario, temporada, LocalDateTime.now()) != null;
    return recompensaRepository.findByTemporadaIdOrderByNivelAsc(temporada.getId()).stream()
        .anyMatch(recompensa -> recompensa.getNivel() > nivelAntes && recompensa.getNivel() <= nivelDepois
            && !resgatados.contains(recompensa.getId()) && (premium || !exigePremium(recompensa)));
  }

  private PasseTemporada criarTemporada(YearMonth yearMonth) {
    PasseTemporada temporada = new PasseTemporada();
    temporada.setAno(yearMonth.getYear());
    temporada.setMes(yearMonth.getMonthValue());
    temporada.setSlug(
        "passe-" + yearMonth.getYear() + "-" + String.format("%02d", yearMonth.getMonthValue()));
    String mesNome = yearMonth.getMonth().getDisplayName(TextStyle.FULL, LOCALE_PT_BR);
    temporada.setNome("Passe " + capitalize(mesNome) + " " + yearMonth.getYear());
    if (niveisNovasTemporadas < 1
        || niveisNovasTemporadas > 100
        || xpNivelNovasTemporadas < 1
        || xpNivelNovasTemporadas > 1_000_000)
      throw new IllegalStateException("Configuração de níveis inválida.");
    temporada.setTotalNiveis(niveisNovasTemporadas);
    temporada.setXpPorNivel(xpNivelNovasTemporadas);
    temporada.setXpNiveis(CurvaXp.gerar(niveisNovasTemporadas, niveisNovasTemporadas * xpNivelNovasTemporadas));
    temporada.setAtiva(Boolean.TRUE);
    temporada.setInicioEm(yearMonth.atDay(1));
    temporada.setFimEm(yearMonth.atEndOfMonth());
    return temporadaRepository.save(temporada);
  }

  private void criarRecompensas(PasseTemporada temporada) {
    String[] tipos = {"Cupom", "Avatar", "Wallpaper", "Badge", "Tema"};
    var existentes = recompensaRepository.findByTemporadaIdOrderByNivelAsc(temporada.getId()).stream()
        .map(r -> r.getNivel() + "-" + r.isPremium()).collect(Collectors.toSet());
    for (int nivel = 1; nivel <= temporada.getTotalNiveis(); nivel++) {
      for (boolean premium : new boolean[] {false, true}) {
        if (!premium && !gratuita(nivel) && nivel != temporada.getTotalNiveis()) continue;
        if (existentes.contains(nivel + "-" + premium)) continue;
        var recompensa = new PasseRecompensaNivel();
        recompensa.setTemporada(temporada);
        recompensa.setNivel(nivel);
        recompensa.setPremium(premium);
        recompensa.setTitulo((premium ? "Premium" : "Gratuito") + " · nível " + nivel);
        recompensa.setDescricao(descricaoRecompensa(nivel));
        recompensa.setTipoDigital(tipos[(nivel - 1) % tipos.length]);
        recompensa.setCodigo("LEVEL-" + temporada.getId() + "-" + nivel + "-" + premium);
        recompensaRepository.save(recompensa);
      }
    }
  }

  // Premium (21/12/2026): cinco missões do mês, duas lendárias de 200 mil e três de 100 mil. Só check-in,
  // ver produto e carrinho (o Premium nunca pede compra), como no editor da temporada.
  private void criarMissoesPremium(PasseTemporada temporada) {
    criarMissao(temporada, "premium-lenda-presenca", "Lenda da presença", "Faça check-in em 20 dias da temporada.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.CHECKIN, 20, 200000, 50);
    criarMissao(temporada, "premium-lenda-explorador", "Lenda exploradora", "Visite 50 páginas de produto na temporada.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.VIEW_PRODUCT, 50, 200000, 51);
    criarMissao(temporada, "premium-presenca", "Presença Premium", "Faça check-in em 10 dias da temporada.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.CHECKIN, 10, 100000, 52);
    criarMissao(temporada, "premium-vitrine-25", "Vitrine Premium", "Visite 25 páginas de produto na temporada.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.VIEW_PRODUCT, 25, 100000, 53);
    criarMissao(temporada, "premium-selecao", "Sua seleção Premium", "Adicione 3 produtos ao carrinho, sem obrigação de compra.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.ADD_TO_CART, 3, 100000, 54);
    for (var missao : missaoTemplateRepository
        .findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(temporada.getId())) {
      if (missao.getCodigo().startsWith("premium-")) missao.setPremium(true);
      if (missao.getCodigo().startsWith("premium-lenda-")) missao.setLendaria(true);
    }
  }

  private void criarMissoes(PasseTemporada temporada) {
    criarMissao(
        temporada,
        "daily-checkin",
        "Check-in diario",
        "Entre na loja e marque sua presenca do dia.",
        PassePeriodicidade.DIARIA,
        PasseAcaoTipo.CHECKIN,
        1,
        2000,
        1);
    criarMissao(
        temporada,
        "daily-view-products",
        "Ver 3 produtos",
        "Explore 3 paginas de produto no mesmo dia.",
        PassePeriodicidade.DIARIA,
        PasseAcaoTipo.VIEW_PRODUCT,
        3,
        2000,
        2);
    criarMissao(
        temporada,
        "daily-add-cart",
        "Adicionar item ao carrinho",
        "Coloque 1 item no carrinho para testar a jornada.",
        PassePeriodicidade.DIARIA,
        PasseAcaoTipo.ADD_TO_CART,
        1,
        1500,
        3);

    criarMissao(
        temporada,
        "weekly-approved-order",
        "1 compra aprovada",
        "Conclua 1 compra com pagamento aprovado na semana.",
        PassePeriodicidade.SEMANAL,
        PasseAcaoTipo.PURCHASE_APPROVED,
        1,
        12000,
        4);

    criarMissao(
        temporada,
        "weekly-review",
        "Fazer 1 avaliacao",
        "Avalie um produto comprado para gerar confianca na loja.",
        PassePeriodicidade.SEMANAL,
        PasseAcaoTipo.REVIEW_SUBMITTED,
        1,
        9000,
        6);

    criarMissao(
        temporada,
        "monthly-approved-orders",
        "3 compras aprovadas",
        "Feche 3 pedidos aprovados durante a temporada.",
        PassePeriodicidade.MENSAL,
        PasseAcaoTipo.PURCHASE_APPROVED,
        3,
        40000,
        7);

    criarMissao(temporada, "daily-view-five", "Explorar 5 produtos",
        "Visite cinco páginas de produto diferentes hoje.",
        PassePeriodicidade.DIARIA, PasseAcaoTipo.VIEW_PRODUCT, 5, 3000, 4);
    criarMissao(temporada, "weekly-view-ten", "Explorar 10 produtos",
        "Visite dez páginas de produto durante a semana.",
        PassePeriodicidade.SEMANAL, PasseAcaoTipo.VIEW_PRODUCT, 10, 7000, 5);
    criarMissao(temporada, "weekly-checkin-three", "Fazer 3 check-ins",
        "Visite a loja em três dias desta semana.",
        PassePeriodicidade.SEMANAL, PasseAcaoTipo.CHECKIN, 3, 7000, 9);
    criarMissao(temporada, "monthly-checkin-ten", "Fazer 10 check-ins",
        "Visite a loja em dez dias desta temporada.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.CHECKIN, 10, 25000, 8);
    criarMissao(temporada, "monthly-view-twenty", "Explorar 20 produtos",
        "Visite vinte páginas de produto durante o mês.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.VIEW_PRODUCT, 20, 20000, 9);
    criarMissao(temporada, "monthly-reviews-two", "Publicar 2 avaliações",
        "Avalie dois produtos comprados durante a temporada.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.REVIEW_SUBMITTED, 2, 25000, 10);

    // Missões da etapa 3. Valores de XP são exemplos de demonstração (os oficiais serão decididos).
    criarMissao(temporada, "daily-favorite", "Favoritar um produto",
        "Guarde nos favoritos um produto que você quer acompanhar.",
        PassePeriodicidade.DIARIA, PasseAcaoTipo.FAVORITE_ADDED, 1, 1500, 5);
    criarMissao(temporada, "weekly-streak-three", "Sequência de 3 dias",
        "Faça check-in três dias seguidos.",
        PassePeriodicidade.SEMANAL, PasseAcaoTipo.STREAK_DAYS, 3, 5000, 10);
    criarMissao(temporada, "monthly-streak-seven", "Sequência de 7 dias",
        "Faça check-in sete dias seguidos.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.STREAK_DAYS, 7, 25000, 11);
    criarMissao(temporada, "special-profile", "Complete seu perfil",
        "Confirme seus dados de titular e salve um endereço de entrega. Vale uma vez por conta.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.PROFILE_COMPLETED, 1, 10000, 12, true);
    criarMissao(temporada, "special-email", "Confirme seu e-mail",
        "Clique no link que enviamos para o seu e-mail. Vale uma vez por conta.",
        PassePeriodicidade.MENSAL, PasseAcaoTipo.EMAIL_CONFIRMED, 1, 5000, 13, true);
  }



  private void criarMissao(
      PasseTemporada temporada,
      String codigo,
      String titulo,
      String descricao,
      PassePeriodicidade periodicidade,
      PasseAcaoTipo acaoTipo,
      int metaValor,
      int xpRecompensa,
      int ordem) {
    criarMissao(temporada, codigo, titulo, descricao, periodicidade, acaoTipo, metaValor, xpRecompensa, ordem, false);
  }

  private void criarMissao(PasseTemporada temporada, String codigo, String titulo, String descricao,
      PassePeriodicidade periodicidade, PasseAcaoTipo acaoTipo, int metaValor, int xpRecompensa, int ordem,
      boolean especial) {
    if (missaoTemplateRepository.existsByTemporadaIdAndCodigo(temporada.getId(), codigo)) return;
    PasseMissaoTemplate missao = new PasseMissaoTemplate();
    missao.setTemporada(temporada);
    missao.setCodigo(codigo);
    missao.setTitulo(titulo);
    missao.setDescricao(descricao);
    missao.setPeriodicidade(periodicidade);
    missao.setAcaoTipo(acaoTipo);
    missao.setMetaValor(metaValor);
    missao.setXpRecompensa(xpRecompensa);
    missao.setOrdemExibicao(ordem);
    missao.setEspecial(especial);
    missaoTemplateRepository.save(missao);
  }

  private String descricaoRecompensa(int nivel) {
    return switch ((nivel - 1) % 5) {
      case 0 -> "Cupom pessoal de R$ 10 para produtos a partir de R$ 100; uso único até 30 dias"
          + " após a temporada.";
      case 1 -> "Avatar exclusivo da temporada para a conta.";
      case 2 -> "Wallpaper premium da LEVEL COMMERCE.";
      case 3 -> "Badge de perfil para exibir progresso.";
      default -> "Tema digital para personalizar sua area do cliente.";
    };
  }

  private PeriodoPeriodo resolverPeriodo(PassePeriodicidade periodicidade) {
    LocalDateTime now = LocalDateTime.now();
    return switch (periodicidade) {
      case DIARIA -> {
        LocalDateTime inicio = now.toLocalDate().atStartOfDay();
        yield new PeriodoPeriodo(inicio, inicio.plusDays(1));
      }
      case SEMANAL -> {
        LocalDate inicioData = now.toLocalDate().with(DayOfWeek.MONDAY);
        LocalDateTime inicio = LocalDateTime.of(inicioData, LocalTime.MIN);
        yield new PeriodoPeriodo(inicio, inicio.plusWeeks(1));
      }
      case MENSAL -> {
        LocalDate inicioData = now.toLocalDate().withDayOfMonth(1);
        LocalDateTime inicio = LocalDateTime.of(inicioData, LocalTime.MIN);
        yield new PeriodoPeriodo(inicio, inicio.plusMonths(1));
      }
    };
  }

  private String capitalize(String text) {
    if (text == null || text.isBlank()) {
      return "";
    }
    return text.substring(0, 1).toUpperCase(LOCALE_PT_BR) + text.substring(1);
  }

  private CtaMissao resolverCta(PasseAcaoTipo acao, Long produtoParaAvaliar) {
    return switch (acao) {
      case REVIEW_SUBMITTED -> produtoParaAvaliar != null
          ? new CtaMissao("Avaliar", "/produto/" + produtoParaAvaliar + "?avaliar=1")
          : new CtaMissao("Meus pedidos", "/pedidos");
      case VIEW_PRODUCT -> new CtaMissao("Ver produtos", "/catalogo");
      case ADD_TO_CART -> new CtaMissao("Ver catálogo", "/catalogo");
      case PURCHASE_APPROVED, SPEND_APPROVED_CENTS -> new CtaMissao("Comprar", "/catalogo");
      case CHECKIN, STREAK_DAYS -> new CtaMissao("Voltar amanhã", null);
      case FAVORITE_ADDED -> new CtaMissao("Ver produtos", "/catalogo");
      case PROFILE_COMPLETED -> new CtaMissao("Completar perfil", "/perfil");
      case EMAIL_CONFIRMED -> new CtaMissao("Confirmar e-mail", "/perfil");
    };
  }

  private record PeriodoPeriodo(LocalDateTime inicio, LocalDateTime fim) {}

  private record CtaMissao(String label, String href) {}
}
