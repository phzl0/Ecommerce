package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.service.ProdutoService;
import com.paulo.ecommerce.service.StorefrontService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Etapa 8: fotos por ângulo no admin, a chave "visualizável" e o que a loja recebe. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false",
    "app.storage-dir=${java.io.tmpdir}/level-visualizador-teste"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Transactional
class VisualizadorIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ProdutoService catalogo;
  @Autowired ProdutoRepository produtos;
  @Autowired StorefrontService loja;

  private Produto produto(String nome, Long pai, String tamanho) {
    var p = new Produto();
    p.setNome(nome); p.setPreco(new BigDecimal("100.00")); p.setEstoque(5);
    p.setTamanho(tamanho); p.setCor("Preto"); p.setProdutoPrincipalId(pai);
    return catalogo.salvarCadastro(p, null);
  }

  private static MockMultipartFile png() throws Exception {
    var saida = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", saida);
    return new MockMultipartFile("foto", "angulo.png", "image/png", saida.toByteArray());
  }

  private void enviar(Long id, String angulo) throws Exception {
    mvc.perform(multipart("/admin/produtos/" + id + "/visualizador/angulo").file(png()).param("angulo", angulo)
        .with(user("admin").roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
  }

  private void ligar(Long id, boolean ligar) throws Exception {
    mvc.perform(post("/admin/produtos/" + id + "/visualizador").param("ligar", String.valueOf(ligar))
        .with(user("admin").roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
  }

  @Test
  void adminSendsAnglesTurnsTheViewerOnAndTheStoreReceivesOnlyThoseAngles() throws Exception {
    var p = produto("Headset 3D", null, "U");
    ligar(p.getId(), true);
    assertFalse(produtos.findById(p.getId()).orElseThrow().isVisualizavel(), "sem a frente não liga");

    enviar(p.getId(), "frente");
    enviar(p.getId(), "direita");
    assertTrue(loja.carregarProduto(p.getId()).visualizador().isEmpty(), "desligado, a loja não recebe as fotos");

    ligar(p.getId(), true);
    var fotos = loja.carregarProduto(p.getId()).visualizador();
    assertEquals(List.of("frente", "direita"), List.copyOf(fotos.keySet()));
    assertTrue(fotos.get("frente").startsWith("/media/products/"));

    // Ângulo fora da lista (a traseira não existe) é recusado.
    mvc.perform(multipart("/admin/produtos/" + p.getId() + "/visualizador/angulo").file(png()).param("angulo", "traseira")
        .with(user("admin").roles("ADMIN")).with(csrf())).andExpect(flash().attributeExists("erro"));

    // Sem a frente, o visualizador desliga sozinho.
    mvc.perform(post("/admin/produtos/" + p.getId() + "/visualizador/angulo").param("angulo", "frente").param("remover", "1")
        .with(user("admin").roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
    var depois = produtos.findById(p.getId()).orElseThrow();
    assertFalse(depois.isVisualizavel());
    assertEquals(List.of("direita"), List.copyOf(depois.angulos().keySet()));
  }

  @Test
  void customerCannotChangeAnglesAndTheProductFormDoesNotBindThem() throws Exception {
    var p = produto("Teclado 3D", null, "U");
    mvc.perform(multipart("/admin/produtos/" + p.getId() + "/visualizador/angulo").file(png()).param("angulo", "frente")
        .with(user("cliente@example.test").roles("USER")).with(csrf())).andExpect(status().isForbidden());
    mvc.perform(post("/admin/produtos/salvar").with(user("admin").roles("ADMIN")).with(csrf())
        .param("id", p.getId().toString()).param("nome", "Teclado 3D").param("sku", p.getSku()).param("preco", "100.00")
        .param("estoque", "5").param("estoqueOriginal", "5").param("publicacao", "PUBLICADO")
        .param("fotoFrente", "https://evil.example/x.png").param("visualizavel", "true"))
        .andExpect(status().is3xxRedirection());
    var salvo = produtos.findById(p.getId()).orElseThrow();
    assertNull(salvo.angulo("frente"));
    assertFalse(salvo.isVisualizavel());
  }

  @Test
  void variationWithoutAnglesUsesTheMainProductViewer() throws Exception {
    var principal = produto("Mouse 3D", null, "P");
    var variacao = produto(principal.getNome(), principal.getId(), "M");
    enviar(principal.getId(), "frente");
    ligar(principal.getId(), true);
    assertEquals(List.of("frente"), List.copyOf(loja.carregarProduto(variacao.getId()).visualizador().keySet()));
  }
}
