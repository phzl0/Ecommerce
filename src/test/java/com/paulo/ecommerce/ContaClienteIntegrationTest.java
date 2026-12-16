package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.ConfirmacaoEmailService;
import com.paulo.ecommerce.service.EmailService;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class ContaClienteIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired ConfirmacaoEmailRepository confirmacoes;
  @Autowired ConfirmacaoEmailService confirmacao;
  @MockitoSpyBean EmailService emails;
  @Autowired MockMvc mvc;
  Usuario ana, bia;

  @BeforeEach void contas() { ana = usuario("conta-ana@example.test"); bia = usuario("conta-bia@example.test"); }

  private Usuario usuario(String email) {
    var u = new Usuario(); u.setNome("Pessoa Teste"); u.setEmail(email); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private Produto produto(String nome) {
    var p = new Produto(); p.setNome(nome); p.setPreco(BigDecimal.TEN); p.setEstoque(5); return produtos.saveAndFlush(p);
  }

  private MockHttpServletRequestBuilder como(Usuario u, MockHttpServletRequestBuilder r) {
    return r.with(user(u.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON);
  }

  @Test void favoritesArePrivateIdempotentAndStoreTheMainProduct() throws Exception {
    var raiz = produto("Headset favorito");
    var variacao = produto("Headset favorito"); variacao.setProdutoPrincipalId(raiz.getId()); variacao.setCor("Verde"); produtos.saveAndFlush(variacao);
    mvc.perform(put("/api/account/favorites/" + raiz.getId()).with(csrf())).andExpect(status().isUnauthorized());
    for (var id : new Long[] {raiz.getId(), variacao.getId(), raiz.getId()})
      mvc.perform(como(ana, put("/api/account/favorites/" + id))).andExpect(status().isNoContent());
    mvc.perform(como(ana, get("/api/account/favorites"))).andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(raiz.getId()));
    mvc.perform(como(bia, get("/api/account/favorites/ids"))).andExpect(jsonPath("$.length()").value(0));
    mvc.perform(como(ana, put("/api/account/favorites/999999"))).andExpect(status().isNotFound());
    mvc.perform(como(ana, delete("/api/account/favorites/" + variacao.getId()))).andExpect(status().isNoContent());
    mvc.perform(como(ana, get("/api/account/favorites/ids"))).andExpect(jsonPath("$.length()").value(0));
  }

  @Test void cartFollowsTheAccountAndKeepsTheLargerQuantityWhenMerging() throws Exception {
    var a = produto("Mouse sacola"); var b = produto("Teclado sacola");
    mvc.perform(como(ana, put("/api/account/cart")).content("[{\"id\":" + a.getId() + ",\"quantity\":3}]")).andExpect(status().isNoContent());
    mvc.perform(como(ana, post("/api/account/cart/merge")).content("[{\"id\":" + a.getId() + ",\"quantity\":1},{\"id\":" + b.getId() + ",\"quantity\":2}]"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].quantity").value(3)).andExpect(jsonPath("$[1].quantity").value(2))
        .andExpect(jsonPath("$[0].preco").value(10));
    mvc.perform(como(bia, get("/api/account/cart"))).andExpect(jsonPath("$.length()").value(0));
    mvc.perform(como(ana, put("/api/account/cart")).content("[{\"id\":" + a.getId() + ",\"quantity\":0}]")).andExpect(status().isBadRequest());
    mvc.perform(como(ana, put("/api/account/cart")).content("[{\"id\":999999,\"quantity\":1}]")).andExpect(status().isNoContent());
    mvc.perform(como(ana, get("/api/account/cart"))).andExpect(jsonPath("$.length()").value(0));
  }

  private String endereco(String rua, boolean principal) {
    return "{\"apelido\":\"Casa\",\"cep\":\"01001-000\",\"endereco\":\"" + rua + "\",\"numero\":\"1\",\"bairro\":\"Centro\",\"cidade\":\"São Paulo\",\"estado\":\"sp\",\"principal\":" + principal + "}";
  }

  private Long id(String json, int i) throws Exception {
    return new com.fasterxml.jackson.databind.ObjectMapper().readTree(json).get(i).get("id").asLong();
  }

  @Test void customerKeepsSeveralAddressesWithExactlyOneMain() throws Exception {
    mvc.perform(como(ana, get("/api/account/address"))).andExpect(status().isNoContent());
    mvc.perform(como(ana, post("/api/account/addresses")).content(endereco("Rua Um", false)))
        .andExpect(status().isCreated()).andExpect(jsonPath("$[0].principal").value(true));
    String lista = mvc.perform(como(ana, post("/api/account/addresses")).content(endereco("Rua Dois", true)))
        .andExpect(jsonPath("$[0].endereco").value("Rua Dois")).andExpect(jsonPath("$[0].principal").value(true))
        .andExpect(jsonPath("$[1].principal").value(false)).andReturn().getResponse().getContentAsString();
    Long dois = id(lista, 0), um = id(lista, 1);
    mvc.perform(como(bia, put("/api/account/addresses/" + um + "/principal"))).andExpect(status().isNotFound());
    mvc.perform(como(bia, delete("/api/account/addresses/" + um))).andExpect(status().isNotFound());
    mvc.perform(como(ana, put("/api/account/addresses/" + um + "/principal"))).andExpect(jsonPath("$[0].endereco").value("Rua Um"))
        .andExpect(jsonPath("$[1].principal").value(false));
    mvc.perform(como(ana, put("/api/account/address")).content(endereco("Rua Nova", true))).andExpect(jsonPath("$.id").value(um));
    mvc.perform(como(ana, delete("/api/account/addresses/" + um))).andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(dois)).andExpect(jsonPath("$[0].principal").value(true));
  }

  @Test void emailIsConfirmedByLinkOnceAndResendIsLimited() throws Exception {
    var token = ArgumentCaptor.forClass(String.class);
    Mockito.doNothing().when(emails).enviarConfirmacaoEmail(Mockito.any(), Mockito.anyString());
    mvc.perform(como(ana, get("/api/auth/me"))).andExpect(jsonPath("$.emailConfirmado").value(false));
    mvc.perform(como(ana, post("/api/account/email/resend"))).andExpect(status().isAccepted());
    mvc.perform(como(ana, post("/api/account/email/resend"))).andExpect(status().isBadRequest());
    Mockito.verify(emails).enviarConfirmacaoEmail(Mockito.any(), token.capture());
    assertNotEquals(token.getValue(), confirmacoes.findById(ana.getId()).orElseThrow().hash);
    assertThrows(IllegalArgumentException.class, () -> confirmacao.confirmar("a".repeat(43)));
    String corpo = "{\"token\":\"" + token.getValue() + "\"}";
    for (int i = 0; i < 2; i++)
      mvc.perform(post("/api/auth/email/confirm").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(corpo)).andExpect(status().isNoContent());
    mvc.perform(como(ana, get("/api/auth/me"))).andExpect(jsonPath("$.emailConfirmado").value(true));
    mvc.perform(como(ana, post("/api/account/email/resend"))).andExpect(status().isBadRequest());
  }

  @Test void expiredConfirmationLinkIsRefused() {
    var token = ArgumentCaptor.forClass(String.class);
    Mockito.doNothing().when(emails).enviarConfirmacaoEmail(Mockito.any(), token.capture());
    confirmacao.enviar(bia);
    confirmacoes.findById(bia.getId()).orElseThrow().expiraEm = java.time.LocalDateTime.now().minusMinutes(1);
    assertThrows(IllegalArgumentException.class, () -> confirmacao.confirmar(token.getValue()));
    assertNull(usuarios.findById(bia.getId()).orElseThrow().getEmailConfirmadoEm());
  }
}
