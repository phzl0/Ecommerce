package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.ComunidadeService;
import com.paulo.ecommerce.service.PasseService;
import com.paulo.ecommerce.service.PedidoService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Missão da Comunidade: participar, grupos até a largada (sem sorteio) e prêmios por marco, um recibo por cliente. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
class ComunidadeIntegrationTest {
  @Autowired ComunidadeService comunidade;
  @Autowired EventoSemanalRepository eventos;
  @Autowired EventoParticipanteRepository participantes;
  @Autowired EventoGrupoRepository grupos;
  @Autowired EventoComunidadePremioRepository premios;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired PagamentoRepository pagamentos;
  @Autowired PedidoService pedidos;
  @Autowired PasseService passe;
  @Autowired PasseXpHistoricoRepository historico;

  private Usuario conta(Usuario.Role role) {
    var u = new Usuario();
    u.setNome("Jogador Comunidade Teste");
    u.setEmail("comunidade-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test");
    u.setRole(role);
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private EventoSemanal evento(LocalDateTime inicio) {
    var e = new EventoSemanal();
    e.titulo = "Comunidade teste";
    e.descricao = "Teste";
    e.inicio = inicio;
    e.fim = inicio.plusDays(7);
    e.multiplicador = 1;
    e.limiteXp = 10_000;
    e.metaXp = 1_000;
    e.minimoCompra = BigDecimal.ZERO;
    e.selo = "Selo comunidade";
    e.tipo = TipoEvento.COMUNIDADE;
    return eventos.saveAndFlush(e);
  }

  /** Compra aprovada com a data de pagamento escolhida (janela própria do teste, longe das outras compras). */
  private void comprar(Usuario u, LocalDateTime pagoEm) {
    var p = new Produto();
    p.setNome("Comunidade " + UUID.randomUUID());
    p.setPreco(new BigDecimal("30.00"));
    p.setEstoque(5);
    p.setTipo(Produto.Tipo.FISICO);
    produtos.saveAndFlush(p);
    var f = new CheckoutForm();
    f.setNomeDestinatario("Cliente"); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var pedido = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)), UUID.randomUUID().toString());
    var pg = new Pagamento(); pg.setPedido(pedido); pg.setStatus(Pagamento.StatusPagamento.APROVADO);
    pg.setValor(pedido.getTotal()); pg.setMetodo(Pagamento.MetodoPagamento.PIX); pg.setPagoEm(pagoEm);
    pagamentos.saveAndFlush(pg);
  }

  @Test
  void gruposSeFormamAteALargadaEEntrarSemCodigoUsaOAbertoMaisAntigoComVaga() {
    var evento = evento(LocalDateTime.now().plusDays(1));
    comunidade.configurar(evento.id, 10, 2, 1, 1_000, 2_000);
    var ana = conta(Usuario.Role.CLIENTE);
    var bia = conta(Usuario.Role.CLIENTE);
    var caio = conta(Usuario.Role.CLIENTE);
    var duda = conta(Usuario.Role.CLIENTE);

    var fechado = comunidade.criarGrupo(evento.id, ana.getEmail(), "Time Fechado", false);
    var aberto = comunidade.criarGrupo(evento.id, bia.getEmail(), "Time Aberto", true);
    assertNotEquals(fechado.codigo(), aberto.codigo());
    assertThrows(IllegalStateException.class, () -> comunidade.criarGrupo(evento.id, ana.getEmail(), "Outro Time", true));
    assertThrows(IllegalArgumentException.class, () -> comunidade.criarGrupo(evento.id, caio.getEmail(), "Level Squad", true));

    // Sem código: o grupo aberto mais antigo com vaga (o fechado não recebe ninguém sem código).
    var entrou = comunidade.entrarGrupo(evento.id, caio.getEmail(), "");
    assertEquals(aberto.id(), entrou.id());
    assertEquals(2, entrou.membros().size());
    // Cheio (tamanho 2): nem com código nem sem.
    assertThrows(IllegalStateException.class, () -> comunidade.entrarGrupo(evento.id, duda.getEmail(), aberto.codigo()));
    assertThrows(IllegalStateException.class, () -> comunidade.entrarGrupo(evento.id, duda.getEmail(), null));
    var pelo = comunidade.entrarGrupo(evento.id, duda.getEmail(), fechado.codigo().toLowerCase());
    assertEquals(fechado.id(), pelo.id());

    var visao = comunidade.visao(evento.id, duda.getId()).orElseThrow();
    assertTrue(visao.participando());
    assertTrue(visao.gruposAbertos());
    assertEquals("Time Fechado", visao.grupo().nome());
    assertTrue(visao.grupo().membros().stream().noneMatch(m -> m.nome().contains("@")), "nunca o e-mail");

    var equipe = conta(Usuario.Role.ATENDIMENTO);
    assertThrows(IllegalStateException.class, () -> comunidade.participar(evento.id, equipe.getEmail()));
  }

  @Test
  void depoisDaLargadaSoParticiparEMarcosRendemXpUmaVezSo() {
    // Janela isolada no passado: só as compras deste teste contam.
    var inicio = LocalDateTime.of(2020, 3, 2, 0, 0).plusMinutes(new java.util.Random().nextInt(500_000));
    var evento = evento(LocalDateTime.now().plusDays(1));
    comunidade.configurar(evento.id, 4, 3, 2, 1_000, 3_000); // regras só antes da largada
    evento.inicio = inicio;
    evento.fim = inicio.plusDays(7);
    eventos.saveAndFlush(evento);
    assertThrows(IllegalStateException.class, () -> comunidade.configurar(evento.id, 5, 3, 2, 1_000, 3_000));
    var ana = conta(Usuario.Role.CLIENTE);
    var bia = conta(Usuario.Role.CLIENTE);
    var fora = conta(Usuario.Role.CLIENTE);
    assertThrows(IllegalStateException.class, () -> comunidade.criarGrupo(evento.id, ana.getEmail(), "Time Tarde", true));
    assertThrows(IllegalStateException.class, () -> comunidade.participar(evento.id, ana.getEmail()), "evento já terminou");

    // Participantes do evento passado gravados direto (a largada e o fim já passaram).
    var grupo = new EventoGrupo();
    grupo.eventoId = evento.id; grupo.nome = "Dupla"; grupo.codigo = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    grupo.criadorId = ana.getId(); grupo.aberto = true; grupo.criadoEm = inicio.minusDays(1);
    grupos.saveAndFlush(grupo);
    for (var u : List.of(ana, bia)) {
      var p = new EventoParticipante();
      p.eventoId = evento.id; p.usuarioId = u.getId(); p.grupoId = grupo.id; p.entrouEm = inicio.minusDays(1);
      participantes.saveAndFlush(p);
    }

    passe.garantirPasseAtual();
    comprar(ana, inicio.plusHours(1));
    comprar(fora, inicio.plusHours(2)); // quem não participa também soma para a meta da loja
    comprar(fora, inicio.plusDays(9));  // fora do período: não conta
    assertEquals(50, comunidade.visao(evento.id, ana.getId()).orElseThrow().porcentagem());
    assertEquals(4, comunidade.processar(evento.id)); // 25% e 50% para as duas; o grupo ainda não bateu (1 de 2)
    assertEquals(0, comunidade.processar(evento.id), "o mesmo marco não paga duas vezes");

    comprar(bia, inicio.plusHours(3));
    comprar(fora, inicio.plusHours(4));
    assertEquals(6, comunidade.processar(evento.id)); // 75%, 100% e a meta do grupo, para as duas
    var visao = comunidade.visao(evento.id, bia.getId()).orElseThrow();
    assertEquals(List.of(25, 50, 75, 100), visao.marcosBatidos());
    assertTrue(visao.grupo().metaBatida());
    var doAdmin = comunidade.grupos(evento.id);
    assertEquals(1, doAdmin.size());
    assertEquals(2, doAdmin.get(0).membros());
    assertTrue(doAdmin.get(0).metaBatida());
    assertEquals(4 * 1_000 + 3_000, visao.xpRecebido());
    assertTrue(premios.findByEventoIdAndUsuarioId(evento.id, fora.getId()).isEmpty(), "só quem participou ganha");
    assertTrue(historico.findAll().stream().anyMatch(h -> h.getUsuario().getId().equals(bia.getId())
        && ("COMUNIDADE-" + evento.id + "-0").equals(h.getReferencia())));
  }
}
