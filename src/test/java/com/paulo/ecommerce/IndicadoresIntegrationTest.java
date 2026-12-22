package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.IndicadoresService;
import com.paulo.ecommerce.service.IndicadoresService.Indicadores;
import com.paulo.ecommerce.service.PasseService;
import com.paulo.ecommerce.service.PedidoService;
import com.paulo.ecommerce.service.RelatorioService.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IndicadoresIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired IndicadoresService indicadores;
  @Autowired PasseService passes;
  @Autowired PedidoService pedidos;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired PagamentoRepository pagamentos;
  @Autowired PasseTemporadaRepository temporadas;
  @Autowired PasseXpHistoricoRepository historico;
  @Autowired PasseEventoRepository acoes;
  @Autowired EventoSemanalRepository eventos;
  @Autowired EventoResgateRepository resgates;

  private Usuario cliente(String email) {
    var u = new Usuario();
    u.setNome("Cliente indicadores");
    u.setEmail(email);
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private Produto produto(Produto.Tipo tipo) {
    var p = new Produto();
    p.setNome("Indicador " + UUID.randomUUID());
    p.setPreco(new BigDecimal("50.00"));
    p.setEstoque(20);
    p.setTipo(tipo);
    return produtos.saveAndFlush(p);
  }

  private void xpGratuito(Usuario u, PasseTemporada t, int xp) {
    var h = new PasseXpHistorico();
    h.setUsuario(u);
    h.setTemporada(t);
    h.setOrigemTipo(PasseOrigemXpTipo.MISSION);
    h.setReferencia("teste-" + UUID.randomUUID());
    h.setXpGanho(xp);
    h.setDescricao("Missão de teste");
    historico.saveAndFlush(h);
  }

  private void viu(Usuario u, Produto p) {
    var e = new PasseEvento();
    e.usuarioId = u.getId();
    e.dia = LocalDate.now();
    e.acao = PasseAcaoTipo.VIEW_PRODUCT;
    e.referencia = "produto-" + p.getId();
    acoes.saveAndFlush(e);
  }

  private Pedido comprar(Usuario u, Produto p, boolean pagar) {
    var f = new CheckoutForm();
    f.setNomeDestinatario("Cliente"); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var pedido = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)),
        UUID.randomUUID().toString());
    if (pagar) {
      var pg = new Pagamento(); pg.setPedido(pedido); pg.setStatus(Pagamento.StatusPagamento.APROVADO);
      pg.setValor(pedido.getTotal()); pg.setMetodo(Pagamento.MetodoPagamento.PIX);
      pagamentos.saveAndFlush(pg); pedido.setPagamento(pg);
      pedidos.atualizarStatus(pedido.getId(), Pedido.Status.CONFIRMADO);
    }
    return pedido;
  }

  private Indicadores medir() {
    // "hoje" 91 dias à frente: as janelas de 30, 60 e 90 dias dos dados de hoje já se completaram.
    return indicadores.calcular(Periodo.ultimosDias(1), LocalDate.now().plusDays(91));
  }

  @Test
  void computesTheFourTestIndicatorsSplitByProductType() {
    passes.garantirPasseAtual();
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    var fisico = produto(Produto.Tipo.FISICO);
    var antes = medir();

    var ana = cliente("indicador-ana@example.test");
    var beto = cliente("indicador-beto@example.test");
    xpGratuito(ana, temporada, temporada.curva().necessario(3));
    xpGratuito(beto, temporada, temporada.curva().necessario(1));

    var evento = new EventoSemanal();
    evento.titulo = "Evento de teste"; evento.descricao = "Evento"; evento.inicio = LocalDateTime.now().minusDays(1);
    evento.fim = LocalDateTime.now().plusDays(1); evento.multiplicador = 2; evento.limiteXp = 100; evento.metaXp = 50;
    evento.minimoCompra = BigDecimal.ZERO; evento.selo = "Selo teste";
    eventos.saveAndFlush(evento);
    var resgate = new EventoResgate();
    resgate.eventoId = evento.id; resgate.usuarioId = ana.getId(); resgate.resgatadoEm = LocalDateTime.now();
    resgates.saveAndFlush(resgate);

    viu(ana, fisico);
    viu(beto, fisico);
    comprar(ana, fisico, true);
    comprar(ana, fisico, true);
    comprar(beto, fisico, false);

    var depois = medir();
    assertEquals(1, depois.progressao().taxa().parte() - antes.progressao().taxa().parte(), "só Ana subiu 3 níveis");
    assertEquals(2, depois.progressao().taxa().total() - antes.progressao().taxa().total());
    assertEquals(1, depois.engajamento().taxa().parte() - antes.engajamento().taxa().parte());
    assertEquals(2, depois.engajamento().taxa().total() - antes.engajamento().taxa().total());
    assertEquals(2, depois.funilFisico().visualizaram() - antes.funilFisico().visualizaram());
    assertEquals(2, depois.funilFisico().iniciaramCheckout() - antes.funilFisico().iniciaramCheckout());
    assertEquals(1, depois.funilFisico().aprovados() - antes.funilFisico().aprovados());
    assertEquals(antes.funilDigital(), depois.funilDigital(), "nada digital entrou");
    assertEquals(1, depois.recompraFisico().em60().parte() - antes.recompraFisico().em60().parte());
    assertEquals(1, depois.recompraFisico().em60().total() - antes.recompraFisico().em60().total());
    assertEquals(antes.recompraDigital(), depois.recompraDigital());

    // Janelas ainda abertas não entram na conta.
    var hoje = indicadores.calcular(Periodo.ultimosDias(1), LocalDate.now());
    assertTrue(hoje.progressao().aindaNaJanela() >= 2);
    assertEquals(0, hoje.recompraFisico().em60().total());
  }

  @Test
  void adminPageRendersForAdminsOnly() throws Exception {
    mvc.perform(get("/admin/relatorios/indicadores").with(user("admin-ind@example.test").roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Progressão sem compra")))
        .andExpect(content().string(Matchers.containsString("Físico")));
    mvc.perform(get("/admin/relatorios/indicadores").with(user("c-ind@example.test").roles("CLIENTE")))
        .andExpect(status().isForbidden());
  }
}
