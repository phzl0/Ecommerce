package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.exception.CarrinhoVazioException;
import com.paulo.ecommerce.exception.EstoqueInsuficienteException;
import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.PedidoMovimentacao;
import com.paulo.ecommerce.model.Pagamento;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PedidoRepository;
import com.paulo.ecommerce.repository.PedidoMovimentacaoRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PedidoService {
  @org.springframework.beans.factory.annotation.Autowired private CompreJuntoService compreJunto;
  @org.springframework.beans.factory.annotation.Autowired private CadastroTitular titular;
  @org.springframework.beans.factory.annotation.Autowired private CupomCampanhaService cuponsCampanha;
  @org.springframework.beans.factory.annotation.Autowired private ProdutoService catalogo;

  @org.springframework.beans.factory.annotation.Autowired private PasseService passes;
  @org.springframework.beans.factory.annotation.Autowired private NotificacaoService notificacoes;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.PedidoExpedicaoRepository expedicoes;
  @org.springframework.beans.factory.annotation.Autowired private EstoqueService estoque;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.PedidoPacoteRepository pacotes;
  @org.springframework.beans.factory.annotation.Autowired private VendedorFinanceiroService financeiro;
  @org.springframework.beans.factory.annotation.Autowired private DigitalService digitais;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.BauItemRepository bauItens;
  private final PedidoRepository pedidoRepository;
  private final PedidoMovimentacaoRepository movimentacoes;
  private final ProdutoRepository produtoRepository;
  private final UsuarioRepository usuarioRepository;
  private final CarrinhoService carrinhoService;
  private final EmailService emailService;
  private final FreteService freteService;

  public PedidoService(
      PedidoRepository pedidoRepository,
      PedidoMovimentacaoRepository movimentacoes,
      ProdutoRepository produtoRepository,
      UsuarioRepository usuarioRepository,
      CarrinhoService carrinhoService,
      EmailService emailService,
      FreteService freteService) {
    this.freteService = freteService;
    this.pedidoRepository = pedidoRepository;
    this.movimentacoes = movimentacoes;
    this.produtoRepository = produtoRepository;
    this.usuarioRepository = usuarioRepository;
    this.carrinhoService = carrinhoService;
    this.emailService = emailService;
  }

  @org.springframework.cache.annotation.CacheEvict(
      value = {"produto", "produtos", "metricas"},
      allEntries = true)
  @Transactional
  public Pedido finalizarPedido(
      String emailUsuario, CheckoutForm checkoutForm, HttpSession session) {
    Usuario usuario =
        usuarioRepository
            .findLockedByEmail(emailUsuario)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));

    List<CheckoutItemRequest> itensCarrinho =
        carrinhoService.getCarrinho(session).stream()
            .map(item -> new CheckoutItemRequest(item.getProdutoId(), item.getQuantidade()))
            .toList();

    Pedido pedido = criarPedido(usuario, checkoutForm, itensCarrinho);
    carrinhoService.limpar(session);
    return pedido;
  }

  @org.springframework.cache.annotation.CacheEvict(
      value = {"produto", "produtos", "metricas"},
      allEntries = true)
  @Transactional
  public Pedido finalizarPedidoApi(
      String emailUsuario,
      CheckoutForm checkoutForm,
      List<CheckoutItemRequest> itensRequest,
      String idempotencyKey) {
    Usuario usuario =
        usuarioRepository
            .findLockedByEmail(emailUsuario)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));

    String key = usuario.getId() + "-" + idempotencyKey;
    var existente = pedidoRepository.findByUsuarioIdAndCheckoutKey(usuario.getId(), key);
    if (existente.isPresent()) return existente.get();
    Pedido pedido = criarPedido(usuario, checkoutForm, itensRequest);
    pedido.setCheckoutKey(key);
    return pedidoRepository.save(pedido);
  }

  public record Cotacao(BigDecimal subtotal, BigDecimal frete, BigDecimal desconto, BigDecimal total,
      Map<Long, BigDecimal> precos, String cupomErro, int xpExtra,
      Integer prazoMin, Integer prazoMax, boolean freteGratis, boolean precisaUf,
      BigDecimal descontoPix, BigDecimal economiaPix, Map<Long, Integer> estoques, boolean soDigital,
      EstimativaEntrega.Estimativa entrega, BigDecimal faltaFreteGratis, BigDecimal descontoCombo) {}

  public Cotacao cotar(String email, String cupom, List<CheckoutItemRequest> itens) {
    return cotar(email, cupom, itens, null, false);
  }

  /**
   * {@code uf} da entrega: sem ela, pedidos com item físico ainda não têm frete (precisaUf).
   * {@code precos} e o frete usam o preço normal; {@code subtotal} já sai com o desconto do Pix, se
   * escolhido. {@code economiaPix} é quanto se ganha (ou se ganharia) pagando com Pix.
   * {@code estoques} traz quanto dá para comprar de cada item (0 = fora de venda): acima disso a conta
   * considera só o que existe, e a vitrine ajusta a sacola. Criar o pedido continua recusando a diferença.
   * {@code faltaFreteGratis}: quanto falta em produtos (0 = já ganhou; null = a compra não tem essa regra).
   */
  @Transactional(readOnly = true)
  public Cotacao cotar(String email, String cupom, List<CheckoutItemRequest> itens, String uf, boolean pix) {
    Map<Long, Integer> quantidades = new HashMap<>();
    for (var item : itens) quantidades.merge(item.produtoId(), item.quantidade(), Integer::sum);
    Map<Long, BigDecimal> precos = new HashMap<>();
    BigDecimal cheio = BigDecimal.ZERO;
    int xpExtra = 0;
    List<FreteService.Item> paraFrete = new ArrayList<>();
    Map<Long, Integer> estoques = new HashMap<>();
    quantidades.keySet().forEach(id -> estoques.put(id, 0));
    for (var produto : produtoRepository.findAllById(quantidades.keySet())) {
      if (!catalogo.disponivelNaLoja(produto) || produto.getEstoque() <= 0) continue;
      estoques.put(produto.getId(), produto.getEstoque());
      int quantidade = Math.min(quantidades.get(produto.getId()), produto.getEstoque());
      paraFrete.add(new FreteService.Item(produto, quantidade));
      precos.put(produto.getId(), produto.getPreco());
      xpExtra = Math.addExact(xpExtra, Math.multiplyExact(produto.xpExtraAtual(), quantidade));
      cheio = cheio.add(produto.getPreco().multiply(BigDecimal.valueOf(quantidade)));
    }
    validarSubtotal(cheio);
    var linhas = compreJunto.precificar(paraFrete.stream().map(i -> new CompreJuntoService.Item(i.produto(), i.quantidade())).toList());
    BigDecimal normal = soma(linhas, false), noPix = soma(linhas, true);
    BigDecimal economiaPix = normal.subtract(noPix);
    BigDecimal subtotal = pix ? noPix : normal;
    var cotacaoFrete = freteService.cotar(uf, paraFrete, cheio);
    boolean precisaUf = cotacaoFrete.valor() == null;
    BigDecimal frete = precisaUf ? BigDecimal.ZERO : cotacaoFrete.valor();
    BigDecimal desconto = BigDecimal.ZERO;
    String cupomErro = null;
    if (cupom != null && !cupom.isBlank()) {
      if (email == null) {
        cupomErro = "Entre na sua conta para aplicar um cupom.";
      } else {
        var usuario = usuarioRepository.findByEmail(email).orElseThrow();
        try {
          desconto = cuponsCampanha.ehCampanha(cupom)
              ? cuponsCampanha.consultar(usuario, cupom, subtotal)
              : passes.consultarDescontoCupom(usuario, cupom, subtotal);
        } catch (IllegalArgumentException | IllegalStateException erro) {
          cupomErro = erro.getMessage();
        }
      }
    }
    return new Cotacao(subtotal, frete, desconto, subtotal.add(frete).subtract(desconto), precos, cupomErro, xpExtra,
        cotacaoFrete.prazoMin(), cotacaoFrete.prazoMax(), cotacaoFrete.gratis(), precisaUf,
        pix ? economiaPix : BigDecimal.ZERO, economiaPix, estoques,
        !paraFrete.isEmpty() && paraFrete.stream().noneMatch(i -> i.produto().getTipo() == Produto.Tipo.FISICO),
        EstimativaEntrega.antesDoPagamento(cotacaoFrete.prazoMin(), cotacaoFrete.prazoMax(),
            freteService.config().getHoraCorte(), java.time.LocalDateTime.now()),
        faltaFreteGratis(paraFrete, cheio), cheio.subtract(normal));
  }

  private static BigDecimal somaItens(List<ItemPedido> itens, java.util.function.Function<ItemPedido, BigDecimal> preco) {
    return itens.stream().map(i -> preco.apply(i).multiply(BigDecimal.valueOf(i.getQuantidade()))).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static BigDecimal soma(List<CompreJuntoService.Linha> linhas, boolean pix) {
    return linhas.stream().map(l -> l.total(pix)).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private BigDecimal faltaFreteGratis(List<FreteService.Item> itens, BigDecimal produtos) {
    BigDecimal gratisAcima = freteService.config().gratisAcima;
    if (gratisAcima == null || itens.stream().noneMatch(i -> i.produto().getTipo() == Produto.Tipo.FISICO)) return null;
    return gratisAcima.subtract(produtos).max(BigDecimal.ZERO);
  }

  /** Só pedidos com produto físico precisam de endereço, destinatário e telefone. */
  @Transactional(readOnly = true)
  public boolean precisaEntrega(List<CheckoutItemRequest> itens) {
    return produtoRepository.findAllById(itens.stream().map(CheckoutItemRequest::produtoId).distinct().toList())
        .stream().anyMatch(p -> p.getTipo() == Produto.Tipo.FISICO);
  }

  private Pedido criarPedido(
      Usuario usuario, CheckoutForm checkoutForm, List<CheckoutItemRequest> itensCarrinho) {

    titular.verificar(usuario);
    if (itensCarrinho.isEmpty()) {
      throw new CarrinhoVazioException();
    }

    Pedido pedido = new Pedido();
    pedido.setUsuario(usuario);
    pedido.setNumero(NumeroPedido.novo("LC"));
    String destinatario = checkoutForm.getNomeDestinatario();
    pedido.setNomeDestinatario(destinatario == null || destinatario.isBlank() ? usuario.getNome() : destinatario);
    pedido.setTelefoneContato(checkoutForm.getTelefoneContato());
    pedido.setCepEntrega(checkoutForm.getCep());
    pedido.setCidadeEntrega(checkoutForm.getCidade());
    pedido.setEstadoEntrega(checkoutForm.getUf() == null ? null : checkoutForm.getUf().toUpperCase(Locale.ROOT));
    pedido.setComplementoEntrega(checkoutForm.getComplemento());
    pedido.setObservacoes(checkoutForm.getObservacoes());
    pedido.setEnderecoEntrega(checkoutForm.getLogradouro() == null ? null : checkoutForm.getEnderecoCompleto());
    List<CompreJuntoService.Item> pedidos = new ArrayList<>();
    for (CheckoutItemRequest ci :
        itensCarrinho.stream()
            .sorted(Comparator.comparing(CheckoutItemRequest::produtoId))
            .toList()) {
      Produto produto =
          produtoRepository
              .findLockedById(ci.produtoId())
              .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", ci.produtoId()));

      validarDisponibilidade(produto, ci.quantidade());
      pedidos.add(new CompreJuntoService.Item(produto, ci.quantidade()));
    }
    List<ItemPedido> itens = new ArrayList<>();
    for (var linha : compreJunto.precificar(pedidos)) {
      Produto produto = linha.produto();
      ItemPedido item = new ItemPedido();
      item.setPedido(pedido);
      item.setProduto(produto);
      item.setTipo(produto.getTipo());
      item.setXpExtraSnapshot(produto.xpExtraAtual());
      item.setGarantiaMeses(catalogo.garantiaMeses(produto));
      item.setQuantidade(linha.quantidade());
      item.setPrecoUnitario(checkoutForm.isPix() ? linha.precoPix() : linha.precoNormal());
      item.setPrecosDaCompra(linha.precoNormal(), linha.precoPix());
      if (produto.getVendedor() != null) {
        // Marketplace: de quem é, quem envia e a comissão da categoria ficam gravados na compra.
        item.setVendedor(produto.getVendedor());
        item.setEnvioPor(produto.getEnvioPor());
        item.setComissaoPercentual(produto.getCategoria() == null ? new BigDecimal("12.00") : produto.getCategoria().getComissaoPercentual());
      }
      itens.add(item);
    }

    BigDecimal subtotal = somaItens(itens, ItemPedido::getPrecoUnitario), normal = somaItens(itens, ItemPedido::getPrecoNormal);
    // Frete grátis conta o preço de catálogo: quem paga com Pix ou leva o conjunto não perde o benefício.
    BigDecimal cheio = somaItens(itens, i -> i.getProduto().getPreco());
    validarSubtotal(cheio);
    pedido.setSubtotal(subtotal);
    pedido.setDescontoPix(normal.subtract(subtotal));
    pedido.setDescontoCombo(cheio.subtract(normal));
    var frete = freteService.cotar(pedido.getEstadoEntrega(),
        itens.stream().map(i -> new FreteService.Item(i.getProduto(), i.getQuantidade())).toList(), cheio);
    if (frete.valor() == null) throw new IllegalArgumentException("Informe o endereço de entrega.");
    pedido.setFrete(frete.valor());
    pedido.setPrazoEntrega(frete.prazoMin(), frete.prazoMax());
    pedido.setHoraCorte(frete.prazoMax() == null ? null : freteService.config().getHoraCorte());
    pedido.setTotal(subtotal.add(pedido.getFrete()));
    pedido.setItens(itens);
    Pedido salvo = pedidoRepository.saveAndFlush(pedido);
    // Marketplace: um pacote por vendedor que envia o próprio produto (o da LEVEL segue na expedição).
    itens.stream().filter(i -> i.getVendedor() != null && i.getTipo() == Produto.Tipo.FISICO && i.getEnvioPor() == Produto.Envio.VENDEDOR)
        .map(ItemPedido::getVendedor).distinct().forEach(v -> {
          var pacote = new com.paulo.ecommerce.model.PedidoPacote();
          pacote.pedidoId = pedido.getId();
          pacote.vendedor = v;
          var doPacote = itens.stream().filter(i -> i.getVendedor() == v && i.getEnvioPor() == Produto.Envio.VENDEDOR && i.getTipo() == Produto.Tipo.FISICO)
              .map(i -> new FreteService.Item(i.getProduto(), i.getQuantidade())).toList();
          BigDecimal cheioPacote = doPacote.stream().map(i -> i.produto().getPreco().multiply(BigDecimal.valueOf(i.quantidade()))).reduce(BigDecimal.ZERO, BigDecimal::add);
          var cotacao = freteService.cotar(pedido.getEstadoEntrega(), doPacote, cheioPacote);
          pacote.frete = cotacao.valor() == null ? BigDecimal.ZERO : cotacao.valor();
          pacotes.save(pacote);
        });
    Map<Long,Integer> totais = new java.util.TreeMap<>();
    for(var item : itens) totais.merge(item.getProduto().getId(),item.getQuantidade(),Math::addExact);
    for(var entry : totais.entrySet()) estoque.reservar(produtoRepository.findLockedById(entry.getKey()).orElseThrow(),entry.getValue(),"PEDIDO:"+salvo.getId());
    digitais.reservar(salvo);
    if (checkoutForm.getCupom() != null && !checkoutForm.getCupom().isBlank()) {
      String cupom = checkoutForm.getCupom();
      salvo.setDesconto(cuponsCampanha.ehCampanha(cupom)
          ? cuponsCampanha.aplicar(usuario, cupom, salvo)
          : passes.usarCupom(usuario, cupom, salvo));
      salvo.setTotal(salvo.getSubtotal().add(salvo.getFrete()).subtract(salvo.getDesconto()));
      salvo = pedidoRepository.save(salvo);
    }
    String mensagem = "Acompanhe o pedido " + salvo.getNumero() + " na sua conta.";
    if (salvo.getDesconto().signum() > 0) mensagem += " Cupom aplicado.";
    notificacoes.registrar(usuario.getId(), "Pedido recebido", mensagem, "/pedidos/" + salvo.getId());
    emailService.enviarConfirmacaoPedido(salvo);
    return salvo;
  }

  public List<Pedido> listarPorUsuario(String email) {
    Usuario usuario = usuarioRepository.findByEmail(email).orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));
    return pedidoRepository.findByUsuarioIdOrderByDataPedidoDesc(usuario.getId());
  }

  public List<Pedido> listarTodos() {
    return pedidoRepository.findAll(Sort.by("dataPedido").descending());
  }

  @Transactional
  public Pedido bloquearPedido(Long id) {
    return pedidoRepository.findLockedById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id));
  }

  @Transactional
  public Pedido bloquearPedidoParaConciliacao(Long id) {
    // Checkout and purchase XP lock the customer before any shared stock is changed.
    String email = pedidoRepository.findOwnerEmail(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id));
    usuarioRepository.findLockedByEmail(email)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Usuario", 0L));
    return bloquearPedido(id);
  }

  public Pedido buscarPorId(Long id) {
    return pedidoRepository.findByIdComDetalhes(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id));
  }

  public Pedido buscarPorIdDoUsuario(Long id, String emailUsuario) {
    Pedido pedido = buscarPorId(id);
    if (!pedido.getUsuario().getEmail().equalsIgnoreCase(emailUsuario)) {
      throw new org.springframework.security.access.AccessDeniedException(
          "Pedido nao pertence ao usuario autenticado.");
    }
    return pedido;
  }

  public List<PedidoMovimentacao> historico(Long id) {
    return movimentacoes.findByPedidoIdOrderByIdDesc(id);
  }

  public List<Pedido.Status> acoesOperacionais(Pedido pedido) {
    List<Pedido.Status> acoes = new ArrayList<>();
    boolean fisico = pedido.getTemporadaPasseId() == null && pedido.getItens()!=null && pedido.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
    boolean pagamentoAprovado = pedido.isRecompensa() || pedido.getPedidoOrigemId()!=null || (pedido.getPagamento() != null
        && pedido.getPagamento().getStatus() == Pagamento.StatusPagamento.APROVADO);
    if (fisico && pagamentoAprovado && pedido.getStatus() == Pedido.Status.CONFIRMADO) {
      acoes.add(Pedido.Status.ENVIADO);
    }
    if (fisico && pagamentoAprovado && pedido.getStatus() == Pedido.Status.ENVIADO) {
      acoes.add(Pedido.Status.ENTREGUE);
    }
    if ((!pagamentoAprovado && pedido.getStatus() == Pedido.Status.PENDENTE)
        || ((pedido.isRecompensa() || pedido.getPedidoOrigemId()!=null) && pedido.getStatus() == Pedido.Status.CONFIRMADO)) {
      acoes.add(Pedido.Status.CANCELADO);
    }
    return acoes;
  }

  @org.springframework.cache.annotation.CacheEvict(
      value = {"produto", "produtos", "metricas"}, allEntries = true)
  @Transactional
  public void atualizarStatusOperacional(Long id, Pedido.Status status) {
    Pedido pedido = bloquearPedido(id);
    if (!acoesOperacionais(pedido).contains(status)) {
      throw new IllegalStateException("Esta ação não está disponível para o estado atual do pedido.");
    }
    aplicarStatus(pedido, status);
  }

  @org.springframework.cache.annotation.CacheEvict(
      value = {"produto", "produtos", "metricas"},
      allEntries = true)
  @Transactional
  public void atualizarStatus(Long id, Pedido.Status status) {
    Pedido pedido =
        pedidoRepository
            .findLockedById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id));
    aplicarStatus(pedido, status);
  }

  private void aplicarStatus(Pedido pedido, Pedido.Status status) {
    if (pedido.getStatus() == status) return;
    if (pedido.getStatus() == Pedido.Status.CANCELADO
        || status == Pedido.Status.PENDENTE
        || (status == Pedido.Status.CONFIRMADO && pedido.getStatus() != Pedido.Status.PENDENTE))
      throw new IllegalStateException("Transição de pedido inválida.");
    if (status == Pedido.Status.ENVIADO && pedido.getStatus() != Pedido.Status.CONFIRMADO)
      throw new IllegalStateException("Confirme o pagamento antes do envio.");
    if (status == Pedido.Status.ENVIADO && pedido.getCancelamentoSolicitadoEm() != null)
      throw new IllegalStateException("O cliente pediu o cancelamento. Confirme o reembolso em vez de enviar.");
    if (status == Pedido.Status.ENTREGUE && pedido.getStatus() != Pedido.Status.ENVIADO)
      throw new IllegalStateException("O pedido ainda não foi enviado.");
    if (status == Pedido.Status.CONFIRMADO
        && (pedido.getPagamento() == null
            || pedido.getPagamento().getStatus()
                != com.paulo.ecommerce.model.Pagamento.StatusPagamento.APROVADO))
      throw new IllegalStateException("Pagamento ainda não aprovado.");
    if (status == Pedido.Status.CANCELADO) {
      if (pedido.getPagamento() != null
          && pedido.getPagamento().getStatus()
              == com.paulo.ecommerce.model.Pagamento.StatusPagamento.APROVADO)
        throw new IllegalStateException(
            "O pagamento aprovado precisa ser estornado no provedor antes do cancelamento.");
      if (pedido.getStatus() == Pedido.Status.PENDENTE
          || pedido.getStatus() == Pedido.Status.CONFIRMADO) devolverEstoque(pedido);
    }
    if(status == Pedido.Status.CONFIRMADO && pedido.getTemporadaPasseId()==null) digitais.liberar(pedido);
    if(status == Pedido.Status.CANCELADO) digitais.revogar(pedido);
    if(status == Pedido.Status.ENVIADO) {
      // Marketplace: o pacote da LEVEL só existe com item físico dela; os dos vendedores precisam ter saído todos.
      if(pedido.getItens().stream().anyMatch(ItemPedido::enviadoPelaLevel)) {
        var envio=expedicoes.findById(pedido.getId()).orElseThrow(()->new IllegalStateException("Separe e confira os itens antes de enviar."));
        if(!("CONFERIDO".equals(envio.etapa) || "ENVIADO".equals(envio.etapa)) || envio.transportadora==null || envio.codigo==null)
          throw new IllegalStateException("Conferência e rastreamento são obrigatórios para o envio.");
        if(envio.enviadoEm==null){envio.etapa="ENVIADO";envio.enviadoEm=java.time.LocalDateTime.now();}
      } else if(expedicoes.findById(pedido.getId()).isEmpty()) {
        // Só pacotes de vendedores: o registro de envio do pedido nasce aqui, com o rastreio do primeiro pacote,
        // para a linha do tempo, os prazos de devolução e a entrega funcionarem como nos pedidos da LEVEL.
        var primeiro=pacotes.findByPedidoIdOrderByIdAsc(pedido.getId()).stream().findFirst().orElse(null);
        var envio=new com.paulo.ecommerce.model.PedidoExpedicao();envio.pedidoId=pedido.getId();envio.etapa="ENVIADO";envio.enviadoEm=java.time.LocalDateTime.now();
        if(primeiro!=null){envio.transportadora=primeiro.transportadora;envio.codigo=primeiro.codigo;envio.url=primeiro.url;}
        expedicoes.save(envio);
      }
      if(pacotes.findByPedidoIdOrderByIdAsc(pedido.getId()).stream().anyMatch(x->x.etapa==com.paulo.ecommerce.model.PedidoPacote.Etapa.A_ENVIAR))
        throw new IllegalStateException("Ainda há pacote de vendedor por enviar.");
      if(!acoesOperacionais(pedido).contains(status))throw new IllegalStateException("Pedido não autorizado para envio.");
      if(pedido.isRecompensa()) bauItens.findByPedidoId(pedido.getId()).ifPresent(b -> estoque.consumir("BAU:"+b.id,false));
      else estoque.consumir("PEDIDO:"+pedido.getId(),false);
    }
    if(status == Pedido.Status.ENTREGUE) {
      expedicoes.findById(pedido.getId()).ifPresent(e -> { e.etapa="ENTREGUE";e.entregueEm=java.time.LocalDateTime.now(); });
      pacotes.findByPedidoIdOrderByIdAsc(pedido.getId()).forEach(x -> { x.etapa=com.paulo.ecommerce.model.PedidoPacote.Etapa.ENTREGUE; x.entregueEm=java.time.LocalDateTime.now(); });
      financeiro.registrarVendas(pedido, java.time.LocalDate.now());
    }
    pedido.setStatus(status);
    pedidoRepository.save(pedido);
    String titulo = switch (status) {
      case CONFIRMADO -> "Pagamento confirmado";
      case ENVIADO -> "Pedido enviado";
      case ENTREGUE -> "Pedido entregue";
      case CANCELADO -> "Pedido cancelado";
      case PENDENTE -> throw new IllegalStateException("Transição de pedido inválida.");
    };
    registrarMovimentacao(pedido, titulo);
    notificarStatus(pedido, titulo);
    emailService.enviarAtualizacaoStatus(pedido);
  }

  @org.springframework.cache.annotation.CacheEvict(
      value = {"produto", "produtos", "metricas"},
      allEntries = true)
  @Transactional
  public void cancelarPedido(Long id, String emailUsuario) {
    Pedido pedido =
        pedidoRepository
            .findLockedById(id)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id));

    if (!pedido.getUsuario().getEmail().equals(emailUsuario)) {
      throw new org.springframework.security.access.AccessDeniedException(
          "Pedido nao pertence ao usuario.");
    }

    if (pedido.getStatus() != Pedido.Status.PENDENTE) {
      throw new RuntimeException("Apenas pedidos pendentes podem ser cancelados.");
    }

    devolverEstoque(pedido);

    pedido.setStatus(Pedido.Status.CANCELADO);
    pedidoRepository.save(pedido);
    registrarMovimentacao(pedido, "Pedido cancelado pelo cliente");
    notificarStatus(pedido, "Pedido cancelado");
  }

  @org.springframework.cache.annotation.CacheEvict(
      value = {"produto", "produtos", "metricas"},
      allEntries = true)
  @Transactional
  public void expirarReserva(Long id) {
    Pedido pedido = bloquearPedido(id);
    if (pedido.getStatus() != Pedido.Status.PENDENTE
        || !pedido.getDataPedido().isBefore(java.time.LocalDateTime.now().minusHours(24))) return;
    if (pedido.getPagamento() != null
        && pedido.getPagamento().getStatus()
            == com.paulo.ecommerce.model.Pagamento.StatusPagamento.APROVADO) return;
    devolverEstoque(pedido);
    pedido.setStatus(Pedido.Status.CANCELADO);
    pedidoRepository.save(pedido);
    registrarMovimentacao(pedido, "Reserva do pedido expirada");
    notificarStatus(pedido, "Reserva do pedido expirada");
  }

  void registrarTrocaPagamento(Pedido pedido, boolean pix) {
    registrarMovimentacao(pedido, "Cliente trocou a forma de pagamento para " + (pix ? "Pix" : "cartão")
        + " · novo total " + SituacaoPedido.moeda(pedido.getTotal()));
  }

  private void registrarMovimentacao(Pedido pedido, String descricao) {
    movimentacoes.save(new PedidoMovimentacao(pedido.getId(), pedido.getStatus(), descricao));
  }

  private void notificarStatus(Pedido pedido, String titulo) {
    notificacoes.registrar(pedido.getUsuario().getId(), titulo,
        "Pedido " + pedido.getNumero(), "/pedidos/" + pedido.getId());
  }

  private void devolverEstoque(Pedido pedido) {
    if (pedido.getTemporadaPasseId() != null || pedido.isRecompensa()) return;
    estoque.liberar("PEDIDO:"+pedido.getId());
    digitais.revogar(pedido);
  }

  private void validarDisponibilidade(Produto produto, int quantidade) {
    if (!catalogo.disponivelNaLoja(produto) || quantidade <= 0 || produto.getEstoque() < quantidade) {
      throw new EstoqueInsuficienteException(produto.getNome());
    }
  }

  private void validarSubtotal(BigDecimal subtotal) {
    if (subtotal.compareTo(new BigDecimal("9999999.99")) > 0)
      throw new IllegalArgumentException("O valor deste pedido excede o limite suportado.");
  }
}
