package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BauService {
  @org.springframework.beans.factory.annotation.Autowired private EstoqueService estoque;
  @org.springframework.beans.factory.annotation.Autowired private RecompensaOpcaoRepository opcoes;
  @org.springframework.beans.factory.annotation.Autowired private EventoComunidadeLinhaRepository linhasComunidade;
  @org.springframework.beans.factory.annotation.Autowired private DigitalService digitais;
  private final BauItemRepository itens;
  private final ProdutoRepository produtos;
  private final UsuarioRepository usuarios;
  private final PedidoRepository pedidos;
  private final PedidoMovimentacaoRepository movimentos;
  private final NotificacaoService notificacoes;

  public BauService(BauItemRepository itens, ProdutoRepository produtos, UsuarioRepository usuarios,
      PedidoRepository pedidos, PedidoMovimentacaoRepository movimentos, NotificacaoService notificacoes) {
    this.itens = itens;
    this.produtos = produtos;
    this.usuarios = usuarios;
    this.pedidos = pedidos;
    this.movimentos = movimentos;
    this.notificacoes = notificacoes;
  }

  public boolean existe(Long usuario, String origem) {
    return itens.findByUsuarioIdAndOrigem(usuario, origem).isPresent();
  }

  @Transactional
  @org.springframework.cache.annotation.CacheEvict(value={"produto", "produtos", "metricas"}, allEntries=true)
  public BauItem conceder(Long usuario, String origem, String titulo, Produto produto) {
    usuarios.findLockedById(usuario).orElseThrow();
    var anterior = itens.findByUsuarioIdAndOrigem(usuario, origem);
    if (anterior.isPresent()) return anterior.get();
    if (produto != null) {
      produto = produtos.findLockedById(produto.getId()).orElseThrow();
      if (produto.getTipo() != Produto.Tipo.FISICO || produto.getEstoque() < 1)
        throw new IllegalStateException("Prêmio sem estoque disponível para reserva.");

    }
    var item = new BauItem();
    item.usuarioId = usuario;
    item.origem = origem;
    item.titulo = titulo;
    item.produto = produto;
    itens.saveAndFlush(item);
    if(produto!=null) estoque.reservar(produto,1,"BAU:"+item.id);
    return item;
  }

  /** Prêmio físico com opções guardado sem escolha (fim da temporada): o estoque fica para a escolha. */
  @Transactional
  public BauItem guardarParaEscolher(Long usuario, String origem, String titulo) {
    return conceder(usuario, origem, titulo, null);
  }

  /** Prêmio de uma linha de chegada da Missão da Comunidade ("COMUNIDADE-<evento>-<marco>"), ou null. */
  private Produto premioComunidade(BauItem item) {
    if (!item.origem.startsWith("COMUNIDADE-")) return null;
    String[] partes = item.origem.split("-");
    try {
      return linhasComunidade.findById(new EventoComunidadeLinha.Chave(Long.valueOf(partes[1]), Integer.valueOf(partes[2])))
          .map(l -> l.produto).orElse(null);
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** Recompensa do passe a que o item se refere ("PASSE-<id>"), ou null. */
  private static Long recompensaDoItem(BauItem item) {
    if (!item.origem.startsWith("PASSE-")) return null;
    try {
      return Long.valueOf(item.origem.substring(6));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  @Transactional
  @org.springframework.cache.annotation.CacheEvict(value={"produto", "produtos", "metricas"}, allEntries=true)
  public void escolher(String email, Long id, Long produtoId) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    var item = itens.findLockedById(id).orElseThrow();
    if (!usuario.getId().equals(item.usuarioId))
      throw new org.springframework.security.access.AccessDeniedException("Recompensa pertence a outra conta.");
    Long recompensa = recompensaDoItem(item);
    Produto daComunidade = item.produto == null ? premioComunidade(item) : null;
    if (daComunidade != null) {
      receberComunidade(usuario, item, produtos.findLockedById(daComunidade.getId()).orElseThrow());
      return;
    }
    if (item.produto != null || recompensa == null)
      throw new IllegalStateException("Este prêmio já foi escolhido.");
    var opcao = opcoes.findByRecompensaIdOrderByIdAsc(recompensa).stream()
        .filter(o -> o.produto.getId().equals(produtoId)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Escolha uma das opções do prêmio."));
    var produto = produtos.findLockedById(opcao.produto.getId()).orElseThrow();
    if (produto.getTipo() != Produto.Tipo.FISICO || produto.getEstoque() < 1)
      throw new IllegalStateException("Esta opção acabou. Escolha outra.");
    item.produto = produto;
    item.titulo = produto.nomeCompra();
    estoque.reservar(produto, 1, "BAU:" + item.id);
  }

  /** Receber o prêmio da comunidade: físico reserva o estoque agora (e segue para "Solicitar entrega");
   *  digital vira um pedido de recompensa de valor zero, liberado na hora em "Meus digitais". */
  private void receberComunidade(Usuario usuario, BauItem item, Produto produto) {
    if (produto.getEstoque() < 1) throw new IllegalStateException("Este prêmio está sem estoque agora. Tente mais tarde.");
    item.titulo = produto.nomeCompra();
    if (produto.getTipo() == Produto.Tipo.FISICO) {
      item.produto = produto;
      estoque.reservar(produto, 1, "BAU:" + item.id);
      return;
    }
    var pedido = new Pedido();
    pedido.setUsuario(usuario);
    pedido.setRecompensa(true);
    pedido.setNumero(NumeroPedido.novo("RC"));
    pedido.setStatus(Pedido.Status.ENTREGUE);
    pedido.setSubtotal(BigDecimal.ZERO);
    pedido.setTotal(BigDecimal.ZERO);
    pedido.setFrete(BigDecimal.ZERO);
    pedido.setEnderecoEntrega("Entrega digital na conta");
    pedido.setObservacoes("Recompensa do Baú #" + item.id + " · " + item.origem);
    var linha = new ItemPedido();
    linha.setPedido(pedido);
    linha.setProduto(produto);
    linha.setTipo(Produto.Tipo.DIGITAL);
    linha.setQuantidade(1);
    linha.setPrecoUnitario(BigDecimal.ZERO);
    pedido.setItens(new ArrayList<>(List.of(linha)));
    pedidos.saveAndFlush(pedido);
    item.produto = produto;
    item.pedido = pedido;
    movimentos.save(new PedidoMovimentacao(pedido.getId(), pedido.getStatus(), "Prêmio digital entregue pelo Baú"));
    digitais.entregarPremio(pedido);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> listar(String email) {
    var usuario = usuarios.findByEmail(email).orElseThrow();
    var lista = itens.findByUsuarioIdOrderByIdDesc(usuario.getId());
    var aEscolher = lista.stream().filter(i -> i.produto == null).map(BauService::recompensaDoItem)
        .filter(Objects::nonNull).toList();
    Map<Long, List<RecompensaOpcao>> opcoesPorRecompensa = aEscolher.isEmpty() ? Map.of()
        : opcoes.findByRecompensaIdInOrderByIdAsc(aEscolher).stream()
            .collect(java.util.stream.Collectors.groupingBy(o -> o.recompensa.getId()));
    return lista.stream().map(item -> {
      Long recompensa = recompensaDoItem(item); // null em selos VIP e outros itens fora do passe
      Produto daComunidade = item.produto == null ? premioComunidade(item) : null;
      List<Produto> escolhas = daComunidade != null ? List.of(daComunidade)
          : item.produto != null || recompensa == null ? List.of()
          : opcoesPorRecompensa.getOrDefault(recompensa, List.of()).stream().map(o -> o.produto).toList();
      boolean digital = item.produto != null ? item.produto.getTipo() == Produto.Tipo.DIGITAL
          : daComunidade != null && daComunidade.getTipo() == Produto.Tipo.DIGITAL;
      var dados = new LinkedHashMap<String, Object>();
      dados.put("id", item.id);
      dados.put("titulo", item.titulo);
      dados.put("origem", item.origem);
      dados.put("fisico", !digital && (item.produto != null || !escolhas.isEmpty()));
      dados.put("digital", digital);
      dados.put("imagem", item.produto != null ? item.produto.getImagemUrl()
          : java.util.stream.Stream.concat(escolhas.stream().filter(Produto::isVisualizavel), escolhas.stream())
              .map(Produto::getImagemUrl).filter(Objects::nonNull).findFirst().orElse(null));
      dados.put("angulos", item.produto != null ? item.produto.visualizador()
          : escolhas.stream().map(Produto::visualizador).filter(m -> !m.isEmpty()).findFirst().orElse(Map.of()));
      dados.put("pedidoId", item.pedido == null ? null : item.pedido.getId());
      dados.put("estado", item.pedido == null ? (escolhas.isEmpty() ? "NO_BAU" : daComunidade != null ? "RECEBER" : "ESCOLHER")
          : item.pedido.getStatus().name());
      dados.put("podeSolicitar", item.produto != null && !digital
          && (item.pedido == null || item.pedido.getStatus() == Pedido.Status.CANCELADO));
      dados.put("escolhas", escolhas.stream().map(p -> Map.of("produtoId", p.getId(),
          "nome", p.nomeCompra(), "disponivel", p.getEstoque() > 0)).toList());
      dados.put("criadoEm", item.criadoEm);
      return (Map<String, Object>) dados;
    }).toList();
  }

  @Transactional
  public Long solicitar(String email, Long id, CheckoutForm endereco) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    var item = itens.findLockedById(id).orElseThrow();
    if (!usuario.getId().equals(item.usuarioId))
      throw new org.springframework.security.access.AccessDeniedException("Recompensa pertence a outra conta.");
    if (item.produto == null || item.produto.getTipo() != Produto.Tipo.FISICO) throw new IllegalArgumentException("Este item não exige entrega.");
    if (item.pedido != null && item.pedido.getStatus() != Pedido.Status.CANCELADO)
      return item.pedido.getId();
    var pedido = new Pedido();
    pedido.setUsuario(usuario);
    pedido.setRecompensa(true);
    pedido.setNumero(NumeroPedido.novo("RC"));
    pedido.setStatus(Pedido.Status.CONFIRMADO);
    pedido.setSubtotal(BigDecimal.ZERO);
    pedido.setTotal(BigDecimal.ZERO);
    pedido.setFrete(BigDecimal.ZERO);
    pedido.setNomeDestinatario(endereco.getNomeDestinatario());
    pedido.setTelefoneContato(endereco.getTelefoneContato());
    pedido.setCepEntrega(endereco.getCep());
    pedido.setCidadeEntrega(endereco.getCidade());
    pedido.setEstadoEntrega(endereco.getUf().toUpperCase(Locale.ROOT));
    pedido.setComplementoEntrega(endereco.getComplemento());
    pedido.setEnderecoEntrega(endereco.getEnderecoCompleto());
    pedido.setObservacoes("Recompensa do Baú #" + item.id + " · " + item.origem);
    var linha = new ItemPedido();
    linha.setPedido(pedido);
    linha.setProduto(item.produto);
    linha.setQuantidade(1);
    linha.setPrecoUnitario(BigDecimal.ZERO);
    pedido.setItens(new ArrayList<>(List.of(linha)));
    pedidos.save(pedido);
    item.pedido = pedido;
    movimentos.save(new PedidoMovimentacao(pedido.getId(), pedido.getStatus(), "Entrega solicitada pelo Baú"));
    notificacoes.registrar(usuario.getId(), "Entrega de recompensa solicitada",
        item.titulo, "/pedidos/" + pedido.getId());
    return pedido.getId();
  }
}
