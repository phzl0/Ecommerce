package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.PasseNivelResponse;
import com.paulo.ecommerce.model.PasseRecompensaNivel;
import com.paulo.ecommerce.model.RecompensaOpcao;
import com.paulo.ecommerce.repository.RecompensaOpcaoRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Monta os níveis da trilha do passe (extraído do PasseService, sem mudar o resultado). As opções de
 * produto de todos os níveis vêm numa consulta só, em vez de uma por nível.
 */
@Component
class TrilhaPasse {
  private final RecompensaOpcaoRepository opcoes;

  TrilhaPasse(RecompensaOpcaoRepository opcoes) {
    this.opcoes = opcoes;
  }

  List<PasseNivelResponse> niveis(List<PasseRecompensaNivel> recompensas, com.paulo.ecommerce.model.CurvaXp curva, int xpTotal,
      boolean premiumAtivo, Set<Long> resgatadas) {
    if (recompensas.isEmpty()) return List.of();
    Map<Long, List<RecompensaOpcao>> porRecompensa = opcoes
        .findByRecompensaIdInOrderByIdAsc(recompensas.stream().map(PasseRecompensaNivel::getId).toList()).stream()
        .collect(Collectors.groupingBy(o -> o.recompensa.getId()));
    return recompensas.stream()
        .map(r -> nivel(r, curva, xpTotal, premiumAtivo, resgatadas, porRecompensa.getOrDefault(r.getId(), List.of())))
        .toList();
  }

  private static PasseNivelResponse nivel(PasseRecompensaNivel recompensa, com.paulo.ecommerce.model.CurvaXp curva, int xpTotal,
      boolean premiumAtivo, Set<Long> resgatadas, List<RecompensaOpcao> escolhas) {
    int xpNecessario = curva.necessario(recompensa.getNivel());
    int xpBaseNivel = curva.necessario(recompensa.getNivel() - 1);
    int passo = Math.max(1, xpNecessario - xpBaseNivel);
    int percentual = Math.max(0, Math.min(100, (int) Math.round((xpTotal - xpBaseNivel) * 100.0 / passo)));
    boolean desbloqueado = xpTotal >= xpNecessario;
    boolean resgatado = resgatadas.contains(recompensa.getId());
    boolean premium = recompensa.isPremium();
    return new PasseNivelResponse(recompensa.getId(), premium, recompensa.getNivel(), xpNecessario,
        recompensa.getTitulo(), recompensa.getDescricao(), recompensa.getTipoDigital(),
        resgatado ? recompensa.getCodigo() : null, desbloqueado, resgatado,
        desbloqueado && !resgatado && (!premium || premiumAtivo), percentual,
        escolhas.stream()
            .map(o -> new PasseNivelResponse.Opcao(o.produto.getId(), o.produto.nomeCompra(), o.produto.getEstoque() > 0,
                o.produto.getImagemUrl(), o.produto.visualizador()))
            .toList(),
        categoria(recompensa.getTipoDigital()), destaque(recompensa, escolhas),
        // A foto do cartão acompanha a opção do visualizador 3D, quando houver; senão, a primeira com foto.
        java.util.stream.Stream.concat(escolhas.stream().filter(o -> o.produto.isVisualizavel()), escolhas.stream())
            .map(o -> o.produto.getImagemUrl()).filter(u -> u != null && !u.isBlank()).findFirst().orElse(null),
        escolhas.stream().map(o -> o.produto.visualizador()).filter(m -> !m.isEmpty()).findFirst().orElse(java.util.Map.of()),
        etiqueta(recompensa, escolhas));
  }

  static String categoria(String tipo) {
    if (tipo == null) return "digital";
    return switch (tipo) {
      case "Fisico" -> "fisico";
      case "Cupom" -> "cupom";
      case "Tema", "Avatar", "Badge" -> "visual";
      default -> "digital";
    };
  }

  /**
   * Destaque na vitrine do passe. Por enquanto vem do tipo (exemplo de demonstração): prêmio físico é o
   * maior, depois cupom e conteúdo digital, depois itens visuais. O admin passa a escolher na etapa 7.
   */
  static final java.util.List<String> DESTAQUES = java.util.List.of("lendario", "epico", "raro", "comum");

  /** Produto digital entre as opções do prêmio com raridade escolhida no admin (o primeiro). */
  private static com.paulo.ecommerce.model.Produto digitalComRaridade(PasseRecompensaNivel recompensa, List<RecompensaOpcao> escolhas) {
    if ("fisico".equals(categoria(recompensa.getTipoDigital()))) return null;
    return escolhas.stream().map(o -> o.produto)
        .filter(p -> p.getTipo() == com.paulo.ecommerce.model.Produto.Tipo.DIGITAL && p.getRaridade() != null)
        .findFirst().orElse(null);
  }

  /** Prêmio digital ligado a um produto digital com raridade: vale a do produto; senão, a do prêmio. */
  public static String destaque(PasseRecompensaNivel recompensa, List<RecompensaOpcao> escolhas) {
    var produto = digitalComRaridade(recompensa, escolhas);
    return produto != null && DESTAQUES.contains(produto.getRaridade()) ? produto.getRaridade() : destaque(recompensa);
  }

  /** Etiqueta de raridade em cima do card: sempre nos físicos; nos digitais, só se o admin marcou no produto. */
  public static boolean etiqueta(PasseRecompensaNivel recompensa, List<RecompensaOpcao> escolhas) {
    if ("fisico".equals(categoria(recompensa.getTipoDigital()))) return true;
    var produto = digitalComRaridade(recompensa, escolhas);
    return produto != null && produto.isRaridadeEtiqueta();
  }

  /** O destaque escolhido no admin vale; sem escolha, o automático pelo tipo do prêmio. */
  public static String destaque(com.paulo.ecommerce.model.PasseRecompensaNivel recompensa) {
    String escolhido = recompensa.getDestaque();
    return escolhido != null && DESTAQUES.contains(escolhido) ? escolhido : destaque(recompensa.getTipoDigital());
  }

  /** Nome do destaque automático de um tipo, para o admin. */
  public static String nomeDestaque(String tipo) {
    return switch (destaque(tipo)) {
      case "lendario" -> "Lendário";
      case "epico" -> "Épico";
      case "raro" -> "Raro";
      default -> "Comum";
    };
  }

  static String destaque(String tipo) {
    return switch (categoria(tipo)) {
      case "fisico" -> "lendario";
      case "cupom", "digital" -> "epico";
      default -> "Badge".equals(tipo) ? "comum" : "raro";
    };
  }
}
