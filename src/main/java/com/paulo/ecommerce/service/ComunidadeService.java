package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Missão da Comunidade (22/12/2026). A loja inteira soma as compras aprovadas no período do evento; cada linha de
 * chegada (25%, 50%, 75% e 100% da meta) rende o prêmio dela (XP e, se houver, cupom ou produto no Baú,
 * {@link ComunidadeLinhasService}) a todos os participantes. Participa quem comprou ao menos 1 produto no período,
 * sem botão. Em grupo (até 6 pessoas), os membros somam as compras para a meta do grupo, que rende o prêmio do
 * grupo a cada membro que comprou. Sem limite por cliente. Criar e entrar em grupo, só até a largada (início). "Entrar num grupo" sem código põe a conta no grupo aberto
 * mais antigo com vaga (ordem de criação, nada de sorteio: regra 7). Os prêmios saem de hora em hora (e na hora,
 * pelo admin), um recibo por cliente e marco; um reembolso depois do prêmio não o tira de quem participou.
 */
@Service
public class ComunidadeService {
  public static final int[] MARCOS = {25, 50, 75, 100};
  private static final Logger log = LoggerFactory.getLogger(ComunidadeService.class);
  private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  private static final SecureRandom ALEATORIO = new SecureRandom();

  private final EventoSemanalRepository eventos;
  private final EventoComunidadeRepository regras;
  private final EventoGrupoRepository grupos;
  private final EventoParticipanteRepository participantes;
  private final EventoComunidadePremioRepository premios;
  private final PedidoRepository pedidos;
  private final UsuarioRepository usuarios;
  private final PasseService passe;
  private final NotificacaoService notificacoes;
  private final TransactionTemplate transacao;
  @org.springframework.beans.factory.annotation.Autowired private ComunidadeLinhasService linhas;

  public ComunidadeService(EventoSemanalRepository eventos, EventoComunidadeRepository regras, EventoGrupoRepository grupos,
      EventoParticipanteRepository participantes, EventoComunidadePremioRepository premios, PedidoRepository pedidos,
      UsuarioRepository usuarios, PasseService passe, NotificacaoService notificacoes,
      org.springframework.transaction.PlatformTransactionManager transacoes) {
    this.eventos = eventos;
    this.regras = regras;
    this.grupos = grupos;
    this.participantes = participantes;
    this.premios = premios;
    this.pedidos = pedidos;
    this.usuarios = usuarios;
    this.passe = passe;
    this.notificacoes = notificacoes;
    this.transacao = new TransactionTemplate(transacoes);
  }

  public record Membro(String nome, boolean voce) {}
  public record Grupo(Long id, String nome, String codigo, boolean aberto, boolean criador, List<Membro> membros,
      int vagas, long compras, int meta, boolean metaBatida) {}
  public record MeuPremio(int marco, int xp, String cupom, Long bauItemId) {}
  public record Visao(Long eventoId, long compras, int meta, int porcentagem, List<Integer> marcosBatidos,
      long participantes, long totalGrupos, int tamanhoGrupo, int metaGrupo, int xpMarco, int xpGrupo,
      boolean participando, boolean podeParticipar, boolean gruposAbertos, Grupo grupo, int xpRecebido,
      long minhasCompras, List<ComunidadeLinhasService.Linha> linhas, List<MeuPremio> meusPremios) {}

  public static final int GRUPO_MAXIMO = 6;

  /** Regras de exemplo de um evento de comunidade novo (o admin pode trocar antes de publicar). */
  public static EventoComunidade padrao(Long eventoId) {
    var regra = new EventoComunidade();
    regra.eventoId = eventoId;
    regra.metaPedidos = 20;
    regra.tamanhoGrupo = GRUPO_MAXIMO;
    regra.metaGrupoPedidos = 3;
    regra.xpMarco = 10_000;
    regra.xpGrupo = 20_000;
    return regra;
  }

  @Transactional
  public void configurar(Long eventoId, int meta, int tamanho, int metaGrupo, int xpMarco, int xpGrupo) {
    if (meta < 1 || meta > 1_000_000 || tamanho < 2 || tamanho > GRUPO_MAXIMO || metaGrupo < 1 || metaGrupo > 10_000
        || xpMarco < 0 || xpMarco > 200_000 || xpGrupo < 0 || xpGrupo > 200_000)
      throw new IllegalArgumentException("Confira a meta, o tamanho do grupo e o XP dos prêmios.");
    var evento = comunidade(eventoId);
    if (!LocalDateTime.now().isBefore(evento.inicio))
      throw new IllegalStateException("As regras da missão não mudam depois da largada.");
    var regra = regras.findById(eventoId).orElseGet(() -> padrao(eventoId));
    regra.metaPedidos = meta;
    regra.tamanhoGrupo = tamanho;
    regra.metaGrupoPedidos = metaGrupo;
    regra.xpMarco = xpMarco;
    regra.xpGrupo = xpGrupo;
    regras.save(regra);
  }

  /** Regras em vigor (as de exemplo enquanto o admin não gravar outras). */
  @Transactional(readOnly = true)
  public EventoComunidade regras(Long eventoId) {
    return regra(comunidade(eventoId));
  }

  public record GrupoAdmin(String nome, String codigo, boolean aberto, int membros, long compras, boolean metaBatida) {}

  /** Grupos do evento para o admin, com o número de membros e as compras de cada um. */
  @Transactional(readOnly = true)
  public List<GrupoAdmin> grupos(Long eventoId) {
    var evento = comunidade(eventoId);
    var regra = regra(evento);
    return grupos.findByEventoId(eventoId).stream().map(g -> {
      long compras = comprasDoGrupo(g.id, evento);
      return new GrupoAdmin(g.nome, g.codigo, g.aberto, (int) participantes.countByGrupoId(g.id), compras,
          compras >= regra.metaGrupoPedidos);
    }).toList();
  }

  /** Painel da missão para a página do evento (sem conta, só os números da loja). */
  @Transactional(readOnly = true)
  public Optional<Visao> visao(Long eventoId, Long usuarioId) {
    var evento = eventos.findById(eventoId).orElse(null);
    if (evento == null || evento.tipo != TipoEvento.COMUNIDADE) return Optional.empty();
    var regra = regra(evento);
    long compras = pedidos.comprasAprovadasEntre(evento.inicio, evento.fim);
    var agora = LocalDateTime.now();
    var minha = usuarioId == null ? null : participantes.findByEventoIdAndUsuarioId(eventoId, usuarioId).orElse(null);
    Grupo grupo = minha == null || minha.grupoId == null ? null : grupos.findById(minha.grupoId)
        .map(g -> grupo(g, regra, evento, usuarioId)).orElse(null);
    var recibos = usuarioId == null ? List.<EventoComunidadePremio>of() : premios.findByEventoIdAndUsuarioId(eventoId, usuarioId);
    int xpRecebido = recibos.stream().mapToInt(p -> p.xp).sum();
    long minhasCompras = usuarioId == null ? 0 : pedidos.comprasAprovadasEntre(List.of(usuarioId), evento.inicio, evento.fim);
    long compradores = pedidos.comprasPorClienteEntre(evento.inicio, evento.fim).size();
    return Optional.of(new Visao(eventoId, compras, regra.metaPedidos, porcentagem(compras, regra.metaPedidos),
        marcosBatidos(compras, regra.metaPedidos), compradores, grupos.countByEventoId(eventoId),
        regra.tamanhoGrupo, regra.metaGrupoPedidos, regra.xpMarco, regra.xpGrupo, minhasCompras > 0,
        agora.isBefore(evento.fim), agora.isBefore(evento.inicio), grupo, xpRecebido, minhasCompras,
        linhas.linhas(eventoId, regra), recibos.stream().sorted(java.util.Comparator.comparingInt(p -> p.marco == 0 ? 1000 : p.marco))
            .map(p -> new MeuPremio(p.marco, p.xp, p.cupomCodigo, p.bauItemId)).toList()));
  }

  @Transactional
  public Grupo criarGrupo(Long eventoId, String email, String nome, boolean aberto) {
    var usuario = cliente(email);
    var evento = antesDaLargada(eventoId);
    String limpo = nome == null ? "" : nome.strip().replaceAll("\\s+", " ");
    if (limpo.length() < 3 || limpo.length() > 40) throw new IllegalArgumentException("O nome do grupo precisa de 3 a 40 caracteres.");
    if (NomeExibicao.improprio(limpo)) throw new IllegalArgumentException("Escolha outro nome para o grupo.");
    var participante = participante(evento, usuario);
    if (participante.grupoId != null) throw new IllegalStateException("Você já está num grupo deste evento.");
    var grupo = new EventoGrupo();
    grupo.eventoId = eventoId;
    grupo.nome = limpo;
    grupo.codigo = codigoNovo();
    grupo.criadorId = usuario.getId();
    grupo.aberto = aberto;
    grupo.criadoEm = LocalDateTime.now();
    grupos.save(grupo);
    participante.grupoId = grupo.id;
    participantes.save(participante);
    return grupo(grupo, regra(evento), evento, usuario.getId());
  }

  /** Entrar num grupo pelo código que um amigo mandou, ou (sem código) no grupo aberto mais antigo com vaga. */
  @Transactional
  public Grupo entrarGrupo(Long eventoId, String email, String codigo) {
    var usuario = cliente(email);
    var evento = antesDaLargada(eventoId);
    var regra = regra(evento);
    var participante = participante(evento, usuario);
    if (participante.grupoId != null) throw new IllegalStateException("Você já está num grupo deste evento.");
    EventoGrupo grupo;
    if (codigo != null && !codigo.isBlank()) {
      grupo = grupos.findByCodigo(codigo.strip().toUpperCase()).filter(g -> g.eventoId.equals(eventoId))
          .orElseThrow(() -> new IllegalArgumentException("Código de grupo não encontrado neste evento."));
      if (participantes.countByGrupoId(grupo.id) >= regra.tamanhoGrupo) throw new IllegalStateException("Esse grupo já está completo.");
    } else {
      grupo = grupos.findByEventoIdAndAbertoTrueOrderByCriadoEmAscIdAsc(eventoId).stream()
          .filter(g -> participantes.countByGrupoId(g.id) < regra.tamanhoGrupo).findFirst()
          .orElseThrow(() -> new IllegalStateException("Nenhum grupo aberto com vaga agora. Crie o seu e convide os amigos."));
    }
    participante.grupoId = grupo.id;
    participantes.save(participante);
    return grupo(grupo, regra, evento, usuario.getId());
  }

  /** Sair do grupo antes da largada (continua participando sozinho). */
  @Transactional
  public void sairGrupo(Long eventoId, String email) {
    var usuario = cliente(email);
    antesDaLargada(eventoId);
    participantes.findByEventoIdAndUsuarioId(eventoId, usuario.getId()).ifPresent(p -> {
      Long grupoId = p.grupoId;
      p.grupoId = null;
      participantes.saveAndFlush(p);
      // O último que sai leva o grupo junto: grupo vazio não recebe ninguém sem código.
      if (grupoId != null && participantes.countByGrupoId(grupoId) == 0) grupos.deleteById(grupoId);
    });
  }

  /** Entrega os prêmios dos marcos e das metas de grupo já batidos, nos eventos de comunidade começados e que
   *  acabaram há no máximo 7 dias (um pagamento aprovado no período pode chegar um pouco depois do fim). */
  @Scheduled(fixedDelay = 60 * 60_000, initialDelay = 420_000)
  public void processarTodos() {
    var agora = LocalDateTime.now();
    for (var evento : eventos.findAll()) {
      if (evento.tipo == TipoEvento.COMUNIDADE && !agora.isBefore(evento.inicio) && evento.fim.isAfter(agora.minusDays(7)))
        processar(evento.id);
    }
  }

  /** Entrega os prêmios de um evento; devolve quantos recibos novos saíram. Cada cliente numa transação própria. */
  public int processar(Long eventoId) {
    var evento = comunidade(eventoId);
    var regra = regra(evento);
    long compras = pedidos.comprasAprovadasEntre(evento.inicio, evento.fim);
    var marcos = marcosBatidos(compras, regra.metaPedidos);
    var tabela = linhas.linhas(eventoId, regra);
    var grupoDe = new java.util.HashMap<Long, Long>();
    for (var p : participantes.findByEventoId(eventoId)) if (p.grupoId != null) grupoDe.put(p.usuarioId, p.grupoId);
    var gruposQueBateram = new java.util.HashMap<Long, Boolean>();
    int entregues = 0;
    // Participa quem comprou ao menos 1 produto no período (quem só entrou num grupo e não comprou fica de fora).
    for (var linha : pedidos.comprasPorClienteEntre(evento.inicio, evento.fim)) {
      Long usuarioId = (Long) linha[0];
      Long grupoId = grupoDe.get(usuarioId);
      boolean grupoBateu = grupoId != null && gruposQueBateram.computeIfAbsent(grupoId,
          g -> comprasDoGrupo(g, evento) >= regra.metaGrupoPedidos);
      try {
        Integer novos = transacao.execute(status -> premiar(evento, tabela, usuarioId, marcos, grupoBateu));
        entregues += novos == null ? 0 : novos;
      } catch (RuntimeException falha) {
        log.warn("Prêmio da Missão da Comunidade não entregue (evento {}, conta {}): {}", eventoId, usuarioId, falha.getMessage());
      }
    }
    return entregues;
  }

  private int premiar(EventoSemanal evento, List<ComunidadeLinhasService.Linha> tabela, Long usuarioId, List<Integer> marcos,
      boolean grupoBateu) {
    var usuario = usuarios.findLockedById(usuarioId).orElseThrow();
    if (usuario.getRole().equipe() || usuario.getExcluidaEm() != null) return 0;
    var ganhos = new java.util.ArrayList<String>();
    for (var linha : tabela) {
      boolean chegou = linha.marco() == EventoComunidadePremio.MARCO_GRUPO ? grupoBateu : marcos.contains(linha.marco());
      String nome = linha.marco() == EventoComunidadePremio.MARCO_GRUPO ? "meta do grupo" : linha.marco() + "% da meta";
      if (chegou && receber(evento, usuario, linha, "Missão da Comunidade: " + nome))
        ganhos.add(ComunidadeLinhasService.resumo(linha) + " (" + nome + ")");
    }
    if (!ganhos.isEmpty()) notificacoes.registrar(usuarioId, "Prêmio da Missão da Comunidade",
        String.join("; ", ganhos), "/eventos");
    return ganhos.size();
  }

  private boolean receber(EventoSemanal evento, Usuario usuario, ComunidadeLinhasService.Linha linha, String descricao) {
    if (premios.existsByEventoIdAndUsuarioIdAndMarco(evento.id, usuario.getId(), linha.marco())) return false;
    var recibo = new EventoComunidadePremio();
    recibo.eventoId = evento.id;
    recibo.usuarioId = usuario.getId();
    recibo.marco = linha.marco();
    recibo.xp = linha.xp();
    recibo.criadoEm = LocalDateTime.now();
    linhas.entregarExtras(usuario, evento, linha, recibo, descricao);
    premios.save(recibo);
    if (linha.xp() > 0) passe.creditarBonus(usuario, linha.xp(), "COMUNIDADE-" + evento.id + "-" + linha.marco(), descricao);
    return true;
  }

  private Grupo grupo(EventoGrupo grupo, EventoComunidade regra, EventoSemanal evento, Long usuarioId) {
    var membros = participantes.findByGrupoIdOrderByEntrouEmAsc(grupo.id);
    var lista = membros.stream().map(m -> new Membro(usuarios.findById(m.usuarioId).map(ComunidadeService::nomePublico)
        .orElse("Jogador"), m.usuarioId.equals(usuarioId))).toList();
    long compras = comprasDoGrupo(grupo.id, evento);
    return new Grupo(grupo.id, grupo.nome, grupo.codigo, grupo.aberto, grupo.criadorId.equals(usuarioId), lista,
        Math.max(0, regra.tamanhoGrupo - lista.size()), compras, regra.metaGrupoPedidos, compras >= regra.metaGrupoPedidos);
  }

  private long comprasDoGrupo(Long grupoId, EventoSemanal evento) {
    var ids = participantes.findByGrupoIdOrderByEntrouEmAsc(grupoId).stream().map(m -> m.usuarioId).toList();
    return ids.isEmpty() ? 0 : pedidos.comprasAprovadasEntre(ids, evento.inicio, evento.fim);
  }

  /** Nome de exibição, ou o primeiro nome com a inicial do sobrenome (nunca e-mail). */
  private static String nomePublico(Usuario usuario) {
    return NomeExibicao.publico(usuario.getNomeExibicao(), usuario.getNome());
  }


  private EventoParticipante participante(EventoSemanal evento, Usuario usuario) {
    return participantes.findByEventoIdAndUsuarioId(evento.id, usuario.getId()).orElseGet(() -> {
      var novo = new EventoParticipante();
      novo.eventoId = evento.id;
      novo.usuarioId = usuario.getId();
      novo.entrouEm = LocalDateTime.now();
      return participantes.save(novo);
    });
  }

  private Usuario cliente(String email) {
    // Conta travada: dois cliques ao mesmo tempo não criam duas participações nem passam do tamanho do grupo.
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    if (usuario.getRole().equipe()) throw new IllegalStateException("A equipe da loja não participa dos eventos.");
    return usuario;
  }

  private EventoSemanal comunidade(Long eventoId) {
    var evento = eventos.findById(eventoId).orElseThrow(() -> new IllegalArgumentException("Evento indisponível."));
    if (evento.tipo != TipoEvento.COMUNIDADE) throw new IllegalArgumentException("Este evento não é uma Missão da Comunidade.");
    return evento;
  }

  private EventoSemanal antesDaLargada(Long eventoId) {
    var evento = comunidade(eventoId);
    if (!LocalDateTime.now().isBefore(evento.inicio)) throw new IllegalStateException("Os grupos fecham na largada do evento.");
    return evento;
  }

  private EventoComunidade regra(EventoSemanal evento) {
    return regras.findById(evento.id).orElseGet(() -> padrao(evento.id));
  }

  private String codigoNovo() {
    for (int tentativa = 0; tentativa < 20; tentativa++) {
      var codigo = new StringBuilder();
      for (int i = 0; i < 6; i++) codigo.append(LETRAS.charAt(ALEATORIO.nextInt(LETRAS.length())));
      if (!grupos.existsByCodigo(codigo.toString())) return codigo.toString();
    }
    throw new IllegalStateException("Não foi possível criar o código do grupo. Tente de novo.");
  }

  static int porcentagem(long compras, int meta) {
    return meta <= 0 ? 0 : (int) Math.min(100, compras * 100 / meta);
  }

  static List<Integer> marcosBatidos(long compras, int meta) {
    int pct = porcentagem(compras, meta);
    return java.util.Arrays.stream(MARCOS).filter(m -> pct >= m).boxed().toList();
  }
}
