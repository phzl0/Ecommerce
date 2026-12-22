package com.paulo.ecommerce;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.PasseService;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Etapa 8: perfil público, nome de exibição, molduras por nível e "Ver perfil" nas avaliações. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@org.springframework.test.context.ActiveProfiles("local")
@AutoConfigureMockMvc
class PerfilPublicoIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired AvaliacaoRepository avaliacoes;
  @Autowired PasseService passe;
  @Autowired PasseTemporadaRepository temporadas;
  @Autowired PasseProgressoUsuarioRepository progressos;
  @Autowired NotificacaoRepository notificacoes;

  private Usuario cliente(String nome) {
    var u = new Usuario();
    u.setNome(nome);
    u.setEmail("perfil-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private void nivel(Usuario u, int nivel) {
    passe.garantirPasseAtual();
    var mes = YearMonth.now();
    var p = new PasseProgressoUsuario();
    p.setUsuario(u);
    p.setTemporada(temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow());
    p.setXpTotal(nivel * 100);
    p.setNivelAtual(nivel);
    progressos.saveAndFlush(p);
  }

  private String salvar(Usuario u, String json) throws Exception {
    return mvc.perform(put("/api/account/perfil-publico").with(user(u.getEmail()).roles("CLIENTE")).with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content(json)).andReturn().getResponse().getContentAsString();
  }

  @Test
  void publicProfileShowsOnlyGameDataAndCanBeHidden() throws Exception {
    var u = cliente("Marina Souza Lima");
    String codigo = u.getPerfilCodigo();
    assertTrue(codigo.matches("[a-z0-9]{10}"));

    mvc.perform(get("/api/store/jogadores/" + codigo)).andExpect(status().isOk())
        .andExpect(jsonPath("$.nome").value("Marina L."))
        .andExpect(jsonPath("$.moldura").value("bronze"))
        .andExpect(content().string(not(containsString(u.getEmail()))))
        .andExpect(content().string(not(containsString("Souza"))));

    mvc.perform(put("/api/account/perfil-publico").with(user(u.getEmail()).roles("CLIENTE")).with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content("{\"nomeExibicao\":\"p0rr4 total\"}"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("não pode ser usado")));
    salvar(u, "{\"nomeExibicao\":\"MariGamer\"}");
    mvc.perform(get("/api/store/jogadores/" + codigo)).andExpect(jsonPath("$.nome").value("MariGamer"))
        .andExpect(jsonPath("$.inicial").value("M"));

    salvar(u, "{\"publico\":false}");
    mvc.perform(get("/api/store/jogadores/" + codigo)).andExpect(status().isNotFound());
    assertEquals("MariGamer", usuarios.findById(u.getId()).orElseThrow().getNomeExibicao(), "esconder não apaga o nome");

    mvc.perform(get("/api/store/jogadores/naoexiste99")).andExpect(status().isNotFound());
    mvc.perform(get("/api/store/jogadores/../../x")).andExpect(status().is4xxClientError());
    mvc.perform(get("/jogador/" + codigo)).andExpect(status().isOk())
        .andExpect(content().string(containsString("noindex")));
  }

  @Test
  void framesUnlockByHighestPassLevelAndCannotBeForced() throws Exception {
    var u = cliente("Rafa Teste");
    assertTrue(salvar(u, "{\"moldura\":\"prata\"}").contains("libera no nível 10"));
    nivel(u, 20);
    String meu = salvar(u, "{\"moldura\":\"prata\"}");
    assertTrue(meu.contains("\"moldura\":\"prata\""), meu);
    salvar(u, "{\"moldura\":\"\"}");
    mvc.perform(get("/api/store/jogadores/" + u.getPerfilCodigo()))
        .andExpect(jsonPath("$.moldura").value("runas"))
        .andExpect(jsonPath("$.molduras", hasSize(3)))
        .andExpect(jsonPath("$.nivelMaximo").value(20));
    assertTrue(salvar(u, "{\"moldura\":\"dragao\"}").contains("Moldura inválida"));
  }

  @Test
  void reviewsLinkToThePublicProfileWithTheFrameUnlessHidden() throws Exception {
    var p = new Produto(); p.setNome("Mouse perfil"); p.setMarca("LEVEL"); p.setPreco(new BigDecimal("99.90"));
    p.setEstoque(5); p.setTipo(Produto.Tipo.FISICO); produtos.saveAndFlush(p);
    var aberto = cliente("Lia Prado");
    var escondido = cliente("Caio Reis");
    nivel(aberto, 30);
    salvar(aberto, "{\"nomeExibicao\":\"LiaPro\"}");
    salvar(escondido, "{\"publico\":false}");
    for (var autor : new Usuario[] {aberto, escondido}) {
      var a = new Avaliacao(); a.setUsuario(autor); a.setProduto(p); a.setNota(5); a.setComentario("Muito bom"); avaliacoes.saveAndFlush(a);
    }
    mvc.perform(get("/api/store/products/" + p.getId() + "/reviews"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.itens[?(@.autor == 'LiaPro')].perfil").value(aberto.getPerfilCodigo()))
        .andExpect(jsonPath("$.itens[?(@.autor == 'LiaPro')].moldura").value("coroa"))
        .andExpect(jsonPath("$.itens[?(@.autor == 'Caio R.')].perfil").value(contains(nullValue())));
  }

  @Test
  void staffProfilesNeverShowAndAdminCanRemoveAnImproperName() throws Exception {
    var equipe = cliente("Pessoa Da Equipe");
    equipe.setRole(Usuario.Role.ATENDIMENTO);
    usuarios.saveAndFlush(equipe);
    mvc.perform(get("/api/store/jogadores/" + equipe.getPerfilCodigo())).andExpect(status().isNotFound());

    var u = cliente("Nome Impróprio");
    salvar(u, "{\"nomeExibicao\":\"Escapou Do Filtro\"}");
    mvc.perform(post("/admin/clientes/" + u.getId() + "/nome-exibicao/remover").with(user("ops@example.test").roles("OPERACAO")).with(csrf()))
        .andExpect(status().isForbidden());
    mvc.perform(post("/admin/clientes/" + u.getId() + "/nome-exibicao/remover").with(user("admin@level.local").roles("ADMIN")).with(csrf()))
        .andExpect(status().is3xxRedirection());
    assertNull(usuarios.findById(u.getId()).orElseThrow().getNomeExibicao());
    assertTrue(notificacoes.findAll().stream().anyMatch(n -> u.getId().equals(n.usuarioId) && n.titulo.contains("Nome de exibição")));
    mvc.perform(get("/admin/clientes/" + u.getId() + "/jogo").with(user("admin@level.local").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(content().string(containsString("Perfil público")))
        .andExpect(content().string(containsString("/jogador/" + u.getPerfilCodigo())));
  }
}
