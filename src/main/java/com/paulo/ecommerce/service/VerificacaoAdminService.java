package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.service.email.EmailEnvio;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Verificação em duas etapas do admin: depois da senha, um código de 6 dígitos vai para o e-mail da
 * pessoa. O código fica só na sessão de quem entrou (como hash com sal), vale 10 minutos e aceita 5
 * tentativas; um novo só sai depois de 1 minuto, até 5 por sessão. Sair da conta apaga tudo.
 */
@Service
public class VerificacaoAdminService {
  private static final Logger log = LoggerFactory.getLogger(VerificacaoAdminService.class);
  private static final SecureRandom RANDOM = new SecureRandom();
  static final int MINUTOS = 10, TENTATIVAS = 5, ENVIOS = 5;
  static final Duration INTERVALO = Duration.ofSeconds(60);
  private static final String OK = "admin2fa.ok", HASH = "admin2fa.hash", SAL = "admin2fa.sal", EXPIRA = "admin2fa.expira",
      ERROS = "admin2fa.erros", ENVIADO = "admin2fa.enviado", QUANTOS = "admin2fa.envios", LOCAL = "admin2fa.local";
  public static final String DESTINO = "admin2fa.destino";

  /** Resultado de um pedido de código; {@code codigoLocal} só aparece na demonstração local sem e-mail. */
  public record Envio(boolean enviado, String aviso, String codigoLocal) {}

  private final EmailEquipe emails;
  private final EmailEnvio envio;
  private final RecuperacaoSenhaService recuperacao;
  private final boolean ativa;

  public VerificacaoAdminService(EmailEquipe emails, EmailEnvio envio, RecuperacaoSenhaService recuperacao,
      @Value("${app.admin.verificacao-duas-etapas:true}") boolean ativa) {
    this.emails = emails;
    this.envio = envio;
    this.recuperacao = recuperacao;
    this.ativa = ativa;
  }

  public boolean ativa() {
    return ativa;
  }

  public boolean verificada(HttpSession sessao, String usuario) {
    return !ativa || (sessao != null && usuario != null && usuario.equalsIgnoreCase((String) sessao.getAttribute(OK)));
  }

  /** Manda um código se não houver um valendo; com {@code outro}, manda um novo (respeitando o intervalo). */
  public Envio enviar(HttpSession sessao, Usuario usuario, boolean outro) {
    Instant agora = Instant.now();
    Instant expira = (Instant) sessao.getAttribute(EXPIRA);
    Instant enviado = (Instant) sessao.getAttribute(ENVIADO);
    int envios = sessao.getAttribute(QUANTOS) instanceof Integer n ? n : 0;
    boolean valendo = expira != null && agora.isBefore(expira) && sessao.getAttribute(HASH) != null;
    if (valendo && !outro) return new Envio(false, null, (String) sessao.getAttribute(LOCAL));
    if (enviado != null && agora.isBefore(enviado.plus(INTERVALO)))
      return new Envio(false, "Aguarde um minuto para pedir outro código.", null);
    if (envios >= ENVIOS)
      return new Envio(false, "Muitos códigos pedidos. Saia e entre de novo na conta.", null);
    String codigo = String.format("%06d", RANDOM.nextInt(1_000_000));
    byte[] sal = new byte[16];
    RANDOM.nextBytes(sal);
    sessao.setAttribute(SAL, HexFormat.of().formatHex(sal));
    sessao.setAttribute(HASH, hash(sessao, codigo));
    sessao.setAttribute(EXPIRA, agora.plus(Duration.ofMinutes(MINUTOS)));
    sessao.setAttribute(ENVIADO, agora);
    sessao.setAttribute(QUANTOS, envios + 1);
    sessao.setAttribute(ERROS, 0);
    emails.enviarCodigo(usuario, codigo, MINUTOS);
    log.info("Código de acesso ao painel enviado para o usuário {}", usuario.getId());
    // Demonstração local sem servidor de e-mail: o código aparece na tela enquanto valer.
    boolean semEmail = !envio.habilitado() && recuperacao.demonstracaoLocal();
    if (semEmail) sessao.setAttribute(LOCAL, codigo); else sessao.removeAttribute(LOCAL);
    return new Envio(true, null, semEmail ? codigo : null);
  }

  /** Confere o código; certo, a sessão fica verificada para esta pessoa. Errado, explica o que fazer. */
  public void conferir(HttpSession sessao, String usuario, String codigo) {
    Instant expira = (Instant) sessao.getAttribute(EXPIRA);
    String esperado = (String) sessao.getAttribute(HASH);
    if (esperado == null || expira == null || Instant.now().isAfter(expira)) {
      limparCodigo(sessao);
      throw new IllegalArgumentException("O código expirou. Peça um novo.");
    }
    String limpo = codigo == null ? "" : codigo.replaceAll("\\D", "");
    boolean certo = limpo.length() == 6 && MessageDigest.isEqual(
        esperado.getBytes(StandardCharsets.US_ASCII), hash(sessao, limpo).getBytes(StandardCharsets.US_ASCII));
    if (!certo) {
      int erros = (sessao.getAttribute(ERROS) instanceof Integer n ? n : 0) + 1;
      sessao.setAttribute(ERROS, erros);
      log.warn("Código de acesso ao painel incorreto ({} de {})", erros, TENTATIVAS);
      if (erros >= TENTATIVAS) {
        limparCodigo(sessao);
        throw new IllegalArgumentException("Código incorreto muitas vezes. Peça um novo código.");
      }
      throw new IllegalArgumentException("Código incorreto. Restam " + (TENTATIVAS - erros) + " tentativas.");
    }
    limparCodigo(sessao);
    sessao.removeAttribute(QUANTOS);
    sessao.setAttribute(OK, usuario);
  }

  private static void limparCodigo(HttpSession sessao) {
    sessao.removeAttribute(HASH);
    sessao.removeAttribute(SAL);
    sessao.removeAttribute(EXPIRA);
    sessao.removeAttribute(ERROS);
    sessao.removeAttribute(LOCAL);
  }

  private static String hash(HttpSession sessao, String codigo) {
    try {
      var sha = MessageDigest.getInstance("SHA-256");
      sha.update(((String) sessao.getAttribute(SAL)).getBytes(StandardCharsets.US_ASCII));
      return HexFormat.of().formatHex(sha.digest(codigo.getBytes(StandardCharsets.US_ASCII)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
