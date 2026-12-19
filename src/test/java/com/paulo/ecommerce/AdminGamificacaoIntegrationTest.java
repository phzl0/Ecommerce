package com.paulo.ecommerce;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.model.GamificacaoAjuste.Tipo;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.PasseRecompensaNivelRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.AjusteGamificacaoService;
import com.paulo.ecommerce.service.FidelidadeService;
import com.paulo.ecommerce.service.PasseService;
import com.paulo.ecommerce.service.TemporadaEditorService;
import com.paulo.ecommerce.service.TutorialPasse;
import com.paulo.ecommerce.service.TutorialPasseService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Etapa 7: ajuste manual de XP/VIP com motivo, ver como cliente, tutorial, destaque e calendário no admin. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class AdminGamificacaoIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired PasseService passe;
  @Autowired AjusteGamificacaoService ajustes;
  @Autowired FidelidadeService fidelidade;
  @Autowired UsuarioRepository usuarios;
  @Autowired TutorialPasse tutorial;
  @Autowired TutorialPasseService tutorialServico;
  @Autowired TemporadaEditorService editor;
  @Autowired PasseTemporadaRepository temporadas;
  @Autowired PasseRecompensaNivelRepository premios;
  @Autowired EventoSemanalRepository eventos;

  private Usuario cliente() {
    passe.garantirPasseAtual();
    var u = new Usuario();
    u.setNome("Cliente ajuste");
    u.setEmail("ajuste-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private int xp(Usuario u) {
    return passe.carregarDashboard(u.getEmail()).xpTotal();
  }

  @Test
  void xpAdjustmentNeedsAReasonStaysWithinLimitsAndShowsToTheCustomer() {
    var u = cliente();
    assertThrows(IllegalArgumentException.class, () -> ajustes.ajustar(u.getId(), Tipo.XP, 50, "abc", "dono@example.test"));
    assertThrows(IllegalArgumentException.class, () -> ajustes.ajustar(u.getId(), Tipo.XP, 0, "motivo válido", "dono@example.test"));
    assertThrows(IllegalArgumentException.class, () -> ajustes.ajustar(u.getId(), null, 10, "motivo válido", "dono@example.test"));

    var mais = ajustes.ajustar(u.getId(), Tipo.XP, 150, "Missão não contou por falha", "dono@example.test");
    assertEquals(150, mais.quantidade);
    var painel = passe.carregarDashboard(u.getEmail());
    assertEquals(150, painel.xpTotal());
    assertTrue(painel.historico().stream().anyMatch(h -> h.descricao().equals("Ajuste da loja") && h.xpGanho() == 150),
        "O cliente vê o ajuste, sem o motivo");
    assertTrue(painel.historico().stream().noneMatch(h -> h.descricao().contains("falha")));

    // Retirar mais do que existe para em zero, e o registro guarda só o que valeu.
    var menos = ajustes.ajustar(u.getId(), Tipo.XP, -500, "Correção de XP duplicado", "dono@example.test");
    assertEquals(-150, menos.quantidade);
    assertEquals(0, xp(u));
    assertThrows(IllegalStateException.class, () -> ajustes.ajustar(u.getId(), Tipo.XP, -1, "Nada para retirar", "dono@example.test"));

    // Ganhos depois do ajuste continuam inteiros, também quando o XP é recalculado do histórico.
    passe.registrarXpCompraAprovada(u.getEmail(), System.nanoTime() % 1_000_000_000L, new BigDecimal("100"));
    int depoisDaCompra = xp(u);
    assertTrue(depoisDaCompra > 0);
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    passe.recalcularXp(usuarios.findById(u.getId()).orElseThrow(), temporada);
    assertEquals(depoisDaCompra, xp(u));
    assertEquals(2, ajustes.recentes(u.getId()).size(), "Só os dois ajustes válidos ficaram registrados");
  }

  @Test
  void vipAdjustmentNeverLeavesANegativeBalance() {
    var u = cliente();
    ajustes.ajustar(u.getId(), Tipo.VIP, 200, "Bônus de atendimento", "dono@example.test");
    assertEquals(200L, fidelidade.saldo(u.getId()));
    var menos = ajustes.ajustar(u.getId(), Tipo.VIP, -500, "Pontos de pedido fraudado", "dono@example.test");
    assertEquals(-200, menos.quantidade);
    assertEquals(0L, fidelidade.saldo(u.getId()));
    assertThrows(IllegalStateException.class, () -> ajustes.ajustar(u.getId(), Tipo.VIP, -10, "Sem saldo para retirar", "dono@example.test"));
    var historico = (java.util.List<?>) fidelidade.perfil(u.getEmail()).get("historico");
    assertEquals(2, historico.size(), "O cliente vê os dois ajustes");
  }

  @Test
  void onlyTheOwnerAdjustsButSupportCanSeeAsTheCustomer() throws Exception {
    var u = cliente();
    String rota = "/admin/clientes/" + u.getId();
    mvc.perform(post(rota + "/ajuste").with(user("a@example.test").roles("ATENDIMENTO")).with(csrf())
            .param("tipo", "XP").param("quantidade", "100").param("motivo", "Tentativa do atendimento"))
        .andExpect(status().isForbidden());
    mvc.perform(get(rota + "/jogo").with(user("a@example.test").roles("ATENDIMENTO")))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Ver como cliente")))
        .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Registrar ajuste"))));
    mvc.perform(get(rota + "/jogo").with(user("cliente@example.test").roles("CLIENTE"))).andExpect(status().isForbidden());

    mvc.perform(post(rota + "/ajuste").with(user("dono@example.test").roles("ADMIN")).with(csrf())
            .param("tipo", "XP").param("quantidade", "120").param("motivo", "Compensação por erro no check-in"))
        .andExpect(status().is3xxRedirection());
    assertEquals(120, xp(u));
    mvc.perform(get(rota + "/jogo").with(user("dono@example.test").roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Registrar ajuste")))
        .andExpect(content().string(containsString("Compensação por erro no check-in")))
        .andExpect(content().string(containsString("Ajuste da loja")));
  }

  @Test
  void tutorialTextsAreEditableAndThePanelCountsResults() throws Exception {
    var antes = tutorial.painel();
    var pulou = cliente();
    tutorialServico.encerrar(pulou.getEmail(), false, 3);
    var concluiu = cliente();
    tutorialServico.encerrar(concluiu.getEmail(), true, 6);
    var painel = tutorial.painel();
    assertEquals(antes.pularam() + 1, painel.pularam());
    assertEquals(antes.concluiram() + 1, painel.concluiram());
    assertEquals(7, painel.funil().size(), "Convite + 6 passos");

    String original = tutorial.passos().get(0).titulo();
    try {
      mvc.perform(post("/admin/tutorial/passe").with(user("dono@example.test").roles("ADMIN")).with(csrf())
              .param("titulo", "Bem-vindo ao passe").param("texto", "Cada nível libera um prêmio novo para você."))
          .andExpect(status().is3xxRedirection());
      var novo = cliente();
      assertEquals("Bem-vindo ao passe", passe.carregarDashboard(novo.getEmail()).tutorial().passos().get(0).titulo());
      assertThrows(IllegalArgumentException.class, () -> tutorial.salvar("passe", "ok", "curto", "dono@example.test"));
      mvc.perform(get("/admin/tutorial").with(user("dono@example.test").roles("ADMIN")))
          .andExpect(status().isOk()).andExpect(content().string(containsString("Onde quem pulou parou")));
      mvc.perform(get("/admin/tutorial").with(user("a@example.test").roles("ATENDIMENTO"))).andExpect(status().isForbidden());
    } finally {
      tutorial.salvar("passe", original, "Cada temporada tem 30 níveis. Quanto mais XP, mais alto você chega e mais prêmios libera.", "teste");
    }
  }

  @Test
  void adminChosenHighlightWinsOverTheAutomaticOne() {
    passe.garantirPasseAtual();
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    var premio = premios.findByTemporadaIdOrderByNivelAsc(temporada.getId()).stream()
        .filter(r -> !"Fisico".equals(r.getTipoDigital())).findFirst().orElseThrow();
    var u = cliente();
    try {
      editor.destaque(temporada.getId(), premio.getId(), "lendario");
      assertEquals("lendario", passe.carregarDashboard(u.getEmail()).niveis().stream()
          .filter(n -> n.recompensaId() == premio.getId()).findFirst().orElseThrow().destaque());
      assertThrows(IllegalArgumentException.class, () -> editor.destaque(temporada.getId(), premio.getId(), "dourado"));
    } finally {
      editor.destaque(temporada.getId(), premio.getId(), "");
    }
    assertNotEquals("lendario", passe.carregarDashboard(u.getEmail()).niveis().stream()
        .filter(n -> n.recompensaId() == premio.getId()).findFirst().orElseThrow().destaque());
  }

  @Test
  void calendarShowsEventsOfTheMonthAndOnlyTheOwnerOpensIt() throws Exception {
    var e = new EventoSemanal();
    e.titulo = "Maratona do calendário";
    e.descricao = "Evento de teste";
    e.inicio = LocalDateTime.now().withDayOfMonth(1).withHour(10);
    e.fim = e.inicio.plusDays(2);
    e.multiplicador = 3;
    e.limiteXp = 500;
    e.metaXp = 100;
    e.minimoCompra = BigDecimal.ZERO;
    e.selo = "Selo calendário";
    eventos.save(e);
    try {
      mvc.perform(get("/admin/calendario").param("mes", YearMonth.now().toString()).with(user("dono@example.test").roles("ADMIN")))
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("Maratona do calendário")))
          .andExpect(content().string(containsString("3× XP")));
      mvc.perform(get("/admin/calendario").param("mes", "isso-nao").with(user("dono@example.test").roles("ADMIN")))
          .andExpect(status().isOk());
      mvc.perform(get("/admin/calendario").with(user("o@example.test").roles("OPERACAO"))).andExpect(status().isForbidden());
    } finally {
      eventos.delete(e);
    }
  }
}
