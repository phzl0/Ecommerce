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

    var tudo = notificacoes.correio(ana.getId(), null, null, false);
    assertEquals(20, tudo.itens().size());
    assertTrue(tudo.temMais());
    assertEquals(Notificacao.Tipo.PASSE, tudo.itens().get(0).tipo());
    var resto = notificacoes.correio(ana.getId(), null, tudo.itens().get(19).id(), false);
    assertEquals(2, resto.itens().size());
    assertFalse(resto.temMais());
    assertEquals(1, notificacoes.correio(ana.getId(), Notificacao.Tipo.PASSE, null, false).itens().size());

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
    var item = notificacoes.correio(ana.getId(), Notificacao.Tipo.ANUNCIO, null, false).itens().get(0);
    assertEquals("/ofertas", item.destino());
    assertEquals(texto.strip(), item.detalhe());
    assertTrue(item.mensagem().length() <= 160 && item.mensagem().endsWith("…"));
    assertEquals(0, notificacoes.correio(bloqueada.getId(), null, null, false).itens().size());

    anuncios.retirar(a.id);
    assertEquals(0, notificacoes.correio(ana.getId(), null, null, false).itens().size());
  }

  @Test
  void bellHidesWithoutDeletingAndBulkActionsTouchOnlyOwnMessages() throws Exception {
    var ana = cliente("sino-ana@example.test");
    var bia = cliente("sino-bia@example.test");
    for (int i = 0; i < 3; i++) notificacoes.registrar(ana.getId(), "Aviso " + i, "Texto " + i, "/conta");
    notificacoes.registrar(bia.getId(), "Da Bia", "Texto", "/conta");
    var ids = notificacoes.correio(ana.getId(), null, null, false).itens().stream().map(NotificacaoService.Item::id).toList();
    Long daBia = notificacoes.correio(bia.getId(), null, null, false).itens().get(0).id();
    var comoAna = user(ana.getEmail()).roles("CLIENTE");

    // Sino: tirar some do sino e do número dele, mas a mensagem fica no Correio, ainda não lida.
    mvc.perform(post("/api/account/notifications/hide").with(comoAna).with(csrf()).contentType("application/json")
        .content("{\"ids\":[" + ids.get(0) + "]}")).andExpect(status().isOk()).andExpect(jsonPath("$.alteradas").value(1));
    var sino = notificacoes.caixa(ana.getId());
    assertEquals(2, sino.itens().size());
    assertEquals(2, sino.naoLidas());
    var correio = notificacoes.correio(ana.getId(), null, null, false);
    assertEquals(3, correio.itens().size());
    assertEquals(3, correio.naoLidas());
    assertEquals(3L, correio.naoLidasPorTipo().get(Notificacao.Tipo.CONTA));
    assertEquals(ids.get(0), correio.ultimoId());

    // Ações em grupo: o id da Bia no meio é ignorado.
    mvc.perform(post("/api/account/notifications/mark").with(comoAna).with(csrf()).contentType("application/json")
        .content("{\"ids\":[" + ids.get(1) + "," + daBia + "],\"lida\":true}")).andExpect(jsonPath("$.alteradas").value(1));
    assertEquals(2, notificacoes.correio(ana.getId(), null, null, true).itens().size());
    mvc.perform(post("/api/account/notifications/mark").with(comoAna).with(csrf()).contentType("application/json")
        .content("{\"ids\":[" + ids.get(1) + "],\"lida\":false}")).andExpect(jsonPath("$.alteradas").value(1));
    assertEquals(3, notificacoes.correio(ana.getId(), null, null, true).itens().size());

    mvc.perform(post("/api/account/notifications/delete").with(comoAna).with(csrf()).contentType("application/json")
        .content("{\"ids\":[" + ids.get(0) + "," + ids.get(2) + "," + daBia + "]}")).andExpect(jsonPath("$.alteradas").value(2));
    assertEquals(1, notificacoes.correio(ana.getId(), null, null, false).itens().size());
    assertEquals(1, notificacoes.correio(bia.getId(), null, null, false).itens().size());

    // Seleção vazia ou grande demais é recusada; sem login, nada.
    mvc.perform(post("/api/account/notifications/delete").with(comoAna).with(csrf()).contentType("application/json")
        .content("{\"ids\":[]}")).andExpect(status().is4xxClientError());
    var muitos = java.util.stream.LongStream.rangeClosed(1, NotificacaoService.MAX_SELECAO + 1).mapToObj(String::valueOf)
        .collect(java.util.stream.Collectors.joining(","));
    mvc.perform(post("/api/account/notifications/mark").with(comoAna).with(csrf()).contentType("application/json")
        .content("{\"ids\":[" + muitos + "]}")).andExpect(status().is4xxClientError());
    mvc.perform(post("/api/account/notifications/delete").with(csrf()).contentType("application/json")
        .content("{\"ids\":[" + daBia + "]}")).andExpect(status().is4xxClientError());
    assertEquals(1, notificacoes.correio(bia.getId(), null, null, false).itens().size());
  }
}
