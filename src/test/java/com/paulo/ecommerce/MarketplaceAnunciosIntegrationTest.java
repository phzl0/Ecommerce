package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.VendedorService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/** Marketplace, etapa 2: painel do vendedor com anúncios só dele, estoque com motivo e suspensão que esconde tudo. */
@SpringBootTest @AutoConfigureMockMvc
class MarketplaceAnunciosIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired VendedorService vendedorService;
  @Autowired VendedorRepository vendedores;
  @Autowired CategoriaRepository categorias;
  @Autowired ProdutoRepository produtos;
  @Autowired EstoqueMovimentoRepository movimentos;
  @Autowired com.paulo.ecommerce.service.MarketplaceDemoService demo;

  static MockMultipartFile foto() throws Exception {
    var img = new java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var saida = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(img, "png", saida);
    return new MockMultipartFile("imagem", "foto.png", "image/png", saida.toByteArray());
  }

  @Test
  void approvedSellerCreatesListingAndOnlyOwnerManagesIt() throws Exception {
    var loja = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    var cat = MarketplaceTeste.categoria(categorias, "11");
    var vendedor = user(loja.getUsuario().getEmail()).roles("CLIENTE");

    mvc.perform(get("/vendedor").with(vendedor)).andExpect(status().isOk());
    mvc.perform(multipart("/vendedor/anuncios/salvar").file(foto()).with(vendedor).with(csrf())
        .param("nome", "Mouse Gamer Teste Sem Fio 26K").param("categoriaId", cat.getId().toString())
        .param("preco", "499.90").param("estoque", "7").param("pesoKg", "0.3").param("envioPor", "VENDEDOR")
        .param("publicar", "true").param("descricao", "Descrição própria do anúncio de teste com mais de trinta letras.")
        .param("xpExtra", "999999"))
        .andExpect(status().is3xxRedirection());
    var p = produtos.findByVendedorIdAndProdutoPrincipalIdIsNullOrderByIdDesc(loja.getId()).get(0);
    assertEquals(Produto.Envio.VENDEDOR, p.getEnvioPor());
    assertEquals(0, p.getXpExtra(), "XP extra é só da LEVEL");
    assertTrue(p.publicado());
    assertEquals(7, p.getEstoque());
    assertTrue(movimentos.findAll().stream().anyMatch(m -> p.getId().equals(m.produtoId) && loja.getUsuario().getEmail().equals(m.autor)));

    mvc.perform(get("/vendedor/anuncios/novo").with(vendedor)).andExpect(status().isOk());
    mvc.perform(get("/vendedor/anuncios").with(vendedor)).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Mouse Gamer Teste")));
    mvc.perform(get("/vendedor/anuncios/" + p.getId()).with(vendedor)).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Ajustar estoque")));

    // Estoque só por ajuste com motivo.
    mvc.perform(post("/vendedor/anuncios/" + p.getId() + "/estoque").with(vendedor).with(csrf()).param("delta", "3").param("motivo", "Lote novo"))
        .andExpect(status().is3xxRedirection());
    assertEquals(10, produtos.findById(p.getId()).orElseThrow().getEstoque());

    // Outro vendedor, um cliente sem loja e a equipe não mexem.
    var outra = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    var intruso = user(outra.getUsuario().getEmail()).roles("CLIENTE");
    mvc.perform(get("/vendedor/anuncios/" + p.getId()).with(intruso)).andExpect(redirectedUrl("/vendedor/anuncios"));
    mvc.perform(post("/vendedor/anuncios/" + p.getId() + "/publicar").with(intruso).with(csrf()).param("publicar", "false"));
    assertTrue(produtos.findById(p.getId()).orElseThrow().publicado());
    var semLoja = MarketplaceTeste.conta(usuarios, Usuario.Role.CLIENTE);
    mvc.perform(get("/vendedor").with(user(semLoja.getEmail()).roles("CLIENTE"))).andExpect(redirectedUrl("/conta/vender"));
    mvc.perform(get("/vendedor").with(user("op@example.test").roles("OPERACAO"))).andExpect(status().isForbidden());

    // Na loja: o detalhe mostra o vendedor (sem dados privados) e a loja pública lista o anúncio.
    mvc.perform(get("/api/store/products/" + p.getId())).andExpect(status().isOk())
        .andExpect(jsonPath("$.vendedor.nome").value(loja.getNomeLoja()))
        .andExpect(jsonPath("$.vendedor.nivel").value(0))
        .andExpect(jsonPath("$.vendedor.cnpj").doesNotExist())
        .andExpect(jsonPath("$.envioPor").value("VENDEDOR"));
    mvc.perform(get("/api/store/sellers/" + loja.getSlug())).andExpect(status().isOk())
        .andExpect(jsonPath("$.produtos.length()").value(1))
        .andExpect(jsonPath("$.vendedor.nivelRotulo").value("Sem reputação ainda"));
    mvc.perform(get("/loja/" + loja.getSlug())).andExpect(status().isOk());

    // Suspensão esconde; a nova aprovação devolve só o que estava publicado.
    vendedorService.suspender(loja.getId(), "Teste de suspensão", "dono@example.test");
    assertFalse(produtos.findById(p.getId()).orElseThrow().publicado());
    mvc.perform(get("/vendedor").with(vendedor)).andExpect(redirectedUrl("/conta/vender"));
    mvc.perform(get("/api/store/sellers/" + loja.getSlug())).andExpect(status().isNotFound());
    vendedorService.aprovar(loja.getId(), "dono@example.test");
    assertTrue(produtos.findById(p.getId()).orElseThrow().publicado());

    // Pausar pelo painel.
    mvc.perform(post("/vendedor/anuncios/" + p.getId() + "/publicar").with(vendedor).with(csrf()).param("publicar", "false"))
        .andExpect(status().is3xxRedirection());
    assertFalse(produtos.findById(p.getId()).orElseThrow().publicado());
    assertEquals(0, new BigDecimal("499.90").compareTo(produtos.findById(p.getId()).orElseThrow().getPreco()));
  }

  @Test
  void demoStoreHasSixModelProductsAndIsIdempotent() throws Exception {
    demo.preparar();
    demo.preparar();
    var loja = vendedores.findBySlug("arena-parceira-exemplo").orElseThrow();
    var lista = produtos.findByVendedorIdAndProdutoPrincipalIdIsNullOrderByIdDesc(loja.getId());
    assertEquals(6, lista.size());
    assertTrue(lista.stream().allMatch(p -> p.getImagemUrl().startsWith("/app/demo/mkt-")));
    assertTrue(lista.stream().allMatch(p -> p.getDescricao().startsWith("Exemplo")));
    mvc.perform(get("/api/store/sellers/arena-parceira-exemplo")).andExpect(status().isOk())
        .andExpect(jsonPath("$.produtos.length()").value(6));
  }
}
