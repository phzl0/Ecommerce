package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class ReclamacaoIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoService pedidos;
  @Autowired PagamentoRepository pagamentos;
  @Autowired ExpedicaoService envio;
  @Autowired PosVendaService atendimento;
  @Autowired ReclamacaoService reclamacoes;
  @Autowired PedidoReclamacaoRepository repo;
  @Autowired PedidoReembolsoRepository reembolsos;
  @Autowired ReembolsoService reembolsoService;
  @Autowired PedidoAtendimentoRepository mensagens;
  @Autowired MockMvc mvc;

  /** Pedido físico pago há {@code diasAtras} dias e já enviado. */
  private Pedido enviado(int diasAtras) {
    var u = new Usuario(); u.setNome("Cliente reclamação"); u.setEmail("rec-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test"); TestCpf.titular(u); usuarios.saveAndFlush(u);
    var p = new Produto(); p.setNome("Headset"); p.setPreco(BigDecimal.TEN); p.setEstoque(5); produtos.saveAndFlush(p);
    var f = new CheckoutForm(); f.setNomeDestinatario(u.getNome()); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var o = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)), UUID.randomUUID().toString());
    var pg = new Pagamento(); pg.setPedido(o); pg.setStatus(Pagamento.StatusPagamento.APROVADO); pg.setValor(o.getTotal());
    pg.setMetodo(Pagamento.MetodoPagamento.PIX); pg.setPagoEm(LocalDateTime.now().minusDays(diasAtras));
    pagamentos.saveAndFlush(pg); o.setPagamento(pg);
    pedidos.atualizarStatus(o.getId(), Pedido.Status.CONFIRMADO);
    envio.iniciar(o.getId()); envio.conferir(o.getId(), Map.of(o.getItens().get(0).getId(), 1), "operador");
    envio.enviar(o.getId(), "Transportadora demo", "DEMO-1", "");
    return o;
  }

  @Test
  void opensOnlyAfterTheEstimateAndClosesWhenTheCustomerReceives() throws Exception {
    var cedo = enviado(0);
    String email = cedo.getUsuario().getEmail();
    assertNotNull(cedo.getPrazoEntregaMax(), "pedido guarda a previsão");
    assertEquals(false, atendimento.acompanhar(cedo.getId(), email).get("podeReclamarNaoRecebido"));
    var erro = assertThrows(IllegalStateException.class, () -> reclamacoes.abrir(cedo.getId(), email, "Ainda não chegou nada", "reclamacao-01"));
    assertTrue(erro.getMessage().contains("previsão de entrega vai até"));

    var atrasado = enviado(30);
    String dono = atrasado.getUsuario().getEmail();
    assertEquals(true, atendimento.acompanhar(atrasado.getId(), dono).get("podeReclamarNaoRecebido"));
    assertThrows(org.springframework.security.access.AccessDeniedException.class,
        () -> reclamacoes.abrir(atrasado.getId(), "outra@example.test", "Ainda não chegou nada", "reclamacao-02"));
    mvc.perform(post("/api/account/orders/" + atrasado.getId() + "/operation/not-received")
            .with(user(dono).roles("CLIENTE")).with(csrf()).contentType("application/json")
            .content("{\"relato\":\"O rastreio parou há uma semana.\",\"chave\":\"reclamacao-03\"}"))
        .andExpect(status().isOk());
    var aberta = repo.findFirstByPedidoIdAndEstado(atrasado.getId(), "ABERTA").orElseThrow();
    assertTrue(aberta.responderAte.isAfter(LocalDateTime.now()));
    // Repetir (mesma chave ou outra) não abre uma segunda.
    assertEquals(aberta.id, reclamacoes.abrir(atrasado.getId(), dono, "O rastreio parou há uma semana.", "reclamacao-03"));
    assertEquals(aberta.id, reclamacoes.abrir(atrasado.getId(), dono, "Outra tentativa de abrir", "reclamacao-04"));
    assertEquals(false, atendimento.acompanhar(atrasado.getId(), dono).get("podeReclamarNaoRecebido"));
    assertTrue(reclamacoes.abertas().stream().anyMatch(r -> r.id.equals(aberta.id)), "aparece na fila do admin");

    atendimento.confirmarRecebimento(atrasado.getId(), dono);
    var fechada = repo.findById(aberta.id).orElseThrow();
    assertEquals("RESOLVIDA", fechada.estado);
    assertEquals("RECEBIDO", fechada.resolucao);
  }

  @Test
  void storeResolvesWithRefundOnlyAfterRegisteringItOrWithProofOfDelivery() {
    var p = enviado(30);
    String email = p.getUsuario().getEmail();
    Long id = reclamacoes.abrir(p.getId(), email, "Não chegou e o rastreio não atualiza", "reclamacao-10");
    assertThrows(IllegalArgumentException.class, () -> reclamacoes.resolver(p.getId(), id, "REEMBOLSO", "curta", "admin"));
    var semReembolso = assertThrows(IllegalStateException.class,
        () -> reclamacoes.resolver(p.getId(), id, "REEMBOLSO", "Vamos devolver o valor integral.", "admin"));
    assertTrue(semReembolso.getMessage().contains("Registre o reembolso"));
    assertThrows(IllegalArgumentException.class, () -> reclamacoes.resolver(p.getId(), id, "OUTRA", "Resposta qualquer aqui.", "admin"));

    var r = new PedidoReembolso(); r.pedidoId = p.getId(); r.valor = p.getTotal(); r.chave = "reembolso-teste-1";
    r.motivo = "Pedido extraviado"; r.solicitadoPor = "admin"; r.impacto = "-"; reembolsos.saveAndFlush(r);
    reclamacoes.resolver(p.getId(), id, "REEMBOLSO", "Vamos devolver o valor integral.", "admin");
    var fechada = repo.findById(id).orElseThrow();
    assertEquals("REEMBOLSO", fechada.resolucao);
    assertTrue(mensagens.findTop100ByPedidoIdOrderByIdDesc(p.getId()).stream()
        .anyMatch(m -> m.publico && !m.cliente && m.mensagem.contains("Vamos devolver")), "cliente vê a resposta no atendimento");

    var outro = enviado(30);
    Long id2 = reclamacoes.abrir(outro.getId(), outro.getUsuario().getEmail(), "Não chegou e o rastreio não atualiza", "reclamacao-11");
    reclamacoes.resolver(outro.getId(), id2, "ENTREGUE", "A transportadora registrou a entrega com assinatura.", "admin");
    assertEquals(Pedido.Status.ENTREGUE, pedidos.buscarPorId(outro.getId()).getStatus());
  }

  @Test
  void unansweredClaimIsRefundedAutomaticallyAfterTheDeadline() {
    var p = enviado(30);
    String email = p.getUsuario().getEmail();
    Long id = reclamacoes.abrir(p.getId(), email, "Não chegou e o rastreio não atualiza", "reclamacao-20");
    assertFalse(reclamacoes.semRespostaVencidas().contains(id), "ainda no prazo");
    assertFalse(reclamacoes.reembolsarSemResposta(id));

    var r = repo.findById(id).orElseThrow();
    r.responderAte = LocalDateTime.now().minusDays(2);
    repo.saveAndFlush(r);
    assertTrue(reclamacoes.semRespostaVencidas().contains(id));
    assertTrue(reclamacoes.reembolsarSemResposta(id));
    assertFalse(reclamacoes.reembolsarSemResposta(id), "idempotente");

    var fechada = repo.findById(id).orElseThrow();
    assertEquals("RESOLVIDA", fechada.estado);
    assertEquals("REEMBOLSO", fechada.resolucao);
    assertEquals(ReembolsoService.AUTOMATICO, fechada.resolvidaPor);
    // Sem a demonstração local o estorno fica pendente para o admin, já aprovado e sem volta.
    var lista = reembolsos.findByPedidoIdOrderByIdDesc(p.getId());
    assertEquals(1, lista.size());
    assertEquals("PENDENTE", lista.get(0).estado);
    assertNotNull(lista.get(0).aprovadoAutomaticoEm);
    assertEquals(0, p.getTotal().compareTo(lista.get(0).valor));
    assertThrows(IllegalStateException.class, () -> reembolsoService.cancelar(p.getId(), lista.get(0).id, "admin"));
  }
}
