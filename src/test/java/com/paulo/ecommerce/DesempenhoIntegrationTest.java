package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.paulo.ecommerce.config.LojaAssets;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.ProdutoRepository;
import jakarta.persistence.EntityManagerFactory;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import javax.imageio.ImageIO;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** Loja leve em aparelho fraco: arquivos versionados e guardados, módulos sob demanda e poucas consultas. */
@SpringBootTest(properties = {"spring.jpa.properties.hibernate.generate_statistics=true", "app.storage-dir=target/teste-desempenho"})
@AutoConfigureMockMvc
class DesempenhoIntegrationTest {
  @Autowired LojaAssets assets;
  @Autowired MockMvc mvc;
  @Autowired ProdutoRepository produtos;
  @Autowired EntityManagerFactory fabrica;
  @Autowired com.paulo.ecommerce.service.ProductImageStorage storage;

  @Test void storefrontUsesVersionedCachedAssetsAndPreloadsOnlyWhatTheRouteNeeds() throws Exception {
    String prefixo = assets.prefixo();
    String inicio = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
    assertTrue(inicio.contains("<link rel=\"stylesheet\" href=\"" + prefixo + "/loja.pacote.css\">"));
    assertFalse(inicio.contains("href=\"/app/storefront.css\""), "As folhas de estilo saem num arquivo só");
    assertTrue(inicio.contains("<script type=\"module\" src=\"" + prefixo + "/main.js\">"));
    assertTrue(inicio.contains("rel=\"modulepreload\" href=\"" + prefixo + "/common.js\""));
    assertFalse(inicio.contains(prefixo + "/catalog.js"), "Página carregada sob demanda não entra na primeira tela");
    assertTrue(mvc.perform(get("/catalogo")).andReturn().getResponse().getContentAsString().contains(prefixo + "/catalog.js"));
    assertTrue(mvc.perform(get("/produto/1")).andReturn().getResponse().getContentAsString().contains(prefixo + "/product.js"));
    assertTrue(inicio.contains(prefixo + "/passe-inicio.js"), "O resumo do passe aparece na página inicial");
    assertFalse(inicio.contains(prefixo + "/passe.js\""), "A trilha inteira não pesa na página inicial");
    assertFalse(inicio.contains(prefixo + "/colecao.js"));
    String vip = mvc.perform(get("/conta/vip")).andReturn().getResponse().getContentAsString();
    assertTrue(vip.contains(prefixo + "/vip.js") && vip.contains(prefixo + "/conta.js"), "Página da conta leva o módulo e o menu");

    var versionado = mvc.perform(get(prefixo + "/main.js")).andReturn().getResponse();
    assertEquals(200, versionado.getStatus());
    assertTrue(versionado.getHeader("Cache-Control").contains("immutable"), versionado.getHeader("Cache-Control"));
    var css = mvc.perform(get(prefixo + "/loja.pacote.css")).andReturn().getResponse();
    assertTrue(css.getContentAsString().contains("/* claro.css */") && css.getContentAsString().contains(".lc-app-shell"));
    assertTrue(css.getHeader("Cache-Control").contains("max-age=31536000"));
    assertEquals("no-cache", mvc.perform(get("/app/main.js")).andReturn().getResponse().getHeader("Cache-Control"));
    assertEquals(404, mvc.perform(get("/app/v-0000000000/main.js")).andReturn().getResponse().getStatus());
  }

  @Test void catalogCardsLoadVariationsInOneQuery() throws Exception {
    for (int i = 0; i < 12; i++) {
      var p = new Produto(); p.setNome("Desempenho " + i); p.setPreco(BigDecimal.TEN); p.setEstoque(3); produtos.save(p);
      var v = new Produto(); v.setNome("Desempenho " + i); v.setPreco(BigDecimal.ONE); v.setEstoque(1); v.setCor("Azul");
      v.setProdutoPrincipalId(p.getId()); produtos.save(v);
    }
    produtos.flush();
    mvc.perform(get("/api/store/catalog")); // aquece caches
    var estatisticas = fabrica.unwrap(SessionFactory.class).getStatistics();
    estatisticas.clear();
    assertEquals(200, mvc.perform(get("/api/store/catalog")).andReturn().getResponse().getStatus());
    long consultas = estatisticas.getPrepareStatementCount();
    assertTrue(consultas <= 12, "Catálogo fez " + consultas + " consultas (antes eram 2 por cartão)");
  }

  @Test void bigUploadedPhotosAreReducedTo1600Pixels() throws Exception {
    var imagem = new BufferedImage(4000, 2000, BufferedImage.TYPE_INT_RGB);
    var saida = new ByteArrayOutputStream();
    ImageIO.write(imagem, "jpg", saida);
    String nome = storage.gravar(new org.springframework.mock.web.MockMultipartFile("f", "f.jpg", "image/jpeg", saida.toByteArray()), "products");
    var gravada = ImageIO.read(java.nio.file.Path.of("target/teste-desempenho/products", nome).toFile());
    assertEquals(1600, gravada.getWidth());
    assertEquals(800, gravada.getHeight());
  }
}
