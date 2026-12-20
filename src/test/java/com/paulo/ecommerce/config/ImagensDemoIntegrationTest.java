package com.paulo.ecommerce.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.service.ProdutoService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** As ilustrações de exemplo só substituem imagens de exemplo antigas, nunca uma foto enviada pela loja. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
@Transactional
class ImagensDemoIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired ProdutoService catalogo;

  private Produto comSku(String sku, String imagem, String galeria) {
    var p = produtos.findBySku(sku).orElseGet(() -> {
      var novo = new Produto();
      novo.setNome("Demo " + sku);
      novo.setPreco(new BigDecimal("100.00"));
      novo.setEstoque(5);
      return catalogo.salvarCadastro(novo, null);
    });
    p.setSku(sku);
    p.setImagemUrl(imagem);
    p.setGaleria(galeria);
    return produtos.saveAndFlush(p);
  }

  @Test
  void replacesOnlyOldDemoImages() {
    var foto = comSku("PULSE-ANC", "https://images.unsplash.com/photo-1?w=900", null);
    var camiseta = comSku("DEMO-CATALOGO-P", "/app/level-free.webp", "/app/level-premium.webp");
    var enviada = comSku("FLOW-MINI", "/uploads/produtos/minha-foto.webp", null);

    ImagensDemo.aplicar(produtos);

    assertEquals("/app/demo/produto-headphone.svg", produtos.findById(foto.getId()).orElseThrow().getImagemUrl());
    var c = produtos.findById(camiseta.getId()).orElseThrow();
    assertEquals("/app/demo/produto-camiseta.svg", c.getImagemUrl());
    assertEquals("/app/demo/produto-camiseta-verde.svg", c.getGaleria());
    assertEquals("/uploads/produtos/minha-foto.webp", produtos.findById(enviada.getId()).orElseThrow().getImagemUrl());
  }

  @Test
  void demoBackpacksGetTheViewerButNeverOverAnUploadedAngle() {
    var mochila = comSku("COMMUTE-PACK", "/app/demo/produto-mochila.svg", null);
    var outra = comSku("DEMO-MOCHILA", "/app/demo/produto-mochila.svg", null);
    outra.definirAngulo("frente", "/media/products/enviada.png");
    produtos.saveAndFlush(outra);

    ImagensDemo.aplicar(produtos);

    var m = produtos.findById(mochila.getId()).orElseThrow();
    org.junit.jupiter.api.Assertions.assertTrue(m.isVisualizavel());
    assertEquals(java.util.List.of("frente", "esquerda", "direita", "cima", "baixo"), java.util.List.copyOf(m.angulos().keySet()));
    var o = produtos.findById(outra.getId()).orElseThrow();
    assertEquals("/media/products/enviada.png", o.angulo("frente"));
    assertEquals(1, o.angulos().size());
  }
}
