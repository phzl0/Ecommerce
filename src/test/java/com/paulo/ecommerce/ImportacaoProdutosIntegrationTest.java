package com.paulo.ecommerce;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.planilha.Planilha;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Importação de produtos por planilha: leitura de CSV e Excel, prévia que não grava e importação linha a linha. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local") @AutoConfigureMockMvc
class ImportacaoProdutosIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired CategoriaRepository categorias;
  @Autowired EstoqueMovimentoRepository movimentos;
  @Autowired MockMvc mvc;
  String s;
  Categoria perifericos;

  @BeforeEach void dados() {
    s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    perifericos = new Categoria(); perifericos.setNome("Periféricos " + s); categorias.saveAndFlush(perifericos);
  }

  @Test
  void readsBrazilianCsvAndExcelFiles() throws Exception {
    String csv = "﻿SKU;Nome;Preço;Descrição curta\r\nA-1;\"Mouse; sem fio\";1.299,90;\"Diz \"\"oi\"\"\"\r\n;;;\r\nB-2;Teclado;89.9;\r\n";
    var linhas = Planilha.ler("p.csv", csv.getBytes(StandardCharsets.UTF_8));
    assertEquals(2, linhas.size());
    assertEquals("Mouse; sem fio", linhas.get(0).get("nome"));
    assertEquals("Diz \"oi\"", linhas.get(0).get("descricao_curta"));
    assertEquals(new BigDecimal("1299.90"), Planilha.numero(linhas.get(0).get("preco")));
    assertEquals(4, linhas.get(1).numero());
    // Excel salvando CSV em português usa Windows-1252.
    var ansi = Planilha.ler("p.csv", "SKU;Descrição\nC-3;Câmera\n".getBytes(Charset.forName("windows-1252")));
    assertEquals("Câmera", ansi.get(0).get("descricao"));
    var xlsx = Planilha.xlsx("Produtos", List.of("SKU", "Preço"), List.of(List.of("X-1", "10,50"), List.of("X-2", "<&>")));
    var lidas = Planilha.ler("p.xlsx", xlsx);
    assertEquals("10,50", lidas.get(0).get("preco"));
    assertEquals("<&>", lidas.get(1).get("preco"));
    assertThrows(IllegalArgumentException.class, () -> Planilha.numero("12,3,4x"));
    assertThrows(IllegalArgumentException.class, () -> Planilha.ler("p.xlsx", "PK\u0003\u0004 quebrado".getBytes(StandardCharsets.ISO_8859_1)));
  }

  @Test
  void previewDoesNotSaveAndConfirmImportsOnlyValidRows() throws Exception {
    var existente = new Produto(); existente.setNome("Headset antigo"); existente.setSku("HS-" + s); existente.setPreco(new BigDecimal("300.00"));
    existente.setEstoque(4); existente.setCategoria(perifericos); produtos.saveAndFlush(existente);
    String csv = "sku;nome;categoria;tipo;preco;custo;estoque;publicar\n"
        + "NOVO-" + s + ";Mouse importado;periféricos " + s.toLowerCase() + ";Físico;199,90;100;7;sim\n"
        + "HS-" + s + ";;;;279,90;;10;\n"
        + "RUIM-" + s + ";Sem categoria;Não existe;;10;;;\n"
        + "NOVO-" + s + ";Repetido;;;5;;;\n"
        + "PRECO-" + s + ";Preço ruim;;;12,345;;;\n";
    var admin = user("admin@example.test").roles("ADMIN");
    var sessao = new MockHttpSession();
    var arquivo = new MockMultipartFile("arquivo", "produtos.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    var previa = mvc.perform(multipart("/admin/produtos/importar").file(arquivo).session(sessao).with(admin).with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Prévia da importação")))
        .andExpect(content().string(containsString("Não existe")))
        .andExpect(content().string(containsString("SKU repetido")))
        .andExpect(content().string(containsString("2 casas decimais")))
        .andReturn();
    var relatorio = (com.paulo.ecommerce.service.ImportacaoProdutosService.Relatorio) previa.getModelAndView().getModel().get("relatorio");
    assertEquals(1, relatorio.novos());
    assertEquals(1, relatorio.atualizados());
    assertEquals(3, relatorio.erros());
    assertTrue(produtos.findBySkuIgnoreCase("NOVO-" + s).isEmpty(), "A prévia não grava");
    assertEquals(new BigDecimal("300.00"), produtos.findById(existente.getId()).orElseThrow().getPreco());

    String token = (String) previa.getModelAndView().getModel().get("token");
    mvc.perform(post("/admin/produtos/importar/confirmar").param("token", "outro").session(sessao).with(admin).with(csrf()))
        .andExpect(content().string(containsString("A prévia expirou")));
    mvc.perform(post("/admin/produtos/importar/confirmar").param("token", token).session(sessao).with(admin).with(csrf()))
        .andExpect(status().isOk()).andExpect(content().string(containsString("Importação concluída")));
    var novo = produtos.findBySkuIgnoreCase("NOVO-" + s).orElseThrow();
    assertEquals("Mouse importado", novo.getNome());
    assertEquals(perifericos.getId(), novo.getCategoria().getId());
    assertEquals(7, novo.getEstoque());
    assertEquals(Produto.Publicacao.PUBLICADO, novo.getPublicacao());
    var hs = produtos.findById(existente.getId()).orElseThrow();
    assertEquals(new BigDecimal("279.90"), hs.getPreco());
    assertEquals("Headset antigo", hs.getNome());
    assertEquals(10, hs.getEstoque());
    assertTrue(movimentos.findAll().stream().anyMatch(m -> existente.getId().equals(m.produtoId) && m.quantidade == 6
        && "Importação de planilha".equals(m.motivo)));
    assertTrue(produtos.findBySkuIgnoreCase("RUIM-" + s).isEmpty());
    // A mesma prévia não importa duas vezes.
    mvc.perform(post("/admin/produtos/importar/confirmar").param("token", token).session(sessao).with(admin).with(csrf()))
        .andExpect(content().string(containsString("A prévia expirou")));
  }

  @Test
  void templateAndExportDownloadAndOnlyCatalogCanImport() throws Exception {
    mvc.perform(get("/admin/produtos/importar/modelo.xlsx").with(user("admin@example.test").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(header().string("Content-Disposition", containsString("modelo-produtos.xlsx")));
    var csv = mvc.perform(get("/admin/produtos/exportar.csv").with(user("catalogo@example.test").roles("CATALOGO")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    assertTrue(new String(csv, StandardCharsets.UTF_8).startsWith("﻿SKU;Nome;Categoria"));
    mvc.perform(get("/admin/produtos/importar").with(user("atendimento@example.test").roles("ATENDIMENTO")))
        .andExpect(status().isForbidden());
  }
}
