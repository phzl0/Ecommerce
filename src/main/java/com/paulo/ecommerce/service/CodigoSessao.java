package com.paulo.ecommerce.service;

import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.function.Consumer;

/**
 * Código de 6 dígitos guardado só na sessão de quem entrou (hash com sal): vale 10 minutos, aceita 5 tentativas,
 * um novo só sai depois de 1 minuto, até 5 por sessão. Usado pelo código do admin e pelo do cliente em aparelho novo;
 * cada um com seu prefixo de atributos, para um não valer pelo outro.
 */
public final class CodigoSessao {
  private static final SecureRandom RANDOM = new SecureRandom();
  public static final int MINUTOS = 10, TENTATIVAS = 5, ENVIOS = 5;
  static final Duration INTERVALO = Duration.ofSeconds(60);

  /** Resultado de um pedido de código; {@code codigoLocal} só aparece na demonstração local sem e-mail. */
  public record Envio(boolean enviado, String aviso, String codigoLocal) {}

  private final String hash, sal, expira, erros, enviado, quantos, local;

  public CodigoSessao(String prefixo) {
    hash = prefixo + ".hash"; sal = prefixo + ".sal"; expira = prefixo + ".expira"; erros = prefixo + ".erros";
    enviado = prefixo + ".enviado"; quantos = prefixo + ".envios"; local = prefixo + ".local";
  }

  /** Cria um código se não houver um valendo (ou outro, com {@code outro}) e entrega a {@code mandar}. */
  public Envio enviar(HttpSession sessao, boolean outro, boolean mostrarNaTela, Consumer<String> mandar) {
    Instant agora = Instant.now();
    Instant expiraEm = (Instant) sessao.getAttribute(expira);
    Instant enviadoEm = (Instant) sessao.getAttribute(enviado);
    int envios = sessao.getAttribute(quantos) instanceof Integer n ? n : 0;
    boolean valendo = expiraEm != null && agora.isBefore(expiraEm) && sessao.getAttribute(hash) != null;
    if (valendo && !outro) return new Envio(false, null, (String) sessao.getAttribute(local));
    if (enviadoEm != null && agora.isBefore(enviadoEm.plus(INTERVALO)))
      return new Envio(false, "Aguarde um minuto para pedir outro código.", null);
    if (envios >= ENVIOS)
      return new Envio(false, "Muitos códigos pedidos. Saia e entre de novo na conta.", null);
    String codigo = String.format("%06d", RANDOM.nextInt(1_000_000));
    byte[] bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    sessao.setAttribute(sal, HexFormat.of().formatHex(bytes));
    sessao.setAttribute(hash, resumo(sessao, codigo));
    sessao.setAttribute(expira, agora.plus(Duration.ofMinutes(MINUTOS)));
    sessao.setAttribute(enviado, agora);
    sessao.setAttribute(quantos, envios + 1);
    sessao.setAttribute(erros, 0);
    mandar.accept(codigo);
    if (mostrarNaTela) sessao.setAttribute(local, codigo); else sessao.removeAttribute(local);
    return new Envio(true, null, mostrarNaTela ? codigo : null);
  }

  /** Confere o código; certo, limpa tudo. Errado, explica o que fazer (e apaga o código depois de 5 erros). */
  public void conferir(HttpSession sessao, String codigo) {
    Instant expiraEm = (Instant) sessao.getAttribute(expira);
    String esperado = (String) sessao.getAttribute(hash);
    if (esperado == null || expiraEm == null || Instant.now().isAfter(expiraEm)) {
      limpar(sessao);
      throw new IllegalArgumentException("O código expirou. Peça um novo.");
    }
    String limpo = codigo == null ? "" : codigo.replaceAll("\\D", "");
    boolean certo = limpo.length() == 6 && MessageDigest.isEqual(
        esperado.getBytes(StandardCharsets.US_ASCII), resumo(sessao, limpo).getBytes(StandardCharsets.US_ASCII));
    if (!certo) {
      int quantosErros = (sessao.getAttribute(erros) instanceof Integer n ? n : 0) + 1;
      sessao.setAttribute(erros, quantosErros);
      if (quantosErros >= TENTATIVAS) {
        limpar(sessao);
        throw new IllegalArgumentException("Código incorreto muitas vezes. Peça um novo código.");
      }
      throw new IllegalArgumentException("Código incorreto. Restam " + (TENTATIVAS - quantosErros) + " tentativas.");
    }
    limpar(sessao);
    sessao.removeAttribute(quantos);
  }

  private void limpar(HttpSession sessao) {
    sessao.removeAttribute(hash);
    sessao.removeAttribute(sal);
    sessao.removeAttribute(expira);
    sessao.removeAttribute(erros);
    sessao.removeAttribute(local);
  }

  private String resumo(HttpSession sessao, String codigo) {
    try {
      var sha = MessageDigest.getInstance("SHA-256");
      sha.update(((String) sessao.getAttribute(sal)).getBytes(StandardCharsets.US_ASCII));
      return HexFormat.of().formatHex(sha.digest(codigo.getBytes(StandardCharsets.US_ASCII)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
