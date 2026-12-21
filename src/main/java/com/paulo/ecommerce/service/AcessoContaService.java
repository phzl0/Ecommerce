package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ContaEvento;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ContaEventoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

  public record Sessao(String id, String dispositivo, String ip, LocalDateTime desde, LocalDateTime ultimoUso, boolean atual) {}
  public record Evento(String tipo, String descricao, String dispositivo, String ip, LocalDateTime quando) {}
  public record Painel(List<Sessao> sessoes, List<Evento> atividade) {}

  private final ContaEventoRepository eventos;
  private final UsuarioRepository usuarios;
  private final SessionRegistry registro;
  private final EmailService email;

  public AcessoContaService(ContaEventoRepository eventos, UsuarioRepository usuarios, SessionRegistry registro, EmailService email) {
    this.eventos = eventos;
    this.usuarios = usuarios;
    this.registro = registro;
    this.email = email;
  }

  /** Depois do login (nunca impede o login: falha só vai para o log). Avisa por e-mail se o aparelho é novo. */
  @Transactional
  public void registrarLogin(String emailConta, HttpServletRequest request) {
    try {
      var usuario = usuarios.findByEmail(emailConta).orElse(null);
      if (usuario == null) return;
      String aparelho = Dispositivo.rotulo(request.getHeader("User-Agent"));
      boolean jaEntrou = eventos.existsByUsuarioIdAndTipoIn(usuario.getId(), LOGINS);
      boolean novo = jaEntrou && !eventos.existsByUsuarioIdAndTipoInAndDispositivo(usuario.getId(), LOGINS, aparelho);
      var sessao = request.getSession(false);
      var evento = salvar(usuario.getId(), novo ? ContaEvento.Tipo.LOGIN_NOVO_APARELHO : ContaEvento.Tipo.LOGIN, request,
          sessao == null ? null : hash(sessao.getId()));
      if (novo) email.enviarNovoAcesso(usuario, aparelho, evento.ip, evento.criadoEm);
    } catch (RuntimeException falha) {
      log.warn("Não foi possível registrar o login: {}", falha.getClass().getSimpleName());
    }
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
    };
  }

  private ContaEvento salvar(Long usuarioId, ContaEvento.Tipo tipo, HttpServletRequest request, String sessaoHash) {
    var e = new ContaEvento();
    e.usuarioId = usuarioId;
    e.tipo = tipo;
    e.dispositivo = Dispositivo.rotulo(request.getHeader("User-Agent"));
    e.ip = Dispositivo.ipCortado(request.getRemoteAddr());
    e.sessaoHash = sessaoHash;
    return eventos.save(e);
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
