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

/** Missão da Comunidade: participa quem compra, grupos até a largada (sem sorteio, até 6), prêmios por linha de
 *  chegada (XP, cupom pessoal, produto físico e digital no Baú), um recibo por cliente, e o pódio do grupo. */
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
  @Autowired com.paulo.ecommerce.service.ComunidadeLinhasService linhas;
  @Autowired com.paulo.ecommerce.service.ComunidadePodioService podio;
  @Autowired com.paulo.ecommerce.service.BauService bau;
  @Autowired com.paulo.ecommerce.service.CupomCampanhaService cupons;
  @Autowired com.paulo.ecommerce.service.DigitalService digitais;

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
    assertTrue(visao.gruposAbertos());
    assertEquals("Time Fechado", visao.grupo().nome());
    assertTrue(visao.grupo().membros().stream().noneMatch(m -> m.nome().contains("@")), "nunca o e-mail");

    var equipe = conta(Usuario.Role.ATENDIMENTO);
    assertThrows(IllegalStateException.class, () -> comunidade.criarGrupo(evento.id, equipe.getEmail(), "Time da Loja", true));
    assertThrows(IllegalArgumentException.class, () -> comunidade.configurar(evento.id, 10, 7, 1, 1_000, 2_000), "até 6 por grupo");
    assertFalse(visao.participando(), "participa quem compra; entrar num grupo não basta");
  }

  private Produto produto(Produto.Tipo tipo) {
    var p = new Produto();
    p.setNome("Prêmio " + tipo + " " + UUID.randomUUID());
    p.setSku("PREMIO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    p.setPreco(new BigDecimal("50.00"));
    p.setEstoque(5);
    p.setTipo(tipo);
    return produtos.saveAndFlush(p);
  }

  @Test
  void participaQuemCompraELinhasDeChegadaEntregamXpCupomEProdutosUmaVezSo() throws Exception {
    // Janela isolada no passado: só as compras deste teste contam.
    var inicio = LocalDateTime.of(2020, 3, 2, 0, 0).plusMinutes(new java.util.Random().nextInt(500_000));
    var evento = evento(LocalDateTime.now().plusDays(1));
    comunidade.configurar(evento.id, 4, 3, 2, 1_000, 3_000); // regras só antes da largada
    var fisico = produto(Produto.Tipo.FISICO);
    var digital = produto(Produto.Tipo.DIGITAL);
    digitais.arquivo(digital.getId(), "premio.txt", "Prêmio de teste".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    linhas.definir(evento.id, 50, 1_000, 10, null);
    linhas.definir(evento.id, 75, 1_000, null, digital.getSku());
    linhas.definir(evento.id, 100, 1_000, null, fisico.getSku().toLowerCase());
    assertThrows(IllegalArgumentException.class, () -> linhas.definir(evento.id, 25, 1_000, 10, fisico.getSku()), "cupom ou produto");
    assertThrows(IllegalArgumentException.class, () -> linhas.definir(evento.id, 30, 1_000, null, null));
    evento.inicio = inicio;
    evento.fim = inicio.plusDays(7);
    eventos.saveAndFlush(evento);
    assertThrows(IllegalStateException.class, () -> comunidade.configurar(evento.id, 5, 3, 2, 1_000, 3_000));
    var ana = conta(Usuario.Role.CLIENTE);
    var bia = conta(Usuario.Role.CLIENTE);
    var fora = conta(Usuario.Role.CLIENTE);
    assertThrows(IllegalStateException.class, () -> comunidade.criarGrupo(evento.id, ana.getEmail(), "Time Tarde", true));

    // Grupo do evento passado gravado direto (a largada já passou).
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
    comprar(fora, inicio.plusHours(2)); // sem grupo: comprou, participa
    comprar(fora, inicio.plusDays(9));  // fora do período: não conta
    var antes = comunidade.visao(evento.id, bia.getId()).orElseThrow();
    assertEquals(50, antes.porcentagem());
    assertFalse(antes.participando(), "bia ainda não comprou");
    assertEquals(2, antes.participantes());
    assertEquals(5, antes.linhas().size());
    assertEquals(4, comunidade.processar(evento.id)); // 25% e 50% para ana e fora; bia não comprou
    assertEquals(0, comunidade.processar(evento.id), "a mesma linha não paga duas vezes");

    comprar(bia, inicio.plusHours(3));
    comprar(fora, inicio.plusHours(4));
    // ana: 75, 100 e grupo; bia: 25, 50, 75, 100 e grupo; fora: 75 e 100 (sem grupo)
    assertEquals(10, comunidade.processar(evento.id));
    var visao = comunidade.visao(evento.id, bia.getId()).orElseThrow();
    assertEquals(List.of(25, 50, 75, 100), visao.marcosBatidos());
    assertTrue(visao.participando());
    assertTrue(visao.grupo().metaBatida());
    assertEquals(4 * 1_000 + 3_000, visao.xpRecebido());
    assertEquals(5, visao.meusPremios().size());
    assertEquals(4, premios.findByEventoIdAndUsuarioId(evento.id, fora.getId()).size(), "fora: 25, 50, 75 e 100");
    assertTrue(historico.findAll().stream().anyMatch(h -> h.getUsuario().getId().equals(bia.getId())
        && ("COMUNIDADE-" + evento.id + "-0").equals(h.getReferencia())));

    // Cupom pessoal: só a dona usa.
    var cupomAna = visao(evento.id, ana).meusPremios().stream().filter(p -> p.marco() == 50).findFirst().orElseThrow().cupom();
    assertNotNull(cupomAna);
    assertEquals(new BigDecimal("10.00"), cupons.consultar(ana, cupomAna, new BigDecimal("100.00")));
    assertThrows(IllegalArgumentException.class, () -> cupons.consultar(bia, cupomAna, new BigDecimal("100.00")));

    // Produtos no Baú: o estoque só sai no "Receber"; o digital chega na hora em Meus digitais.
    var itens = bau.listar(ana.getEmail());
    var itemFisico = itens.stream().filter(i -> ("COMUNIDADE-" + evento.id + "-100").equals(i.get("origem"))).findFirst().orElseThrow();
    var itemDigital = itens.stream().filter(i -> ("COMUNIDADE-" + evento.id + "-75").equals(i.get("origem"))).findFirst().orElseThrow();
    assertEquals("RECEBER", itemFisico.get("estado"));
    assertEquals(true, itemDigital.get("digital"));
    assertEquals(5, produtos.findById(fisico.getId()).orElseThrow().getEstoque());
    bau.escolher(ana.getEmail(), (Long) itemFisico.get("id"), fisico.getId());
    assertEquals(4, produtos.findById(fisico.getId()).orElseThrow().getEstoque());
    bau.escolher(ana.getEmail(), (Long) itemDigital.get("id"), digital.getId());
    assertTrue(digitais.listar(ana.getEmail()).stream().anyMatch(e -> "LIBERADO".equals(e.estado())));
    var depois = bau.listar(ana.getEmail()).stream().filter(i -> i.get("id").equals(itemFisico.get("id"))).findFirst().orElseThrow();
    assertEquals(true, depois.get("podeSolicitar"));
    assertThrows(org.springframework.security.access.AccessDeniedException.class,
        () -> bau.escolher(bia.getEmail(), (Long) itemDigital.get("id"), digital.getId()));

    // Pódio: só para o grupo, por quem rendeu mais XP do evento; a foto nunca sai do grupo.
    var podioAna = podio.podio(evento.id, ana.getEmail());
    assertEquals(2, podioAna.jogadores().size());
    assertEquals(2, podioAna.compras());
    assertTrue(podioAna.jogadores().stream().anyMatch(j -> j.voce()));
    assertThrows(IllegalStateException.class, () -> podio.podio(evento.id, fora.getEmail()));
    assertThrows(org.springframework.security.access.AccessDeniedException.class,
        () -> podio.foto(evento.id, fora.getEmail(), ana.getPerfilCodigo()));
  }

  private ComunidadeService.Visao visao(Long evento, Usuario u) {
    return comunidade.visao(evento, u.getId()).orElseThrow();
  }
}
