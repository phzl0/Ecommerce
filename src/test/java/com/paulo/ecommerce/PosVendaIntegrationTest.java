package com.paulo.ecommerce;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class PosVendaIntegrationTest {
 @Autowired ProdutoRepository produtos;
 @Autowired UsuarioRepository usuarios;
 @Autowired PedidoService pedidos;
 @Autowired PagamentoRepository pagamentos;
 @Autowired ExpedicaoService envio;
 @Autowired PosVendaService atendimento;
 @Autowired PedidoExpedicaoRepository expedicoes;
 @Autowired PedidoDevolucaoRepository devolucoes;
 @Autowired PedidoMovimentacaoRepository movimentos;
 @Autowired MockMvc mvc;
 private Pedido pedido() {
  var u=new Usuario();u.setNome("Cliente pós-venda");u.setEmail("posvenda@example.test");u.setSenha("hashed-test");TestCpf.titular(u);usuarios.saveAndFlush(u);
  var p=new Produto();p.setNome("Produto de teste");p.setPreco(BigDecimal.TEN);p.setEstoque(5);produtos.saveAndFlush(p);
  var f=new CheckoutForm();f.setNomeDestinatario(u.getNome());f.setTelefoneContato("11999999999");f.setCep("06400000");f.setLogradouro("Rua Teste");f.setNumero("10");f.setBairro("Centro");f.setCidade("Barueri");f.setUf("SP");
  var o=pedidos.finalizarPedidoApi(u.getEmail(),f,List.of(new CheckoutItemRequest(p.getId(),2)),UUID.randomUUID().toString());
  var pg=new Pagamento();pg.setPedido(o);pg.setStatus(Pagamento.StatusPagamento.APROVADO);pg.setValor(o.getTotal());pg.setMetodo(Pagamento.MetodoPagamento.PIX);pagamentos.saveAndFlush(pg);o.setPagamento(pg);pedidos.atualizarStatus(o.getId(),Pedido.Status.CONFIRMADO);return o;
 }
 private void despachar(Pedido p) {
  envio.iniciar(p.getId());envio.conferir(p.getId(),Map.of(p.getItens().get(0).getId(),2),"operador");
  envio.enviar(p.getId(),"Transportadora demo","DEMO-123","https://example.com/rastreio");
 }
 @Test void shipmentRequiresExactConferenceAndRepeatedDispatchDoesNotDuplicateEvents() {
  var p=pedido();envio.iniciar(p.getId());
  assertThrows(IllegalArgumentException.class,()->envio.conferir(p.getId(),Map.of(p.getItens().get(0).getId(),1),"operador"));
  assertThrows(IllegalStateException.class,()->pedidos.atualizarStatusOperacional(p.getId(),Pedido.Status.ENVIADO));
  assertEquals(Pedido.Status.CONFIRMADO,p.getStatus());despachar(p);
  envio.enviar(p.getId(),"Transportadora demo","DEMO-123","https://example.com/rastreio");
  assertEquals(1,movimentos.findByPedidoIdOrderByIdDesc(p.getId()).stream().filter(m->"Pedido enviado".equals(m.getDescricao())).count());
  envio.entregar(p.getId());envio.entregar(p.getId());assertEquals("ENTREGUE",expedicoes.findById(p.getId()).orElseThrow().etapa);
 }
 @Test void returnsAreBoundedAndOnlyInspectedUnitsAreRestockedOnce() {
  var p=pedido();despachar(p);var item=p.getItens().get(0);String email=p.getUsuario().getEmail();
  var id=atendimento.solicitar(p.getId(),email,item.getId(),2,"DEVOLUCAO","Produto não corresponde ao esperado","return-test-001");
  assertEquals(id,atendimento.solicitar(p.getId(),email,item.getId(),2,"DEVOLUCAO","Produto não corresponde ao esperado","return-test-001"));
  assertEquals(3,item.getProduto().getEstoque());
  atendimento.atualizar(p.getId(),id,"autorizar",0,"Retorno autorizado; siga as instruções.","operador");
  atendimento.atualizar(p.getId(),id,"receber",1,"Recebemos duas unidades; uma apta para revenda.","operador");
  atendimento.atualizar(p.getId(),id,"receber",1,"Recebemos duas unidades; uma apta para revenda.","operador");
  assertEquals(4,item.getProduto().getEstoque());assertEquals(1,devolucoes.findById(id).orElseThrow().reposta);
  atendimento.atualizar(p.getId(),id,"concluir",0,"Solução registrada para acompanhamento financeiro.","operador");
  assertEquals(Pagamento.StatusPagamento.APROVADO,p.getPagamento().getStatus());
  assertThrows(IllegalArgumentException.class,()->atendimento.solicitar(p.getId(),email,item.getId(),1,"TROCA","Solicitação além do total permitido","return-test-002"));
 }
 @Test void timelineFollowsTheOrderAndReturnCodeReachesOnlyTheOwner() throws Exception {
  var p=pedido();String email=p.getUsuario().getEmail();
  assertEquals(List.of("FEITO","FEITO","ATUAL","PENDENTE","PENDENTE"),etapas(p,email));
  despachar(p);assertEquals(List.of("FEITO","FEITO","FEITO","FEITO","ATUAL"),etapas(p,email));
  var id=atendimento.solicitar(p.getId(),email,p.getItens().get(0).getId(),1,"DEVOLUCAO","Produto não serviu para mim","return-code-01");
  var hoje=java.time.LocalDate.now();
  assertThrows(IllegalArgumentException.class,()->atendimento.informarPostagem(p.getId(),id,"AB",hoje.plusDays(5),"Retorno autorizado","operador"));
  assertThrows(IllegalArgumentException.class,()->atendimento.informarPostagem(p.getId(),id,"AB12345",hoje.minusDays(1),"Retorno autorizado","operador"));
  assertEquals("SOLICITADA",devolucoes.findById(id).orElseThrow().estado);
  mvc.perform(post("/admin/pedidos/"+p.getId()+"/solicitacoes/"+id+"/postagem").with(user("admin@example.test").roles("ADMIN")).with(csrf())
    .param("codigo","AB12345").param("postarAte",hoje.plusDays(5).toString()).param("resposta","Retorno autorizado")).andExpect(status().is3xxRedirection());
  assertEquals("AUTORIZADA",devolucoes.findById(id).orElseThrow().estado);
  atendimento.informarPostagem(p.getId(),id,"CD67890",hoje.plusDays(9),null,"operador");
  String json=mvc.perform(get("/api/account/orders/"+p.getId()+"/operation").with(user(email).roles("CLIENTE"))).andReturn().getResponse().getContentAsString();
  assertTrue(json.contains("CD67890"));assertFalse(json.contains("AB12345"));
  atendimento.atualizar(p.getId(),id,"receber",1,"Recebido e conferido","operador");
  assertThrows(IllegalStateException.class,()->atendimento.informarPostagem(p.getId(),id,"EF11111",hoje.plusDays(9),"x","operador"));
 }
 private List<String> etapas(Pedido p,String email) throws Exception {
  String json=mvc.perform(get("/api/account/orders/"+p.getId()+"/operation").with(user(email).roles("CLIENTE"))).andReturn().getResponse().getContentAsString();
  return com.jayway.jsonpath.JsonPath.read(json,"$.etapas[*].estado");
 }
 @Test void privateNotesNeverAppearInCustomerApiAndOtherCustomersCannotAccess() throws Exception {
  var p=pedido();var email=p.getUsuario().getEmail();
  atendimento.mensagemAdmin(p.getId(),"admin@example.test","NOTA INTERNA SIGILOSA","admin-note-001",false);
  atendimento.mensagemCliente(p.getId(),email,"Gostaria de uma atualização","client-note-001");
  atendimento.mensagemCliente(p.getId(),email,"Gostaria de uma atualização","client-note-001");
  atendimento.mensagemAdmin(p.getId(),"admin@example.test","Seu pedido está em preparação.","admin-note-002",true);
  var response=mvc.perform(get("/api/account/orders/"+p.getId()+"/operation").with(user(email).roles("CLIENTE"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  assertFalse(response.contains("NOTA INTERNA SIGILOSA"));assertFalse(response.contains("admin@example.test"));assertTrue(response.contains("Seu pedido"));
  mvc.perform(get("/api/account/orders/"+p.getId()+"/operation").with(user("intruso@example.test").roles("CLIENTE"))).andExpect(status().isForbidden());
  mvc.perform(post("/admin/pedidos/"+p.getId()+"/separar").with(user(email).roles("CLIENTE")).with(csrf())).andExpect(status().isForbidden());
 }
 @Test void trackingLinksRejectExecutableSchemesAndCredentials() {
  for(var url:List.of("javascript:alert(1)","http://example.com","https://user:pass@example.com/x","https://localhost/x","https://127.0.0.1/x"))
   assertThrows(IllegalArgumentException.class,()->ExpedicaoService.urlSegura(url));
  assertEquals("https://example.com/rastreio?q=123",ExpedicaoService.urlSegura("https://example.com/rastreio?q=123"));
 }
 @Test void customerConfirmsReceiptAndDeadlinesCountFromDelivery() throws Exception {
  var p=pedido();String email=p.getUsuario().getEmail();var item=p.getItens().get(0);
  assertThrows(IllegalStateException.class,()->atendimento.confirmarRecebimento(p.getId(),email),"antes do envio");
  despachar(p);
  assertEquals(true,atendimento.acompanhar(p.getId(),email).get("podeConfirmarRecebimento"));
  assertThrows(org.springframework.security.access.AccessDeniedException.class,()->atendimento.confirmarRecebimento(p.getId(),"outra@example.test"));
  mvc.perform(post("/api/account/orders/"+p.getId()+"/operation/received").with(user(email).roles("CLIENTE")).with(csrf()))
   .andExpect(status().isOk());
  atendimento.confirmarRecebimento(p.getId(),email);
  assertEquals(Pedido.Status.ENTREGUE,pedidos.buscarPorId(p.getId()).getStatus());
  var envioSalvo=expedicoes.findById(p.getId()).orElseThrow();
  assertNotNull(envioSalvo.entregueEm);
  var mapa=atendimento.acompanhar(p.getId(),email);
  assertEquals(false,mapa.get("podeConfirmarRecebimento"));
  assertEquals(envioSalvo.entregueEm.plusDays(7),mapa.get("prazoDevolucaoAte"));

  // Entregue há 10 dias: devolução por arrependimento fechou, troca por defeito segue aberta.
  envioSalvo.entregueEm=java.time.LocalDateTime.now().minusDays(10);expedicoes.saveAndFlush(envioSalvo);
  var fora=assertThrows(IllegalArgumentException.class,()->atendimento.solicitar(p.getId(),email,item.getId(),1,"DEVOLUCAO","Não quero mais o produto","late-return-001"));
  assertTrue(fora.getMessage().contains("7 dias"));
  assertNotNull(atendimento.solicitar(p.getId(),email,item.getId(),1,"TROCA","Produto chegou com defeito","late-exchange-01"));
  envioSalvo.entregueEm=java.time.LocalDateTime.now().minusDays(91);expedicoes.saveAndFlush(envioSalvo);
  assertThrows(IllegalArgumentException.class,()->atendimento.solicitar(p.getId(),email,item.getId(),1,"TROCA","Produto chegou com defeito","late-exchange-02"));
  assertEquals(false,atendimento.acompanhar(p.getId(),email).get("podeSolicitar"));
 }
 @SuppressWarnings("unchecked")
 @Test void deliveredOrderAsksForReviewOfEachProduct() throws Exception {
  var p=pedido();String email=p.getUsuario().getEmail();Long produtoId=p.getItens().get(0).getProduto().getId();
  assertTrue(((List<?>)atendimento.acompanhar(p.getId(),email).get("avaliacoes")).isEmpty(),"antes da entrega");
  despachar(p);
  assertTrue(((List<?>)atendimento.acompanhar(p.getId(),email).get("avaliacoes")).isEmpty(),"enviado, ainda não entregue");
  atendimento.confirmarRecebimento(p.getId(),email);
  var lista=(List<AvaliacaoService.ItemAvaliacao>)atendimento.acompanhar(p.getId(),email).get("avaliacoes");
  assertEquals(1,lista.size());assertEquals(produtoId,lista.get(0).produtoId());assertNull(lista.get(0).nota());
  mvc.perform(post("/api/store/products/"+produtoId+"/reviews").with(user(email).roles("CLIENTE")).with(csrf())
    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"nota\":4,\"comentario\":\"Chegou certinho\"}"))
   .andExpect(status().isOk());
  lista=(List<AvaliacaoService.ItemAvaliacao>)atendimento.acompanhar(p.getId(),email).get("avaliacoes");
  assertEquals(4,lista.get(0).nota());assertEquals("Chegou certinho",lista.get(0).comentario());
 }
 @Test void boletoIsNotOffered(@Autowired PagamentoService pagamentosService) {
  var erro=assertThrows(IllegalArgumentException.class,()->pagamentosService.mapearMetodo("boleto"));
  assertTrue(erro.getMessage().contains("Pix ou cartão"));
  assertEquals(Pagamento.MetodoPagamento.PIX,pagamentosService.mapearMetodo("pix"));
  assertEquals(Pagamento.MetodoPagamento.CARTAO_CREDITO,pagamentosService.mapearMetodo("cartao"));
 }
}
