package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.repository.CategoriaRepository;
import com.paulo.ecommerce.repository.NotificacaoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.repository.VendedorRepository;
import com.paulo.ecommerce.service.Cnpj;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Marketplace, etapa 1: cadastro de vendedor com CNPJ, aprovação só pelo dono e comissão por categoria. */
@SpringBootTest @AutoConfigureMockMvc
class MarketplaceVendedorIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired VendedorRepository vendedores;
  @Autowired CategoriaRepository categorias;
  @Autowired NotificacaoRepository notificacoes;
  @Autowired JdbcTemplate jdbc;

  private Usuario conta(Usuario.Role role) {
    var u = new Usuario(); u.setNome("Vera Vendedora"); u.setEmail("vend-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test"); u.setRole(role); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  /** CNPJ válido diferente a cada teste (os 12 primeiros números aleatórios, os dígitos calculados). */
  static String cnpjNovo() {
    var r = new java.util.Random();
    while (true) {
      var base = new StringBuilder();
      for (int i = 0; i < 8; i++) base.append(r.nextInt(10));
      base.append("0001");
      for (int d = 0; d <= 99; d++) {
        String c = base + String.format("%02d", d);
        if (Cnpj.valido(c)) return c;
      }
    }
  }

  private static String json(String cnpj, String loja) {
    return """
        {"cnpj":"%s","razaoSocial":"Vera Comércio de Periféricos LTDA","nomeLoja":"%s","descricao":"Periféricos",
         "telefone":"(11) 99999-0000","recebimento":"chave-pix-vera-1234"}""".formatted(cnpj, loja);
  }

  @Test
  void cnpjValidatorChecksDigits() {
    assertTrue(Cnpj.valido("11.222.333/0001-81"));
    assertFalse(Cnpj.valido("11.222.333/0001-82"));
    assertFalse(Cnpj.valido("11111111111111"));
    assertEquals("11.222.333/0001-81", Cnpj.formatar("11222333000181"));
  }

  @Test
  void sellerAppliesOwnerApprovesAndDataStaysEncrypted() throws Exception {
    var vera = conta(Usuario.Role.CLIENTE);
    var cliente = user(vera.getEmail()).roles("CLIENTE");
    String cnpj = cnpjNovo();

    mvc.perform(get("/api/account/seller").with(cliente)).andExpect(status().isNoContent());
    mvc.perform(post("/api/account/seller").with(cliente).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content(json("12.345.678/0001-00", "Loja Vera"))).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("CNPJ")));
    String loja = "Loja Vera " + (100000 + new java.util.Random().nextInt(900000));
    mvc.perform(post("/api/account/seller").with(cliente).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content(json(cnpj, loja))).andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDENTE"))
        .andExpect(jsonPath("$.recebimentoFinal").value("•••• 1234"))
        .andExpect(jsonPath("$.cnpj").value(Cnpj.formatar(cnpj)));

    // No banco, CNPJ e recebimento ficam cifrados.
    var linha = jdbc.queryForMap("select cnpj, recebimento from vendedores where usuario_id = ?", vera.getId());
    assertFalse(String.valueOf(linha.get("cnpj")).contains(cnpj));
    assertFalse(String.valueOf(linha.get("recebimento")).contains("chave-pix"));

    // Pedir de novo com pendente é recusado; outro cliente não usa o mesmo CNPJ.
    mvc.perform(post("/api/account/seller").with(cliente).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content(json(cnpj, loja))).andExpect(status().isBadRequest());
    var outro = conta(Usuario.Role.CLIENTE);
    mvc.perform(post("/api/account/seller").with(user(outro.getEmail()).roles("CLIENTE")).with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content(json(cnpj, "Outra Loja"))).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Este CNPJ já tem cadastro de vendedor."));

    // A equipe não vende; e só o dono abre a tela de vendedores.
    var catalogo = conta(Usuario.Role.CATALOGO);
    mvc.perform(post("/api/account/seller").with(user(catalogo.getEmail()).roles("CATALOGO")).with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content(json(cnpjNovo(), "Equipe Loja"))).andExpect(status().is4xxClientError());
    mvc.perform(get("/admin/vendedores").with(user(catalogo.getEmail()).roles("CATALOGO"))).andExpect(status().isForbidden());

    var id = vendedores.findByUsuarioEmail(vera.getEmail()).orElseThrow().getId();
    var dono = user("dono@example.test").roles("ADMIN");
    mvc.perform(get("/admin/vendedores").with(dono)).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString(loja)))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("chave-pix"))));
    mvc.perform(post("/admin/vendedores/" + id + "/aprovar").with(dono).with(csrf())).andExpect(status().is3xxRedirection());
    assertEquals(Vendedor.Status.APROVADO, vendedores.findById(id).orElseThrow().getStatus());
    assertTrue(notificacoes.findAll().stream().anyMatch(n -> n.usuarioId.equals(vera.getId()) && n.titulo.contains("aprovada")));

    // Suspensão pede motivo; aprovado de novo volta a valer.
    mvc.perform(post("/admin/vendedores/" + id + "/suspender").with(dono).with(csrf()).param("motivo", "Anúncio irregular"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/api/account/seller").with(cliente)).andExpect(jsonPath("$.status").value("SUSPENSO"))
        .andExpect(jsonPath("$.motivo").value("Anúncio irregular"));
  }

  @Test
  void refusedSellerCanResubmit() throws Exception {
    var vera = conta(Usuario.Role.CLIENTE);
    var cliente = user(vera.getEmail()).roles("CLIENTE");
    String loja = "Recusada " + (100000 + new java.util.Random().nextInt(900000));
    mvc.perform(post("/api/account/seller").with(cliente).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content(json(cnpjNovo(), loja))).andExpect(status().isOk());
    var id = vendedores.findByUsuarioEmail(vera.getEmail()).orElseThrow().getId();
    mvc.perform(post("/admin/vendedores/" + id + "/recusar").with(user("dono@example.test").roles("ADMIN")).with(csrf())
        .param("motivo", "Razão social não confere")).andExpect(status().is3xxRedirection());
    mvc.perform(post("/api/account/seller").with(cliente).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content(json(cnpjNovo(), loja))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDENTE"));
  }

  @Test
  void ownerSetsCategoryCommissionWithinLimits() throws Exception {
    var cat = new com.paulo.ecommerce.model.Categoria(); cat.setNome("Mkt " + UUID.randomUUID());
    cat = categorias.saveAndFlush(cat);
    assertEquals(0, new java.math.BigDecimal("12.00").compareTo(cat.getComissaoPercentual()));
    var dono = user("dono@example.test").roles("ADMIN");
    mvc.perform(post("/admin/categorias/" + cat.getId() + "/comissao").with(dono).with(csrf()).param("comissao", "15.5"))
        .andExpect(status().is3xxRedirection());
    assertEquals(0, new java.math.BigDecimal("15.50").compareTo(categorias.findById(cat.getId()).orElseThrow().getComissaoPercentual()));
    mvc.perform(post("/admin/categorias/" + cat.getId() + "/comissao").with(dono).with(csrf()).param("comissao", "80"))
        .andExpect(flash().attribute("erro", "A comissão vai de 0% a 50%."));
  }
}
