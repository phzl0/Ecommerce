package com.paulo.ecommerce.service;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.util.*;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
@Service
@Transactional
public class PosVendaService {
 @org.springframework.beans.factory.annotation.Autowired private DigitalEntregaRepository digitais;
 @org.springframework.beans.factory.annotation.Autowired private PedidoReembolsoRepository reembolsos;
 @org.springframework.beans.factory.annotation.Autowired private PedidoRepository pedidoRepo;
 @org.springframework.beans.factory.annotation.Autowired private ImpactoReembolsoService impactos;
 @org.springframework.beans.factory.annotation.Autowired private ReclamacaoService reclamacoes;
 @org.springframework.beans.factory.annotation.Autowired private AvaliacaoService avaliacoes;
 @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy private CancelamentoService cancelamentos;
 public ImpactoReembolsoService.Aviso preverSolicitacao(Long id,String email,Long itemId,int quantidade) {
  var p=pedidos.buscarPorIdDoUsuario(id,email);
  var item=p.getItens().stream().filter(i->i.getId().equals(itemId)).findFirst().orElseThrow(()->new IllegalArgumentException("Item não pertence ao pedido."));
  if(quantidade<1||quantidade>item.getQuantidade())throw new IllegalArgumentException("Quantidade inválida.");
  var bruto=item.getPrecoUnitario().multiply(java.math.BigDecimal.valueOf(quantidade));
  var valor=p.getSubtotal().signum()==0?java.math.BigDecimal.ZERO:bruto.multiply(p.getSubtotal().subtract(p.getDesconto())).divide(p.getSubtotal(),2,java.math.RoundingMode.DOWN);
  valor=valor.min(p.getTotal().subtract(p.getValorReembolsado()));
  return impactos.prever(p,valor);
 }
 public Long solicitarComAviso(Long pedido,String email,Long item,int quantidade,String tipo,String motivo,String chave,String token,boolean ciente){
  pedidos.bloquearPedidoParaConciliacao(pedido);
  if(!ciente)throw new IllegalArgumentException("Leia e confirme o aviso antes de solicitar.");
  var aviso=preverSolicitacao(pedido,email,item,quantidade);
  if(!aviso.token().equals(token))throw new IllegalStateException("O progresso mudou. Atualize o aviso antes de enviar.");
  return solicitar(pedido,email,item,quantidade,tipo,motivo,chave);
 }
 private final PedidoService pedidos;
 private final PedidoDevolucaoRepository devolucoes;
 private final PedidoAtendimentoRepository mensagens;
 private final PedidoExpedicaoRepository expedicoes;
 private final ProdutoRepository produtos;
 private final EstoqueService estoque;
 private final NotificacaoService notificacoes;
 @org.springframework.beans.factory.annotation.Autowired private PedidoPacoteRepository pacotes;
 public PosVendaService(PedidoService p,PedidoDevolucaoRepository d,PedidoAtendimentoRepository m,PedidoExpedicaoRepository e,ProdutoRepository pr,EstoqueService s,NotificacaoService n) {
  pedidos=p;devolucoes=d;mensagens=m;expedicoes=e;produtos=pr;estoque=s;notificacoes=n;
 }
 private Pedido cliente(Long id,String email) {
  var p=pedidos.bloquearPedido(id);
  if(!p.getUsuario().getEmail().equalsIgnoreCase(email))throw new AccessDeniedException("Pedido pertence a outra conta.");
  return p;
 }
 @org.springframework.beans.factory.annotation.Autowired private AnexoService anexos;
 @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy private EmailService emails;
 public void mensagemCliente(Long pedido,String email,String texto,String chave) {mensagemCliente(pedido,email,texto,chave,List.of());}
 public void mensagemCliente(Long pedido,String email,String texto,String chave,List<Long> fotos) {
  var p=cliente(pedido,email);validar(chave,8,72,"identificador");var m=mensagem(p,texto,"CLI:"+chave,email,true,true);
  anexos.vincular(p.getUsuario().getId(),fotos,AnexoCliente.Contexto.ATENDIMENTO,m.id);
 }
 public Long solicitarComAviso(Long pedido,String email,Long item,int quantidade,String tipo,String motivo,String chave,String token,boolean ciente,List<Long> fotos){
  Long id=solicitarComAviso(pedido,email,item,quantidade,tipo,motivo,chave,token,ciente);
  anexos.vincular(pedidos.buscarPorIdDoUsuario(pedido,email).getUsuario().getId(),fotos,AnexoCliente.Contexto.DEVOLUCAO,id);return id;
 }
 public void mensagemAdmin(Long pedido,String autor,String texto,String chave,boolean publico) {
  var p=pedidos.bloquearPedido(pedido);validar(chave,8,72,"identificador");
  boolean nova=mensagens.findByPedidoIdAndChave(pedido,"ADM:"+chave).isEmpty();var m=mensagem(p,texto,"ADM:"+chave,autor,publico,false);
  if(nova&&publico)emails.enviarRespostaAtendimento(p,"Nova resposta no atendimento",m.mensagem);
 }
 private PedidoAtendimento mensagem(Pedido p,String texto,String chave,String autor,boolean publico,boolean cliente) {
  validar(texto,2,2000,"mensagem");validar(chave,8,80,"identificador");
  var existente=mensagens.findByPedidoIdAndChave(p.getId(),chave);if(existente.isPresent())return existente.get();
  var m=new PedidoAtendimento();m.pedidoId=p.getId();m.chave=chave;m.mensagem=texto.strip();m.autor=autor;m.publico=publico;m.cliente=cliente;mensagens.save(m);
  if(publico&&!cliente)notificar(p,"Nova resposta no atendimento");
  return m;
 }
 public Long solicitar(Long pedido,String email,Long itemId,int quantidade,String tipo,String motivo,String chave) {
  var p=cliente(pedido,email);validar(chave,8,80,"identificador");validar(motivo,10,1000,"motivo");
  if(!Set.of("TROCA","DEVOLUCAO").contains(tipo))throw new IllegalArgumentException("Escolha troca ou devolução.");
  var existente=devolucoes.findByPedidoIdAndChave(pedido,chave);if(existente.isPresent())return existente.get().id;
  var item=p.getItens().stream().filter(i->i.getId().equals(itemId)).findFirst().orElseThrow(()->new IllegalArgumentException("Item não pertence ao pedido."));
  var envio=expedicoes.findById(pedido).orElse(null);
  if(item.getTipo()!=Produto.Tipo.FISICO || envio==null || !Set.of("ENVIADO","ENTREGUE").contains(envio.etapa))
    throw new IllegalArgumentException("Solicitações de produtos físicos ficam disponíveis após o envio. Para outros casos, use o atendimento.");
  verificarPrazo(tipo,envio.entregueEm,LocalDateTime.now());
  if(quantidade<1 || quantidade>item.getQuantidade()-devolucoes.quantidadeSolicitada(itemId))
    throw new IllegalArgumentException("Quantidade excede os itens disponíveis para solicitação.");
  var d=new PedidoDevolucao();d.pedidoId=pedido;d.itemId=itemId;d.quantidade=quantidade;d.tipo=tipo;d.motivo=motivo.strip();d.chave=chave;devolucoes.save(d);
  notificar(p,"Solicitação recebida");emails.enviarDevolucao(p,d);return d.id;
 }
 @org.springframework.cache.annotation.CacheEvict(value={"produto","produtos","metricas"},allEntries=true)
 public void atualizar(Long pedido,Long id,String acao,int repor,String resposta,String autor) {
  var p=pedidos.bloquearPedido(pedido);var d=devolucoes.findById(id).orElseThrow();
  if(!d.pedidoId.equals(pedido))throw new IllegalArgumentException("Solicitação não pertence ao pedido.");
  validar(resposta,5,1000,"resposta ao cliente");
  String destino=switch(acao){case "autorizar"->"AUTORIZADA";case "recusar"->"RECUSADA";case "receber"->"RECEBIDA";case "concluir"->"CONCLUIDA";default->throw new IllegalArgumentException("Ação inválida.");};
  if(d.estado.equals(destino))return;
  boolean permitido=switch(acao){case "autorizar","recusar"->"SOLICITADA".equals(d.estado);case "receber"->"AUTORIZADA".equals(d.estado);case "concluir"->"RECEBIDA".equals(d.estado);default->false;};
  if(!permitido)throw new IllegalStateException("Ação não disponível para esta etapa.");
  if("receber".equals(acao)) {
   if(repor<0 || repor>d.quantidade)throw new IllegalArgumentException("Informe entre zero e a quantidade devolvida para reposição.");
   var item=p.getItens().stream().filter(i->i.getId().equals(d.itemId)).findFirst().orElseThrow();
   if(item.getTipo()!=Produto.Tipo.FISICO)throw new IllegalStateException("Somente produtos físicos podem voltar ao estoque.");
   var produto=produtos.findLockedById(item.getProduto().getId()).orElseThrow();
   produto.setEstoque(Math.addExact(produto.getEstoque(),repor));
   estoque.registrar(produto,repor,"DEVOLUCAO","Conferência da solicitação #"+id,autor);
   d.reposta=repor;d.recebidoEm=LocalDateTime.now();d.conferidoPor=autor;
  }
  d.estado=destino;d.resposta=resposta.strip();
  // Append each public decision instead of losing prior answers on the request.
  mensagem(p,"Solicitação #"+id+" · "+destino+"\n"+resposta,"DEV:"+id+":"+destino,autor,true,false);
  emails.enviarDevolucao(p,d);
 }
 /** Autoriza (quando ainda em análise) ou renova o código de postagem de uma devolução autorizada. */
 public void informarPostagem(Long pedido,Long id,String codigo,java.time.LocalDate ate,String resposta,String autor) {
  var p=pedidos.bloquearPedido(pedido);var d=devolucoes.findById(id).orElseThrow();
  if(!d.pedidoId.equals(pedido))throw new IllegalArgumentException("Solicitação não pertence ao pedido.");
  String limpo=codigo==null?"":codigo.strip();
  if(!limpo.matches("[A-Za-z0-9 ./-]{4,60}"))throw new IllegalArgumentException("Código de postagem: de 4 a 60 letras e números.");
  var hoje=java.time.LocalDate.now();
  if(ate==null||ate.isBefore(hoje)||ate.isAfter(hoje.plusDays(60)))throw new IllegalArgumentException("Informe até quando postar: de hoje a 60 dias.");
  if("SOLICITADA".equals(d.estado)){
   // O código entra antes da autorização para o cliente receber um único e-mail, já com ele.
   d.codigoPostagem=limpo;d.postarAte=ate;atualizar(pedido,id,"autorizar",0,resposta,autor);
   notificar(p,"Código de postagem da devolução disponível");return;
  }
  if(!"AUTORIZADA".equals(d.estado))throw new IllegalStateException("O código de postagem só vale para devoluções autorizadas e ainda não recebidas.");
  if(limpo.equals(d.codigoPostagem)&&ate.equals(d.postarAte))return;
  d.codigoPostagem=limpo;d.postarAte=ate;
  notificar(p,"Código de postagem da devolução disponível");emails.enviarDevolucao(p,d);
 }
 private void notificar(Pedido p,String titulo) {notificacoes.registrar(p.getUsuario().getId(),titulo,"Pedido "+p.getNumero(),"/pedidos/"+p.getId());}
 private void validar(String v,int min,int max,String campo) {
  if(v==null || v.strip().length()<min || v.length()>max)throw new IllegalArgumentException("Confira o campo "+campo+" ("+min+" a "+max+" caracteres).");
 }
 public record Rastreio(String etapa,String transportadora,String codigo,String url,LocalDateTime enviadoEm,LocalDateTime entregueEm) {}
 public record MensagemView(Long id,String mensagem,String autor,LocalDateTime criadoEm,List<Long> fotos) {}
 public record SolicitacaoView(Long id,Long itemId,int quantidade,String tipo,String estado,String motivo,String resposta,int reposta,Long pedidoTrocaId,String codigoPostagem,java.time.LocalDate postarAte,List<Long> fotos) {}
 public record ItemView(Long id,String nome,int quantidade,long disponivel) {}
 @Transactional(readOnly=true)
 public Map<String,Object> acompanhar(Long id,String email) {
  var p=pedidos.buscarPorIdDoUsuario(id,email);var e=expedicoes.findById(id).orElse(null);
  boolean fisico=p.getTemporadaPasseId()==null&&p.getItens().stream().anyMatch(i->i.getTipo()==Produto.Tipo.FISICO);
  String etapa=e==null?(fisico?(p.getStatus()==Pedido.Status.CONFIRMADO?"NA_FILA":p.getStatus().name()):"SEM_ENVIO"):e.etapa;
  if(p.getStatus()==Pedido.Status.CANCELADO && (e==null || e.enviadoEm==null) && !Set.of("ENVIADO","ENTREGUE").contains(etapa))etapa="CANCELADO";
  var rastreio=new Rastreio(etapa,e==null?null:e.transportadora,e==null?null:e.codigo,e==null?null:e.url,e==null?null:e.enviadoEm,e==null?null:e.entregueEm);
  var mapa=new LinkedHashMap<String,Object>();mapa.put("rastreio",rastreio);
  // Marketplace: cada vendedor que envia o próprio produto tem o seu pacote e o seu rastreio.
  mapa.put("pacotes",pacotes.findByPedidoIdOrderByIdAsc(id).stream().map(x->{var v=new LinkedHashMap<String,Object>();v.put("loja",x.vendedor.getNomeLoja());v.put("etapa",x.etapa.name());v.put("transportadora",x.transportadora);v.put("codigo",x.codigo);v.put("url",x.url);v.put("enviadoEm",x.enviadoEm);return v;}).toList());mapa.put("etapas",LinhaDoTempoPedido.montar(p,e,fisico,digitais.findByPedidoIdOrderByIdAsc(id).stream().map(d->d.liberadoEm).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null)));mapa.put("fisico",fisico);
  var conversa=mensagens.findTop100ByPedidoIdAndPublicoTrueOrderByIdDesc(id);var fotosConversa=anexos.de(AnexoCliente.Contexto.ATENDIMENTO,conversa.stream().map(m->m.id).toList());
  mapa.put("mensagens",conversa.stream().map(m->new MensagemView(m.id,m.mensagem,m.cliente?"Você":m.autor.startsWith(VendedorPosVendaService.PREFIXO_LOJA)?m.autor.substring(VendedorPosVendaService.PREFIXO_LOJA.length()):"Atendimento LEVEL",m.criadoEm,fotosConversa.getOrDefault(m.id,List.of()))).toList());
  var retornos=devolucoes.findByPedidoIdOrderByIdDesc(id);var fotosRetornos=anexos.de(AnexoCliente.Contexto.DEVOLUCAO,retornos.stream().map(d->d.id).toList());
  mapa.put("solicitacoes",retornos.stream().map(d->new SolicitacaoView(d.id,d.itemId,d.quantidade,d.tipo,d.estado,d.motivo,d.resposta,d.reposta,d.pedidoTrocaId,"AUTORIZADA".equals(d.estado)?d.codigoPostagem:null,"AUTORIZADA".equals(d.estado)?d.postarAte:null,fotosRetornos.getOrDefault(d.id,List.of()))).toList());
  mapa.put("itens",p.getItens().stream().filter(i->i.getTipo()==Produto.Tipo.FISICO && p.getTemporadaPasseId()==null).map(i->new ItemView(i.getId(),i.getNomeSnapshot(),i.getQuantidade(),Math.max(0,i.getQuantidade()-devolucoes.quantidadeSolicitada(i.getId())))).toList());
  mapa.put("digitais",digitais.findByPedidoIdOrderByIdAsc(id).stream().map(d->Map.of("titulo",d.titulo,"estado",d.estado)).toList());
  mapa.put("pedidoOrigemId",p.getPedidoOrigemId());
  mapa.put("trocas",pedidoRepo.findByPedidoOrigemId(id).stream().map(o->Map.of("id",o.getId(),"numero",o.getNumero(),"status",o.getStatus())).toList());
  mapa.put("valorReembolsado",p.getValorReembolsado());
  mapa.put("reembolsos",reembolsos.findByPedidoIdOrderByIdDesc(id).stream().map(r->Map.of("id",r.id,"valor",r.valor,"estado",r.estado,"impacto",r.impacto,"analiseBeneficios",r.analiseBeneficios&&r.analisadoEm==null)).toList());
  LocalDateTime entregue=e==null?null:e.entregueEm;
  mapa.put("prazoDevolucaoAte",entregue==null?null:entregue.plusDays(DIAS_ARREPENDIMENTO));
  mapa.put("prazoTrocaAte",entregue==null?null:entregue.plusDays(DIAS_GARANTIA));
  mapa.put("podeConfirmarRecebimento",p.getStatus()==Pedido.Status.ENVIADO);
  var rec=reclamacoes.resumo(p);
  mapa.put("prazoRespostaDias",reclamacoes.diasParaResponder());mapa.put("entregaAte",rec.entregaAte());mapa.put("podeReclamarNaoRecebido",rec.podeAbrir());
  mapa.put("reclamacoes",rec.historico().stream().map(r->{var v=new LinkedHashMap<String,Object>();v.put("id",r.id);v.put("estado",r.estado);v.put("relato",r.relato);v.put("abertaEm",r.abertaEm);v.put("responderAte",r.responderAte);v.put("reembolsoAutomaticoEm",reclamacoes.reembolsoAutomaticoEm(r));v.put("resolucao",r.resolucao==null?null:ReclamacaoService.rotulos().get(r.resolucao));v.put("resposta",r.resposta);return v;}).toList());
  mapa.put("avaliacoes",avaliacoes.doPedido(p));
  mapa.put("cancelamento",cancelamentos.situacao(p));
  boolean dentroDeAlgumPrazo=entregue==null || LocalDateTime.now().isBefore(entregue.plusDays(DIAS_GARANTIA));
  mapa.put("podeSolicitar",e!=null && Set.of("ENVIADO","ENTREGUE").contains(e.etapa) && dentroDeAlgumPrazo);return mapa;
 }

 /** Arrependimento (CDC art. 49) e garantia legal de produto durável (CDC art. 26, II), contados da entrega. */
 public static final int DIAS_ARREPENDIMENTO=7;
 public static final int DIAS_GARANTIA=90;

 /** Antes da entrega confirmada não há prazo correndo; depois, devolução vale 7 dias e troca 90. */
 static void verificarPrazo(String tipo,LocalDateTime entregueEm,LocalDateTime agora){
  if(entregueEm==null)return;
  if("DEVOLUCAO".equals(tipo) && agora.isAfter(entregueEm.plusDays(DIAS_ARREPENDIMENTO)))
   throw new IllegalArgumentException("O prazo de devolução por arrependimento (7 dias após a entrega) terminou. Se o produto tem defeito, peça troca ou fale com o atendimento.");
  if("TROCA".equals(tipo) && agora.isAfter(entregueEm.plusDays(DIAS_GARANTIA)))
   throw new IllegalArgumentException("O prazo de troca por defeito (90 dias após a entrega) terminou. Fale com o atendimento.");
 }

 /** O cliente confirma que recebeu o pedido (padrão de marketplace): o pedido vira Entregue. */
 @org.springframework.cache.annotation.CacheEvict(value={"produto","produtos","metricas"},allEntries=true)
 public void confirmarRecebimento(Long id,String email){
  var p=cliente(id,email);
  if(p.getStatus()==Pedido.Status.ENTREGUE)return;
  if(p.getStatus()!=Pedido.Status.ENVIADO)
   throw new IllegalStateException("Você pode confirmar o recebimento depois que o pedido for enviado.");
  pedidos.atualizarStatusOperacional(id,Pedido.Status.ENTREGUE);
  reclamacoes.pedidoRecebido(p);
 }
}
