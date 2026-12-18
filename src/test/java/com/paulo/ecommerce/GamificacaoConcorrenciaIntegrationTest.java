package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.model.PasseAcaoTipo;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PasseEventoRepository;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.PasseService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Riscos 17 e 18 do CLAUDE.md: ganhos de XP ao mesmo tempo não se perdem e a mesma ação repetida
 * ao mesmo tempo conta uma vez, sem erro. Sem @Transactional: cada chamada precisa da sua própria
 * transação, como numa requisição de verdade.
 */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
class GamificacaoConcorrenciaIntegrationTest {
  @Autowired PasseService passe;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired PasseTemporadaRepository temporadas;
  @Autowired PasseProgressoUsuarioRepository progressos;
  @Autowired PasseXpHistoricoRepository historico;
  @Autowired PasseEventoRepository eventos;
  @Autowired com.paulo.ecommerce.service.PasseResumoService resumos;

  @Test
  void simultaneousGainsAreAllCountedAndRepeatedActionsCountOnce() throws Exception {
    passe.garantirPasseAtual();
    var u = new Usuario();
    u.setNome("Cliente corrida");
    u.setEmail("corrida-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    usuarios.saveAndFlush(u);
    var p = new Produto();
    p.setNome("Produto corrida");
    p.setPreco(BigDecimal.TEN);
    p.setEstoque(5);
    produtos.saveAndFlush(p);

    long base = System.nanoTime() % 1_000_000_000L;
    List<Callable<Void>> tarefas = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      long pedido = base + i;
      tarefas.add(() -> { passe.registrarXpCompraAprovada(u.getEmail(), pedido, new BigDecimal("100")); return null; });
      tarefas.add(() -> { passe.registrarAcaoNavegador(u.getEmail(), PasseAcaoTipo.VIEW_PRODUCT, "product-" + p.getId()); return null; });
      tarefas.add(() -> { passe.registrarAcaoNavegador(u.getEmail(), PasseAcaoTipo.CHECKIN, null); return null; });
    }

    var largada = new CountDownLatch(1);
    var execucao = Executors.newFixedThreadPool(8);
    var resultados = tarefas.stream().map(t -> execucao.submit(() -> { largada.await(); return t.call(); })).toList();
    largada.countDown();
    for (var resultado : resultados) resultado.get(30, TimeUnit.SECONDS); // falha se alguma lançou erro
    execucao.shutdown();

    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    var ganhos = historico.findByUsuarioIdAndTemporadaId(u.getId(), temporada.getId());
    assertEquals(6, ganhos.stream().filter(h -> h.getReferencia().startsWith("PURCHASE-")).count(), "Cada compra entra uma vez");
    int soma = ganhos.stream().filter(h -> !h.isEstornado()).mapToInt(h -> h.getXpGanho()).sum();
    int teto = temporada.getTotalNiveis() * temporada.getXpPorNivel();
    var progresso = progressos.findByUsuarioIdAndTemporadaId(u.getId(), temporada.getId()).orElseThrow();
    assertEquals(Math.min(teto, soma), progresso.getXpTotal(), "Nenhum ganho simultâneo se perdeu");

    LocalDate hoje = LocalDate.now();
    assertTrue(eventos.existsByUsuarioIdAndDiaAndAcaoAndReferencia(u.getId(), hoje, PasseAcaoTipo.VIEW_PRODUCT, "produto-" + p.getId()));
    assertEquals(1, eventos.findAll().stream()
        .filter(e -> e.usuarioId.equals(u.getId()) && e.acao == PasseAcaoTipo.VIEW_PRODUCT).count(), "Ver o mesmo produto conta uma vez");
    assertEquals(1, eventos.findAll().stream()
        .filter(e -> e.usuarioId.equals(u.getId()) && e.acao == PasseAcaoTipo.CHECKIN).count(), "Check-in conta uma vez por dia");

    // A barra de nível do cabeçalho mostra o mesmo progresso, sem registrar nada.
    var resumo = resumos.resumo(u.getEmail());
    assertTrue(resumo.ativo());
    assertEquals(progresso.getXpTotal(), resumo.xpTotal());
    assertEquals(Math.max(1, Math.min(temporada.getTotalNiveis(), progresso.getXpTotal() / temporada.getXpPorNivel())), resumo.nivel());
    assertEquals(resumo, resumos.resumo(u.getEmail()));
    // O passe informa o último dia da temporada (contagem regressiva).
    assertEquals(temporada.getFimEm(), passe.carregarDashboard(u.getEmail()).temporadaFim());
  }
}
