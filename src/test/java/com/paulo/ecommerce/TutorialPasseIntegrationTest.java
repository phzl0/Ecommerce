package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.PasseService;
import com.paulo.ecommerce.service.TutorialPasseService;
import java.time.YearMonth;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tutorial do passe (etapa 6): aparece até a conta concluir ou pular; as duas saídas dão o mesmo bônus,
 * uma única vez, mesmo com dois cliques ao mesmo tempo. Sem @Transactional: cada chamada tem a sua.
 */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class TutorialPasseIntegrationTest {
  @Autowired PasseService passe;
  @Autowired TutorialPasseService tutorial;
  @Autowired UsuarioRepository usuarios;
  @Autowired PasseTemporadaRepository temporadas;
  @Autowired PasseProgressoUsuarioRepository progressos;
  @Autowired PasseXpHistoricoRepository historico;
  @Autowired MockMvc mvc;

  private Usuario cliente() {
    passe.garantirPasseAtual();
    var u = new Usuario();
    u.setNome("Cliente tutorial");
    u.setEmail("tutorial-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private int xp(Usuario u) {
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    return progressos.findByUsuarioIdAndTemporadaId(u.getId(), temporada.getId()).orElseThrow().getXpTotal();
  }

  private long bonusNoHistorico(Usuario u) {
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    return historico.findByUsuarioIdAndTemporadaId(u.getId(), temporada.getId()).stream()
        .filter(h -> h.getReferencia().equals("TUTORIAL-PASSE")).count();
  }

  @Test
  void skippingGivesTheBonusOnceAndHidesTheTutorial() {
    var u = cliente();
    var antes = passe.carregarDashboard(u.getEmail());
    assertNotNull(antes.tutorial(), "Conta nova vê o tutorial");
    assertEquals(6, antes.tutorial().passos().size());
    assertEquals(5000, antes.tutorial().bonusXp());
    assertEquals("passe", antes.tutorial().passos().get(0).chave());
    int xpAntes = antes.xpTotal();

    var pulou = tutorial.encerrar(u.getEmail(), false, 2);
    assertTrue(pulou.creditado());
    assertEquals(5000, pulou.xp());
    var depois = passe.carregarDashboard(u.getEmail());
    assertNull(depois.tutorial(), "Depois de pular, o tutorial não volta");
    assertEquals(xpAntes + 5000, depois.xpTotal());
    assertTrue(depois.historico().stream().anyMatch(h -> h.descricao().equals("Bônus do tutorial do passe")));

    var salvo = usuarios.findById(u.getId()).orElseThrow();
    assertEquals("PULADO", salvo.getTutorialPasseResultado());
    assertEquals(2, salvo.getTutorialPassePasso().intValue());
    assertNotNull(salvo.getTutorialPasseEm());

    var deNovo = tutorial.encerrar(u.getEmail(), true, 6);
    assertFalse(deNovo.creditado(), "O bônus não se repete");
    assertEquals(0, deNovo.xp());
    assertEquals(xpAntes + 5000, xp(u));
    assertEquals("PULADO", usuarios.findById(u.getId()).orElseThrow().getTutorialPasseResultado());
  }

  @Test
  void finishingRecordsAllStepsAndAnInvalidStepIsClamped() {
    var u = cliente();
    var concluiu = tutorial.encerrar(u.getEmail(), true, -5);
    assertTrue(concluiu.creditado());
    var salvo = usuarios.findById(u.getId()).orElseThrow();
    assertEquals("CONCLUIDO", salvo.getTutorialPasseResultado());
    assertEquals(6, salvo.getTutorialPassePasso().intValue());

    var outro = cliente();
    tutorial.encerrar(outro.getEmail(), false, 99);
    assertEquals(6, usuarios.findById(outro.getId()).orElseThrow().getTutorialPassePasso().intValue());
  }

  @Test
  void twoSimultaneousClicksCreditOnce() throws Exception {
    var u = cliente();
    var largada = new CountDownLatch(1);
    var execucao = Executors.newFixedThreadPool(4);
    var resultados = java.util.stream.IntStream.range(0, 4)
        .mapToObj(i -> execucao.submit(() -> { largada.await(); return tutorial.encerrar(u.getEmail(), i % 2 == 0, 3); }))
        .toList();
    largada.countDown();
    int creditados = 0;
    for (var resultado : resultados) if (resultado.get(30, TimeUnit.SECONDS).creditado()) creditados++;
    execucao.shutdown();
    assertEquals(1, creditados, "Só um dos cliques credita");
    assertEquals(1, bonusNoHistorico(u));
    assertEquals(5000, xp(u));
  }

  @Test
  void endpointNeedsALoggedInCustomerAndCsrf() throws Exception {
    var u = cliente();
    String corpo = "{\"concluido\":true,\"passo\":6}";
    mvc.perform(post("/api/pass/tutorial").contentType(MediaType.APPLICATION_JSON).content(corpo).with(csrf()))
        .andExpect(status().is4xxClientError());
    mvc.perform(post("/api/pass/tutorial").contentType(MediaType.APPLICATION_JSON).content(corpo)
            .with(user(u.getEmail()).roles("CLIENTE")))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/pass/tutorial").contentType(MediaType.APPLICATION_JSON).content(corpo)
            .with(user(u.getEmail()).roles("CLIENTE")).with(csrf()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditado").value(true))
        .andExpect(jsonPath("$.xp").value(5000));
    assertEquals(5000, xp(u));
  }
}
