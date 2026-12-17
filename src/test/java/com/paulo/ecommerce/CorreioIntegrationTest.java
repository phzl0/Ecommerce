package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class CorreioIntegrationTest {
  @Autowired NotificacaoService notificacoes;
  @Autowired AnuncioService anuncios;
  @Autowired UsuarioRepository usuarios;
  @Autowired MockMvc mvc;

  private Usuario cliente(String email) {
    var u = new Usuario(); u.setNome("Pessoa " + email); u.setEmail(email); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  @Test
  void inboxFiltersByTypePaginatesAndOpensOnlyOwnMessages() throws Exception {
    var ana = cliente("correio-ana@example.test");
    var bia = cliente("correio-bia@example.test");
    for (int i = 0; i < 21; i++) notificacoes.registrar(ana.getId(), "Pedido recebido", "Pedido " + i, "/pedidos/" + (i + 1));
    notificacoes.registrar(ana.getId(), "XP recebido", "+15 XP · Compra", "/passe");

    var tudo = notificacoes.correio(ana.getId(), null, null);
    assertEquals(20, tudo.itens().size());
    assertTrue(tudo.temMais());
    assertEquals(Notificacao.Tipo.PASSE, tudo.itens().get(0).tipo());
    var resto = notificacoes.correio(ana.getId(), null, tudo.itens().get(19).id());
    assertEquals(2, resto.itens().size());
    assertFalse(resto.temMais());
    assertEquals(1, notificacoes.correio(ana.getId(), Notificacao.Tipo.PASSE, null).itens().size());

    Long id = tudo.itens().get(0).id();
    String abrir = "/api/account/notifications/" + id + "/open";
    mvc.perform(post(abrir).with(user(bia.getEmail()).roles("CLIENTE")).with(csrf())).andExpect(status().is4xxClientError());
    assertEquals(22, notificacoes.caixa(ana.getId()).naoLidas());
    mvc.perform(post(abrir).with(user(ana.getEmail()).roles("CLIENTE")).with(csrf())).andExpect(status().isOk())
        .andExpect(jsonPath("$.lida").value(true)).andExpect(jsonPath("$.tipo").value("PASSE"));
    assertEquals(21, notificacoes.caixa(ana.getId()).naoLidas());
    mvc.perform(get("/api/account/notifications/inbox")).andExpect(status().is4xxClientError());
  }

  @Test
  void announcementReachesActiveAccountsAndCanBeWithdrawn() throws Exception {
    var ana = cliente("anuncio-ana@example.test");
    var bloqueada = cliente("anuncio-bloqueada@example.test");
    bloqueada.bloquear("admin", "teste"); usuarios.saveAndFlush(bloqueada);
    String texto = "Linha um.\n" + "detalhe ".repeat(60);

    mvc.perform(post("/admin/anuncios").param("titulo", "Oferta").param("mensagem", texto)
        .with(user(ana.getEmail()).roles("CLIENTE")).with(csrf())).andExpect(status().isForbidden());
    mvc.perform(get("/admin/anuncios").with(user("adm@example.test").roles("ADMIN"))).andExpect(status().isOk());
    for (String fora : new String[] {"https://exemplo.test", "//exemplo.test", "/\\exemplo.test", "/admin"})
      assertThrows(IllegalArgumentException.class, () -> anuncios.publicar("Oferta", texto, fora, "adm"), fora);

    var a = anuncios.publicar("Semana dos headsets", texto, "/ofertas", "adm@example.test");
    var item = notificacoes.correio(ana.getId(), Notificacao.Tipo.ANUNCIO, null).itens().get(0);
    assertEquals("/ofertas", item.destino());
    assertEquals(texto.strip(), item.detalhe());
    assertTrue(item.mensagem().length() <= 160 && item.mensagem().endsWith("…"));
    assertEquals(0, notificacoes.correio(bloqueada.getId(), null, null).itens().size());

    anuncios.retirar(a.id);
    assertEquals(0, notificacoes.correio(ana.getId(), null, null).itens().size());
  }
}
