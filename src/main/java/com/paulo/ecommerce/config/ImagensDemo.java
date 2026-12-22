package com.paulo.ecommerce.config;

import com.paulo.ecommerce.repository.ProdutoRepository;
import java.util.Map;
import java.util.Set;

/**
 * Ilustrações de exemplo (SVG em {@code static/app/demo}) dos produtos de demonstração. Só roda com
 * {@code DEMO_DATA_ENABLED}. Troca apenas imagens que ainda são as de exemplo antigas (fotos do Unsplash e as
 * artes verdes do passe): foto enviada pelo admin nunca é substituída.
 */
public final class ImagensDemo {
  static final String PASTA = "/app/demo/";
  static final Map<String, String> POR_SKU = Map.ofEntries(
      Map.entry("LEVEL-X14", "produto-notebook.svg"),
      Map.entry("VISION-34", "produto-monitor.svg"),
      Map.entry("SENSE-HUB", "produto-hub.svg"),
      Map.entry("AURA-SMART", "produto-lampada.svg"),
      Map.entry("PULSE-ANC", "produto-headphone.svg"),
      Map.entry("FLOW-MINI", "produto-speaker.svg"),
      Map.entry("VOLT-STREET", "produto-patinete.svg"),
      Map.entry("COMMUTE-PACK", "produto-mochila.svg"),
      Map.entry("CORE-FIT", "produto-smartwatch.svg"),
      Map.entry("THERMAL-ELITE", "produto-garrafa.svg"),
      Map.entry("DEMO-CAMISA-M", "produto-camiseta.svg"),
      Map.entry("DEMO-MOCHILA", "produto-mochila.svg"),
      Map.entry("DEMO-GARRAFA", "produto-garrafa.svg"),
      Map.entry("DEMO-HEADSET", "produto-headphone.svg"),
      Map.entry("DEMO-CAIXA-SOM", "produto-speaker.svg"),
      Map.entry("DEMO-RELOGIO", "produto-smartwatch.svg"),
      Map.entry("DEMO-WALLPAPER", "produto-pack-digital.svg"),
      Map.entry("DEMO-LICENCA", "produto-codigo-digital.svg"),
      Map.entry("DEMO-CATALOGO-P", "produto-camiseta.svg"),
      Map.entry("DEMO-CATALOGO-M", "produto-camiseta-verde.svg"));
  /** Produtos de exemplo com o visualizador 3D ligado (vistas em {@code produto-mochila-*.svg}). */
  static final Set<String> VISUALIZAVEIS = Set.of("COMMUTE-PACK", "DEMO-MOCHILA");
  private static final Set<String> ANTIGAS = Set.of("/app/level-free.webp", "/app/level-premium.webp");

  private ImagensDemo() {}

  public static String de(String sku) {
    return PASTA + POR_SKU.get(sku);
  }

  static boolean antiga(String url) {
    // Set.of(...).contains(null) lança exceção: o nulo é tratado antes.
    return url == null || url.isBlank() || url.startsWith("https://images.unsplash.com/") || ANTIGAS.contains(url);
  }

  /** Aplica as ilustrações nos produtos de demonstração que ainda têm a imagem de exemplo antiga. */
  static int aplicar(ProdutoRepository produtos) {
    int trocados = 0;
    for (var item : POR_SKU.entrySet()) {
      var produto = produtos.findBySku(item.getKey()).orElse(null);
      if (produto == null) continue;
      boolean mudou = false;
      if (antiga(produto.getImagemUrl())) { produto.setImagemUrl(PASTA + item.getValue()); mudou = true; }
      if (produto.getGaleria() != null && ANTIGAS.contains(produto.getGaleria())) { produto.setGaleria(PASTA + "produto-camiseta-verde.svg"); mudou = true; }
      // Visualizador 3D de exemplo: só nas mochilas, só se ainda não há foto de ângulo enviada.
      if (VISUALIZAVEIS.contains(item.getKey()) && produto.angulo("frente") == null
          && (PASTA + "produto-mochila.svg").equals(produto.getImagemUrl())) {
        produto.definirAngulo("frente", PASTA + "produto-mochila.svg");
        for (var lado : java.util.List.of("esquerda", "direita", "cima", "baixo"))
          produto.definirAngulo(lado, PASTA + "produto-mochila-" + lado + ".svg");
        produto.ligarVisualizador(true);
        mudou = true;
      }
      if (mudou) { produtos.save(produto); trocados++; }
    }
    return trocados;
  }
}
