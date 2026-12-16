package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class PerguntaIntegrationTest {
  @Autowired PerguntaService perguntas;
  @Autowired ConfiguracaoService configuracoes;
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired NotificacaoRepository notificacoes;
  @Autowired MockMvc mvc;

  private Usuario usuario(String email, Usuario.Role role) {
    var u = new Usuario(); u.setNome("Pessoa " + email); u.setEmail(email); u.setSenha("hashed-test");
    u.setRole(role); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private Produto produto() {
    var p = new Produto(); p.setNome("Headset teste"); p.setPreco(BigDecimal.TEN); p.setEstoque(3);
    return produtos.saveAndFlush(p);
  }

  @Test
  void customerAsksStoreAnswersAndAnswerIsPublicWithoutAuthor() throws Exception {
    var admin = usuario("qa-admin@example.test", Usuario.Role.ADMIN);
    var cliente = usuario("qa-cliente@example.test", Usuario.Role.CLIENTE);
    var p = produto();
    String url = "/api/store/products/" + p.getId() + "/questions";
    String body = "{\"pergunta\":\"Funciona no PS5 sem adaptador?\",\"chave\":\"question-key-01\"}";

    mvc.perform(post(url).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().is4xxClientError());
    for (int i = 0; i < 2; i++)
      mvc.perform(post(url).with(user(cliente.getEmail()).roles("CLIENTE")).with(csrf())
              .contentType(MediaType.APPLICATION_JSON).content(body))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.minhasPendentes.length()").value(1));
    mvc.perform(get(url)).andExpect(status().isOk())
        .andExpect(jsonPath("$.respondidas.length()").value(0))
        .andExpect(jsonPath("$.minhasPendentes.length()").value(0));
    assertEquals(1, perguntas.totalPendentes());
    assertTrue(notificacoes.findTop30ByUsuarioIdOrderByIdDesc(admin.getId()).stream()
        .anyMatch(n -> n.titulo.startsWith("Nova pergunta")));

    mvc.perform(get("/admin/perguntas").with(user(admin.getEmail()).roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(
            org.hamcrest.Matchers.containsString("Funciona no PS5 sem adaptador?")));
    mvc.perform(get("/admin/perguntas").with(user(cliente.getEmail()).roles("CLIENTE"))).andExpect(status().isForbidden());
    Long id = perguntas.pendentes().get(0).pergunta().id;
    perguntas.responder(id, "Sim, funciona direto pela USB.", admin.getEmail());
    perguntas.responder(id, "Sim, funciona direto pela USB-C.", admin.getEmail());
    assertEquals(1, notificacoes.findTop30ByUsuarioIdOrderByIdDesc(cliente.getId()).stream()
        .filter(n -> n.titulo.equals("Sua pergunta foi respondida")).count(), "avisa só na primeira resposta");

    String publico = mvc.perform(get(url)).andExpect(status().isOk())
        .andExpect(jsonPath("$.respondidas[0].resposta").value("Sim, funciona direto pela USB-C."))
        .andReturn().getResponse().getContentAsString();
    assertFalse(publico.contains(cliente.getEmail()));
    assertFalse(publico.contains(cliente.getNome()));
    assertFalse(publico.contains(admin.getEmail()));

    perguntas.ocultar(id, admin.getEmail());
    mvc.perform(get(url)).andExpect(jsonPath("$.respondidas.length()").value(0));
  }

  @Test
  void questionsAreValidatedAndLimitedPerCustomer() {
    var cliente = usuario("qa-limite@example.test", Usuario.Role.CLIENTE);
    var p = produto();
    assertThrows(IllegalArgumentException.class, () -> perguntas.perguntar(p.getId(), cliente.getEmail(), "curta", "question-key-x0"));
    for (int i = 1; i <= configuracoes.loja().perguntasMaxPendentes; i++)
      perguntas.perguntar(p.getId(), cliente.getEmail(), "Pergunta número " + i + " sobre o produto", "question-key-x" + i);
    assertThrows(IllegalStateException.class,
        () -> perguntas.perguntar(p.getId(), cliente.getEmail(), "Mais uma pergunta sobre o produto", "question-key-x9"));
    p.setAtivo(false); produtos.saveAndFlush(p);
    var outro = usuario("qa-outro@example.test", Usuario.Role.CLIENTE);
    assertThrows(com.paulo.ecommerce.exception.RecursoNaoEncontradoException.class,
        () -> perguntas.perguntar(p.getId(), outro.getEmail(), "Ainda está disponível para compra?", "question-key-y1"));
  }
}
