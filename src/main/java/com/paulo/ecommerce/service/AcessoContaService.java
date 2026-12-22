package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ContaEvento;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ContaEventoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Segurança da conta (padrão Mercado Livre, etapa D1): registra logins e trocas de senha, lista os aparelhos
 * conectados (sessões do {@link SessionRegistry}, um servidor só), encerra sessões e avisa por e-mail quando a
 * conta entra por um aparelho novo. Nada sensível é guardado: rótulo do aparelho, IP cortado e resumo da sessão.
 */
@Service
public class AcessoContaService {
  private static final Logger log = LoggerFactory.getLogger(AcessoContaService.class);
  static final Set<ContaEvento.Tipo> LOGINS = Set.of(ContaEvento.Tipo.LOGIN, ContaEvento.Tipo.LOGIN_NOVO_APARELHO);
  /** Cookie do aparelho confirmado: aleatório, só o navegador o tem; o banco guarda o SHA-256. */
  public static final String COOKIE = "lc_aparelho";
  private static final java.security.SecureRandom ALEATORIO = new java.security.SecureRandom();

  public record Sessao(String id, String dispositivo, String ip, LocalDateTime desde, LocalDateTime ultimoUso, boolean atual) {}
  public record Evento(String tipo, String descricao, String dispositivo, String ip, LocalDateTime quando) {}
  public record Painel(List<Sessao> sessoes, List<Evento> atividade) {}

  private final ContaEventoRepository eventos;
  private final UsuarioRepository usuarios;
  private final SessionRegistry registro;
  private final EmailService email;

  private final boolean verificarAparelho;
  private final boolean cookieSeguro;

  public AcessoContaService(ContaEventoRepository eventos, UsuarioRepository usuarios, SessionRegistry registro, EmailService email,
      @Value("${app.conta.verificacao-aparelho:true}") boolean verificarAparelho,
      @Value("${server.servlet.session.cookie.secure:false}") boolean cookieSeguro) {
    this.eventos = eventos;
    this.usuarios = usuarios;
    this.registro = registro;
    this.email = email;
    this.verificarAparelho = verificarAparelho;
    this.cookieSeguro = cookieSeguro;
  }

  /**
   * Depois da senha certa. Aparelho já confirmado (cookie {@value #COOKIE} conhecido) ou primeiro login da conta: entra
   * e fica registrado. Cliente em aparelho novo: devolve {@code true} e a sessão fica pendente até o código do e-mail
   * ({@code VerificacaoAparelhoService}). Equipe em aparelho novo entra (o painel tem o próprio código) e recebe o aviso.
   * Falha ao conferir: pede o código (na dúvida, não libera).
   */
  @Transactional
  public boolean registrarLogin(String emailConta, HttpServletRequest request, HttpServletResponse response) {
    var usuario = usuarios.findByEmail(emailConta).orElse(null);
    if (usuario == null) return false;
    try {
      String aparelhoHash = lerAparelho(request);
      boolean jaEntrou = eventos.existsByUsuarioIdAndTipoIn(usuario.getId(), LOGINS);
      boolean conhecido = aparelhoHash != null
          && eventos.existsByUsuarioIdAndTipoInAndAparelhoHash(usuario.getId(), LOGINS, aparelhoHash);
      if (jaEntrou && !conhecido && verificarAparelho && usuario.getRole() == Usuario.Role.CLIENTE) return true;
      boolean novo = jaEntrou && !conhecido;
      var evento = concluir(usuario, novo ? ContaEvento.Tipo.LOGIN_NOVO_APARELHO : ContaEvento.Tipo.LOGIN, request, response);
      if (novo) email.enviarNovoAcesso(usuario, evento.dispositivo, evento.ip, evento.criadoEm);
      return false;
    } catch (RuntimeException falha) {
      log.warn("Não foi possível conferir o aparelho no login: {}", falha.getClass().getSimpleName());
      return usuario.getRole() == Usuario.Role.CLIENTE && verificarAparelho;
    }
  }

  /** Código certo em aparelho novo: registra a entrada e guarda o aparelho como confirmado. */
  @Transactional
  public void aparelhoConfirmado(Usuario usuario, HttpServletRequest request, HttpServletResponse response) {
    concluir(usuario, ContaEvento.Tipo.LOGIN_NOVO_APARELHO, request, response);
  }

  @Transactional
  public void codigoErrado(Usuario usuario, HttpServletRequest request) {
    salvar(usuario.getId(), ContaEvento.Tipo.CODIGO_ERRADO, request, null);
  }

  @Transactional
  public void emailAlterado(Usuario usuario, HttpServletRequest request) {
    salvar(usuario.getId(), ContaEvento.Tipo.EMAIL_ALTERADO, request, null);
  }

  /** Registra a entrada com a sessão atual e o aparelho (cria o cookie se o navegador ainda não tem). */
  private ContaEvento concluir(Usuario usuario, ContaEvento.Tipo tipo, HttpServletRequest request, HttpServletResponse response) {
    String aparelhoHash = lerAparelho(request);
    if (aparelhoHash == null) aparelhoHash = criarAparelho(response);
    var sessao = request.getSession(false);
    var evento = novo(usuario.getId(), tipo, request, sessao == null ? null : hash(sessao.getId()));
    evento.aparelhoHash = aparelhoHash;
    return eventos.save(evento);
  }

  private static String lerAparelho(HttpServletRequest request) {
    if (request.getCookies() == null) return null;
    for (var c : request.getCookies())
      if (COOKIE.equals(c.getName()) && c.getValue() != null && c.getValue().matches("[A-Za-z0-9_-]{43}")) return hash(c.getValue());
    return null;
  }

  private String criarAparelho(HttpServletResponse response) {
    byte[] bytes = new byte[32];
    ALEATORIO.nextBytes(bytes);
    String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    response.addHeader("Set-Cookie", ResponseCookie.from(COOKIE, valor).httpOnly(true).secure(cookieSeguro)
        .sameSite("Lax").path("/").maxAge(Duration.ofDays(365)).build().toString());
    return hash(valor);
  }

  @Transactional
  public void registrarSenhaAlterada(Usuario usuario, HttpServletRequest request) {
    var sessao = request.getSession(false);
    salvar(usuario.getId(), ContaEvento.Tipo.SENHA_ALTERADA, request, sessao == null ? null : hash(sessao.getId()));
  }

  @Transactional(readOnly = true)
  public Painel painel(String emailConta, String sessaoAtualId) {
    var usuario = conta(emailConta);
    var sessoes = sessoesDe(emailConta).stream().map(info -> {
      String h = hash(info.getSessionId());
      var login = eventos.findFirstByUsuarioIdAndSessaoHashAndTipoInOrderByCriadoEmDesc(usuario.getId(), h, LOGINS).orElse(null);
      return new Sessao(h.substring(0, 16), login == null ? "Aparelho não identificado" : login.dispositivo,
          login == null ? null : login.ip, login == null ? null : login.criadoEm,
          LocalDateTime.ofInstant(info.getLastRequest().toInstant(), ZoneId.systemDefault()),
          info.getSessionId().equals(sessaoAtualId));
    }).sorted(Comparator.comparing(Sessao::atual).reversed().thenComparing(Sessao::ultimoUso, Comparator.reverseOrder())).toList();
    var atividade = eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(usuario.getId()).stream()
        .map(e -> new Evento(e.tipo.name(), descricao(e.tipo), e.dispositivo, e.ip, e.criadoEm)).toList();
    return new Painel(sessoes, atividade);
  }

  /** Encerra uma sessão da própria conta, nunca a atual (para sair desta, use "Sair"). */
  @Transactional
  public void encerrar(String emailConta, String sessaoAtualId, String id, HttpServletRequest request) {
    var usuario = conta(emailConta);
    var alvo = sessoesDe(emailConta).stream()
        .filter(info -> !info.getSessionId().equals(sessaoAtualId) && hash(info.getSessionId()).startsWith(id) && id.length() == 16)
        .findFirst().orElseThrow(() -> new IllegalArgumentException("Sessão não encontrada."));
    alvo.expireNow();
    salvar(usuario.getId(), ContaEvento.Tipo.SESSAO_ENCERRADA, request, null);
  }

  /** Encerra todas as outras sessões da conta; devolve quantas. */
  @Transactional
  public int encerrarOutras(String emailConta, String sessaoAtualId, HttpServletRequest request) {
    var usuario = conta(emailConta);
    var outras = sessoesDe(emailConta).stream().filter(info -> !info.getSessionId().equals(sessaoAtualId)).toList();
    outras.forEach(SessionInformation::expireNow);
    if (!outras.isEmpty()) salvar(usuario.getId(), ContaEvento.Tipo.OUTRAS_SESSOES_ENCERRADAS, request, null);
    return outras.size();
  }

  /** Guarda 12 meses de atividade. */
  @Scheduled(fixedDelay = 24 * 60 * 60_000L, initialDelay = 600_000)
  @Transactional
  public void apagarAntigos() {
    eventos.apagarAntesDe(LocalDateTime.now().minusMonths(12));
  }

  static String descricao(ContaEvento.Tipo tipo) {
    return switch (tipo) {
      case LOGIN -> "Entrada na conta";
      case LOGIN_NOVO_APARELHO -> "Entrada por um aparelho novo";
      case SENHA_ALTERADA -> "Senha alterada";
      case SESSAO_ENCERRADA -> "Sessão encerrada em outro aparelho";
      case OUTRAS_SESSOES_ENCERRADAS -> "Outras sessões encerradas";
      case CODIGO_ERRADO -> "Código de acesso incorreto";
      case EMAIL_ALTERADO -> "E-mail da conta alterado";
    };
  }

  private ContaEvento salvar(Long usuarioId, ContaEvento.Tipo tipo, HttpServletRequest request, String sessaoHash) {
    return eventos.save(novo(usuarioId, tipo, request, sessaoHash));
  }

  private static ContaEvento novo(Long usuarioId, ContaEvento.Tipo tipo, HttpServletRequest request, String sessaoHash) {
    var e = new ContaEvento();
    e.usuarioId = usuarioId;
    e.tipo = tipo;
    e.dispositivo = Dispositivo.rotulo(request.getHeader("User-Agent"));
    e.ip = Dispositivo.ipCortado(request.getRemoteAddr());
    e.sessaoHash = sessaoHash;
    return e;
  }

  private Usuario conta(String emailConta) {
    return usuarios.findByEmail(emailConta).orElseThrow(() -> new IllegalArgumentException("Conta não encontrada."));
  }

  private List<SessionInformation> sessoesDe(String emailConta) {
    return registro.getAllPrincipals().stream()
        .filter(p -> p instanceof UserDetails d && emailConta.equals(d.getUsername()))
        .flatMap(p -> registro.getAllSessions(p, false).stream()).toList();
  }

  static String hash(String valor) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException impossivel) {
      throw new IllegalStateException(impossivel);
    }
  }
}
