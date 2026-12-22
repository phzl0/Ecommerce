package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.model.PasseProgressoUsuario;
import com.paulo.ecommerce.model.PasseRecompensaNivel;
import com.paulo.ecommerce.model.PasseRecompensaResgate;
import com.paulo.ecommerce.model.PasseTemporada;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.RecompensaOpcao;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseRecompensaNivelRepository;
import com.paulo.ecommerce.repository.PasseRecompensaResgateRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.RecompensaOpcaoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.BauService;
import com.paulo.ecommerce.service.FimTemporadaService;
import com.paulo.ecommerce.service.PasseService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Etapa 4: no fim da temporada, prêmios liberados e não resgatados vão sozinhos para o Baú. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
class FimTemporadaBauIntegrationTest {
  @Autowired FimTemporadaService fimTemporada;
  @Autowired BauService bau;
  @Autowired PasseService passe;
  @Autowired PasseTemporadaRepository temporadas;
  @Autowired PasseRecompensaNivelRepository recompensas;
  @Autowired PasseRecompensaResgateRepository resgates;
  @Autowired PasseProgressoUsuarioRepository progressos;
  @Autowired RecompensaOpcaoRepository opcoes;
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;

  @Test
  void unclaimedRewardsGoToTheChestOnceAndPhysicalOnesAreChosenThere() {
    var t = temporadaEncerrada();
    var u = cliente();
    var jaPego = recompensa(t, 1, false, "Badge");
    var fisico = recompensa(t, 2, false, "Fisico");
    var premium = recompensa(t, 2, true, "Tema"); // sem Premium: não vai para o Baú
    var alto = recompensa(t, 3, false, "Avatar"); // nível não alcançado
    var esgotado = produto(0);
    var comEstoque = produto(5);
    opcao(fisico, esgotado);
    opcao(fisico, comEstoque);
    progresso(u, t, 200);
    var anterior = new PasseRecompensaResgate();
    anterior.setUsuario(u);
    anterior.setTemporada(t);
    anterior.setRecompensa(jaPego);
    anterior.setCodigoEntrega("LC-" + UUID.randomUUID());
    resgates.saveAndFlush(anterior);

    assertEquals(1, fimTemporada.fechar(t.getId()));
    assertEquals(0, fimTemporada.fechar(t.getId())); // uma vez só
    assertNotNull(temporadas.findById(t.getId()).orElseThrow().getBauFechadoEm());

    var guardadas = resgates.findByUsuarioIdAndTemporadaId(u.getId(), t.getId());
    assertEquals(2, guardadas.size());
    assertTrue(guardadas.stream().anyMatch(r -> r.getRecompensa().getId().equals(fisico.getId()) && r.isAutomatico()));
    assertTrue(guardadas.stream().noneMatch(r -> r.getRecompensa().getId().equals(premium.getId())
        || r.getRecompensa().getId().equals(alto.getId())));

    Map<String, Object> item = bau.listar(u.getEmail()).get(0);
    assertEquals("ESCOLHER", item.get("estado"));
    assertEquals(false, item.get("podeSolicitar"));
    assertEquals(2, ((List<?>) item.get("escolhas")).size());
    Long itemId = (Long) item.get("id");

    assertThrows(IllegalStateException.class, () -> bau.escolher(u.getEmail(), itemId, esgotado.getId()));
    assertThrows(IllegalArgumentException.class, () -> bau.escolher(u.getEmail(), itemId, 999_999L));
    bau.escolher(u.getEmail(), itemId, comEstoque.getId());
    assertThrows(IllegalStateException.class, () -> bau.escolher(u.getEmail(), itemId, comEstoque.getId()));

    item = bau.listar(u.getEmail()).get(0);
    assertEquals(true, item.get("podeSolicitar"));
    assertEquals(4, produtos.findById(comEstoque.getId()).orElseThrow().getEstoque()); // reservado na escolha
  }

  @Test
  void otherCustomersCannotChooseAndRunningSeasonsAreNotClosed() {
    var t = temporadaEncerrada();
    var dono = cliente();
    var fisico = recompensa(t, 1, false, "Fisico");
    var p = produto(3);
    opcao(fisico, p);
    progresso(dono, t, 100);
    fimTemporada.fechar(t.getId());
    Long itemId = (Long) bau.listar(dono.getEmail()).get(0).get("id");


    bau.conceder(dono.getId(), "VIP-teste", "Selo Bronze", null); // item fora do passe na mesma lista
    var lista = bau.listar(dono.getEmail());
    assertEquals(2, lista.size());
    assertEquals("NO_BAU", lista.get(0).get("estado"));

    var outro = cliente();
    assertThrows(org.springframework.security.access.AccessDeniedException.class,
        () -> bau.escolher(outro.getEmail(), itemId, p.getId()));
    bau.conceder(outro.getId(), "VIP-teste", "Selo Bronze", null); // só um selo VIP, nada a escolher
    assertEquals("NO_BAU", bau.listar(outro.getEmail()).get(0).get("estado"));

    passe.garantirPasseAtual();
    var mes = YearMonth.now();
    var atual = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    assertThrows(IllegalStateException.class, () -> fimTemporada.fechar(atual.getId()));
  }

  private PasseTemporada temporadaEncerrada() {
    var t = new PasseTemporada();
    var r = ThreadLocalRandom.current();
    t.setAno(3000 + r.nextInt(6000));
    t.setMes(1 + r.nextInt(12));
    t.setSlug("teste-fim-" + UUID.randomUUID());
    t.setNome("Temporada de teste");
    t.setTotalNiveis(3);
    t.setXpPorNivel(100);
    t.setAtiva(false);
    t.setInicioEm(LocalDate.now().minusDays(32));
    t.setFimEm(LocalDate.now().minusDays(2));
    return temporadas.saveAndFlush(t);
  }

  private PasseRecompensaNivel recompensa(PasseTemporada t, int nivel, boolean premium, String tipo) {
    var r = new PasseRecompensaNivel();
    r.setTemporada(t);
    r.setNivel(nivel);
    r.setPremium(premium);
    r.setTitulo("Prêmio " + tipo + " " + nivel);
    r.setDescricao("Teste");
    r.setTipoDigital(tipo);
    r.setCodigo("T-" + UUID.randomUUID());
    return recompensas.saveAndFlush(r);
  }

  private Produto produto(int estoque) {
    var p = new Produto();
    p.setNome("Prêmio físico " + UUID.randomUUID());
    p.setPreco(BigDecimal.TEN);
    p.setTipo(Produto.Tipo.FISICO);
    p.setEstoque(estoque);
    return produtos.saveAndFlush(p);
  }

  private void opcao(PasseRecompensaNivel r, Produto p) {
    var o = new RecompensaOpcao();
    o.recompensa = r;
    o.produto = p;
    opcoes.saveAndFlush(o);
  }

  private void progresso(Usuario u, PasseTemporada t, int xp) {
    var p = new PasseProgressoUsuario();
    p.setUsuario(u);
    p.setTemporada(t);
    p.setXpTotal(xp);
    p.setNivelAtual(xp / t.getXpPorNivel());
    progressos.saveAndFlush(p);
  }

  private Usuario cliente() {
    var u = new Usuario();
    u.setNome("Cliente Baú");
    u.setEmail("bau-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    return usuarios.saveAndFlush(u);
  }
}
