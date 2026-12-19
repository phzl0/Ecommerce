package com.paulo.ecommerce.service;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nomes diferentes para o mesmo tipo de produto ("fone" e "headphone"). Para ensinar um nome novo à
 * busca, acrescente-o ao grupo, em minúsculas e sem acento. Expressões com espaço também valem.
 */
final class SinonimosBusca {
  private static final List<List<String>> GRUPOS = List.of(
      List.of("fone", "headphone", "headset", "earphone", "earbud", "fone de ouvido", "fones de ouvido"),
      List.of("speaker", "alto-falante", "caixa de som", "caixas de som", "caixinha de som"),
      List.of("relogio", "smartwatch", "relogio inteligente"),
      List.of("notebook", "laptop", "computador portatil"),
      List.of("celular", "smartphone", "telefone"),
      List.of("lampada", "luminaria", "abajur"),
      List.of("camiseta", "camisa"),
      List.of("mochila", "backpack"),
      List.of("patinete", "scooter"),
      List.of("garrafa", "squeeze"),
      List.of("termica", "termico", "thermal"),
      List.of("controle", "joystick", "gamepad"),
      List.of("mousepad", "mouse pad"),
      List.of("wireless", "sem fio"),
      List.of("codigo", "gift card", "giftcard", "cartao presente"));

  private static final Set<String> LIGACAO = Set.of("de", "da", "do", "das", "dos", "para", "com", "e", "em");
  private static final Map<String, List<String>> PALAVRAS = new HashMap<>();
  private static final Map<String, String> EXPRESSOES = new HashMap<>();

  static {
    for (var grupo : GRUPOS) {
      var simples = grupo.stream().filter(p -> !p.contains(" ")).toList();
      for (String nome : grupo)
        if (nome.contains(" ")) EXPRESSOES.put(nome, simples.get(0));
        else PALAVRAS.put(nome, simples);
    }
  }

  private SinonimosBusca() {}

  /** Troca expressões por uma palavra do grupo e tira as palavras de ligação. Recebe o texto já normalizado. */
  static List<String> termos(String normalizado) {
    String texto = " " + normalizado + " ";
    for (String expressao : EXPRESSOES.keySet().stream().sorted((a, b) -> b.length() - a.length()).toList())
      texto = texto.replace(" " + expressao + " ", " " + EXPRESSOES.get(expressao) + " ");
    var todos = Arrays.stream(texto.strip().split(" ")).filter(p -> !p.isEmpty()).distinct().toList();
    var uteis = todos.stream().filter(p -> !LIGACAO.contains(p)).toList();
    return uteis.isEmpty() ? todos : uteis;
  }

  /** Outros nomes do termo, sem o próprio; aceita o plural simples ("fones"). */
  static Set<String> de(String termo) {
    var nomes = new LinkedHashSet<String>();
    String singular = termo.length() > 3 && termo.endsWith("s") ? termo.substring(0, termo.length() - 1) : termo;
    nomes.add(singular);
    nomes.addAll(PALAVRAS.getOrDefault(singular, List.of()));
    nomes.remove(termo);
    return nomes;
  }
}
