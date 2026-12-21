package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import com.paulo.ecommerce.service.email.EmailTipo;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Etapa D3: opiniões, perguntas e comunicações da conta, cada uma presa à própria conta. */
@SpringBootTest @AutoConfigureMockMvc @Transactional
class ContaOpinioesIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoService pedidos;
  @Autowired PedidoRepository pedidoRepo;
  @Autowired PagamentoRepository pagamentos;
  @Autowired AvaliacaoService avaliacoes;
  @Autowired AvaliacaoRepository avaliacaoRepo;
  @Autowired PasseMissaoAcaoRepository recibos;
  @Autowired PerguntaService perguntas;
  @Autowired ComunicacoesService comunicacoes;
  @Autowired PedidoReclamacaoRepository reclamacoes;
  @Autowired PedidoDevolucaoRepository devolucoes;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  private Usuario usuario(String nome) {
    var u = new Usuario(); u.setNome(nome); u.setEmail("d3-" + UUID.randomUUID() + "@example.test"); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private Produto produto(String nome) {
    var p = new Produto(); p.setNome(nome); p.setPreco(BigDecimal.TEN); p.setEstoque(5); return produtos.saveAndFlush(p);
  }

  /** Pedido pago e entregue: o produto pode ser avaliado. */
  private Pedido entregue(Usuario u, Produto p) {
    var f = new CheckoutForm(); f.setNomeDestinatario(u.getNome()); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var o = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)), UUID.randomUUID().toString());
    var pg = new Pagamento(); pg.setPedido(o); pg.setStatus(Pagamento.StatusPagamento.APROVADO); pg.setValor(o.getTotal());
    pg.setMetodo(Pagamento.MetodoPagamento.PIX); pagamentos.saveAndFlush(pg); o.setPagamento(pg);
    o.setStatus(Pedido.Status.ENTREGUE); return pedidoRepo.saveAndFlush(o);
  }

  private MockHttpServletRequestBuilder como(Usuario u, MockHttpServletRequestBuilder r) {
    return r.with(user(u.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON);
  }

  private JsonNode ler(Usuario u, String url) throws Exception {
    return json.readTree(mvc.perform(como(u, get(url))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
  }

  @Test
  void reviewsArePendingThenDoneAndDeletingNeverGivesXpTwice() throws Exception {
    var ana = usuario("Ana Opinião");
    var bia = usuario("Bia Curiosa");
    var mouse = produto("Mouse D3");
    entregue(ana, mouse);

    var antes = ler(ana, "/api/account/reviews");
    assertEquals(mouse.getId(), antes.get("pendentes").get(0).get("produtoId").asLong());
    assertEquals(0, antes.get("feitas").size());

    avaliacoes.avaliar(mouse.getId(), ana.getEmail(), 4, "Bom mouse");
    assertTrue(recibos.existsByUsuarioIdAndReferencia(ana.getId(), "review-" + mouse.getId()));
    long recibosAntes = recibos.count();
    var depois = ler(ana, "/api/account/reviews");
    assertEquals(0, depois.get("pendentes").size());
    var feita = depois.get("feitas").get(0);
    assertEquals(4, feita.get("nota").asInt());
    assertEquals("Bom mouse", feita.get("comentario").asText());
    Long id = feita.get("id").asLong();

    // Outra conta não exclui nem vê a avaliação de Ana.
    mvc.perform(como(bia, delete("/api/account/reviews/" + id))).andExpect(status().isBadRequest());
    assertEquals(0, ler(bia, "/api/account/reviews").get("feitas").size());
    assertTrue(avaliacaoRepo.existsById(id));

    mvc.perform(como(ana, delete("/api/account/reviews/" + id))).andExpect(status().isNoContent());
    assertFalse(avaliacaoRepo.existsById(id));
    assertEquals(1, ler(ana, "/api/account/reviews").get("pendentes").size()); // volta para "pendentes"

    // Avaliar de novo funciona, mas não conta a missão outra vez.
    avaliacoes.avaliar(mouse.getId(), ana.getEmail(), 5, null);
    assertEquals(recibosAntes, recibos.count());
  }

  @Test
  void questionsAreListedAndOnlyPendingOwnOnesCanBeDeleted() throws Exception {
    var ana = usuario("Ana Pergunta");
    var bia = usuario("Bia Outra");
    var teclado = produto("Teclado D3"); teclado.setAtivo(true); produtos.saveAndFlush(teclado);
    Long pendente = perguntas.perguntar(teclado.getId(), ana.getEmail(), "Ele tem layout ABNT2?", UUID.randomUUID().toString());
    Long respondida = perguntas.perguntar(teclado.getId(), ana.getEmail(), "Acompanha cabo USB-C?", UUID.randomUUID().toString());
    perguntas.responder(respondida, "Sim, acompanha cabo USB-C.", "admin@level.local");

    var lista = ler(ana, "/api/account/questions");
    assertEquals(2, lista.size());
    assertEquals("RESPONDIDA", lista.get(0).get("estado").asText());
    assertEquals("Sim, acompanha cabo USB-C.", lista.get(0).get("resposta").asText());
    assertEquals("Teclado D3", lista.get(0).get("produto").asText());
    assertEquals(0, ler(bia, "/api/account/questions").size());

    mvc.perform(como(bia, delete("/api/account/questions/" + pendente))).andExpect(status().isBadRequest());
    mvc.perform(como(ana, delete("/api/account/questions/" + respondida))).andExpect(status().isBadRequest());
    mvc.perform(como(ana, delete("/api/account/questions/" + pendente))).andExpect(status().isNoContent());
    assertEquals(1, ler(ana, "/api/account/questions").size());
  }

  @Test
  void optionalEmailsCanBeTurnedOffButEssentialOnesCannot() throws Exception {
    var ana = usuario("Ana Comunicação");
    var opcoes = ler(ana, "/api/account/communications");
    assertEquals(6, opcoes.size());
    assertTrue(opcoes.get(0).get("fixo").asBoolean());

    mvc.perform(como(ana, put("/api/account/communications")).content("{\"chave\":\"pedidos\",\"ligado\":false}"))
        .andExpect(status().isBadRequest());
    mvc.perform(como(ana, put("/api/account/communications")).content("{\"chave\":\"avaliacoes\",\"ligado\":false}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$[3].ligado").value(false));
    assertTrue(comunicacoes.desligado(EmailTipo.LEMBRETE_AVALIACAO, ana.getEmail().toUpperCase()));
    assertTrue(comunicacoes.desligado(EmailTipo.AVALIACAO_DIGITAL, ana.getEmail()));
    assertFalse(comunicacoes.desligado(EmailTipo.PEDIDO_ENVIADO, ana.getEmail()));
    assertFalse(comunicacoes.desligado(EmailTipo.PERGUNTA_RESPONDIDA, ana.getEmail()));

    mvc.perform(como(ana, put("/api/account/communications")).content("{\"chave\":\"avaliacoes\",\"ligado\":true}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$[3].ligado").value(true));
    assertFalse(comunicacoes.desligado(EmailTipo.LEMBRETE_AVALIACAO, ana.getEmail()));
    mvc.perform(como(ana, put("/api/account/communications")).content("{\"chave\":\"favoritos\",\"ligado\":true}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$[5].ligado").value(true));
  }

  @Test
  void claimsAndReturnsOfAllOrdersAreListedOnlyForTheOwnerOpenFirst() throws Exception {
    var ana = usuario("Ana Reclama");
    var bia = usuario("Bia Vizinha");
    var fone = produto("Fone D5");
    var pedido = entregue(ana, fone);

    var encerrada = new PedidoReclamacao();
    encerrada.pedidoId = pedido.getId(); encerrada.relato = "Não chegou."; encerrada.chave = UUID.randomUUID().toString();
    encerrada.responderAte = java.time.LocalDateTime.now().minusDays(3); encerrada.estado = "RESOLVIDA"; encerrada.resolucao = "REENVIO";
    encerrada.resposta = "Reenviamos hoje."; encerrada.abertaEm = java.time.LocalDateTime.now().minusDays(5);
    reclamacoes.saveAndFlush(encerrada);
    var troca = new PedidoDevolucao();
    troca.pedidoId = pedido.getId(); troca.itemId = pedido.getItens().get(0).getId(); troca.quantidade = 1; troca.tipo = "TROCA";
    troca.motivo = "Veio com defeito."; troca.chave = UUID.randomUUID().toString();
    devolucoes.saveAndFlush(troca);

    var painel = ler(ana, "/api/account/claims");
    var casos = painel.get("casos");
    assertEquals(2, casos.size());
    assertEquals("TROCA", casos.get(0).get("tipo").asText()); // em andamento vem antes
    assertTrue(casos.get(0).get("aberto").asBoolean());
    assertEquals("Fone D5", casos.get(0).get("produto").asText());
    assertEquals("NAO_RECEBIDO", casos.get(1).get("tipo").asText());
    assertFalse(casos.get(1).get("aberto").asBoolean());
    assertEquals("Reenviamos o pedido", casos.get(1).get("resolucao").asText());
    assertEquals(pedido.getId().longValue(), painel.get("pedidos").get(0).get("id").asLong());

    var vizinha = ler(bia, "/api/account/claims");
    assertEquals(0, vizinha.get("casos").size());
    assertEquals(0, vizinha.get("pedidos").size());
  }
}
