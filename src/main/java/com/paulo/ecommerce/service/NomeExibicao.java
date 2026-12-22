package com.paulo.ecommerce.service;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Valida o nome de exibição do perfil público. Recusa palavrão, ofensa e nome que imite a loja.
 *
 * <p>Antes de comparar, o nome é normalizado: sem acento, números e símbolos trocados pelas letras
 * que imitam ("p0rr4" vira "porra"), letras repetidas juntadas ("merdaaa") e sem separadores
 * ("f.o.d.a"). Palavras curtas e comuns em nomes de verdade só contam quando aparecem sozinhas,
 * para não barrar nomes como "Cunha" ou "Picasso". Nenhuma lista pega tudo: o admin ainda pode
 * remover um nome na ficha do cliente.
 */
public final class NomeExibicao {
  public static final int MINIMO = 3;
  public static final int MAXIMO = 24;

  private static final Pattern PERMITIDO = Pattern.compile("^[\\p{L}\\p{N}](?:[\\p{L}\\p{N}._-]| (?! ))*$");

  /** Contam em qualquer parte do nome, mesmo grudadas em outras letras. */
  private static final List<String> RAIZES = List.of(
      "porra", "caralh", "buceta", "boceta", "putinha", "putaria", "merda", "foder", "fodase", "fodido",
      "foda", "cacete", "piroca", "cuzao", "cusao", "arrombad", "babaca", "otario", "vagabund", "vadia",
      "prostitut", "corno", "bosta", "punheta", "siririca", "xoxota", "xereca", "chereca", "retardad", "nazis",
      "hitler", "estupr", "pedofil", "traveco", "sapatao", "boiola", "desgraca", "filhodaputa", "fdp",
      "fuck", "shit", "bitch", "cunt", "nigg", "fagg", "whore", "slut", "pussy", "asshole", "rapist", "penis",
      "vagina");

  /** Só contam como palavra inteira (curtas demais ou parte de nomes comuns). */
  private static final List<String> PALAVRAS = List.of(
      "cu", "pau", "rola", "pica", "bicha", "piranha", "puta", "puto", "viado", "fdp", "vsf", "tnc", "pqp", "krl",
      "crl", "dick", "ass", "cock", "rape", "sex", "sexo", "anal", "anus");

  /** Ninguém pode se passar pela loja ou pela equipe. */
  private static final List<String> RESERVADAS = List.of(
      "admin", "administrador", "moderador", "suporte", "atendimento", "oficial", "levelcommerce", "staff",
      "equipe", "sistema");

  private static final List<String> RAIZES_N = RAIZES.stream().map(NomeExibicao::normalizar).toList();
  private static final List<String> PALAVRAS_N = PALAVRAS.stream().map(NomeExibicao::normalizar).toList();
  private static final List<String> RESERVADAS_N = RESERVADAS.stream().map(NomeExibicao::normalizar).toList();

  private NomeExibicao() {}

  /** Nome limpo (espaços normalizados) ou null para apagar. Lança {@link IllegalArgumentException} com o motivo. */
  public static String validar(String nome) {
    if (nome == null) return null;
    String limpo = nome.strip().replaceAll("\\s+", " ");
    if (limpo.isEmpty()) return null;
    if (limpo.length() < MINIMO || limpo.length() > MAXIMO)
      throw new IllegalArgumentException("O nome de exibição precisa ter de " + MINIMO + " a " + MAXIMO + " caracteres.");
    if (!PERMITIDO.matcher(limpo).matches())
      throw new IllegalArgumentException("Use letras, números, espaço, ponto, hífen ou sublinhado, começando por letra ou número.");
    if (limpo.codePoints().filter(Character::isLetter).count() < 2)
      throw new IllegalArgumentException("O nome de exibição precisa ter pelo menos duas letras.");
    if (improprio(limpo))
      throw new IllegalArgumentException("Esse nome não pode ser usado. Escolha outro, sem palavrões, ofensas ou nomes da loja.");
    return limpo;
  }

  /** Comentário público com palavrão ou ofensa? Confere palavra por palavra (sem a lista de nomes da loja, que
   *  barraria frases normais como "o atendimento foi ótimo"). */
  public static boolean comentarioImproprio(String texto) {
    if (texto == null) return false;
    for (String palavra : semAcento(texto).split("[^\\p{L}\\p{N}@$!|]+")) {
      if (palavra.isEmpty()) continue;
      String n = normalizar(palavra);
      if (PALAVRAS_N.contains(n)) return true;
      for (String r : RAIZES_N) if (n.contains(r)) return true;
    }
    return false;
  }

  /** Nome que outros clientes veem: o nome de exibição ou o primeiro nome com a inicial do último (nunca e-mail). */
  public static String publico(String nomeExibicao, String nome) {
    if (nomeExibicao != null && !nomeExibicao.isBlank()) return nomeExibicao;
    String[] partes = nome == null ? new String[0] : nome.strip().split("\\s+");
    if (partes.length == 0 || partes[0].isEmpty()) return "Jogador";
    return partes.length > 1 ? partes[0] + " " + partes[partes.length - 1].charAt(0) + "." : partes[0];
  }

  static boolean improprio(String nome) {
    String junto = normalizar(nome);
    for (String r : RAIZES_N) if (junto.contains(r)) return true;
    for (String r : RESERVADAS_N) if (junto.contains(r)) return true;
    if (junto.startsWith("level") || junto.startsWith("lvl")) return true;
    if (PALAVRAS_N.contains(junto)) return true; // "c u", "p.q.p"
    for (String palavra : semAcento(nome).split("[^\\p{L}\\p{N}@$!|]+"))
      if (!palavra.isEmpty() && PALAVRAS_N.contains(normalizar(palavra))) return true;
    return false;
  }

  /** Minúsculas, sem acento, imitações trocadas, só letras e sem letras repetidas. */
  static String normalizar(String s) {
    return trocarImitacoes(semAcento(s)).replaceAll("[^a-z]", "").replaceAll("(.)\\1+", "$1");
  }

  private static String semAcento(String s) {
    return Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
  }

  private static String trocarImitacoes(String s) {
    var saida = new StringBuilder(s.length());
    for (char c : s.toCharArray()) {
      saida.append(switch (c) {
        case '0' -> 'o';
        case '1', '!', '|' -> 'i';
        case '3' -> 'e';
        case '4', '@' -> 'a';
        case '5', '$' -> 's';
        case '7' -> 't';
        case '8' -> 'b';
        case '9' -> 'g';
        case 'k' -> 'c';
        case 'y' -> 'i';
        case 'w' -> 'u';
        default -> c;
      });
    }
    return saida.toString();
  }
}
