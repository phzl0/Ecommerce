package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.PedidoExpedicaoRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Impressos da expedição: lista de separação (o que pegar no estoque) e ficha para embalar cada pedido. */
@Service
@Transactional(readOnly = true)
public class SeparacaoService {
  public record Linha(String nome, String sku, int quantidade, List<String> pedidos) {}

  public record Lista(List<Linha> linhas, int pedidos, int unidades) {}

  /** Sem preço nem CPF: é o papel que vai junto da caixa. */
  public record Ficha(Pedido pedido, List<ItemPedido> itens, LocalDate postarAte, boolean naoEnviar) {}

  private static final int LIMITE = 500;

  private final PedidoRepository pedidos;
  private final PedidoExpedicaoRepository expedicoes;
  private final PostagemService postagem;

  public SeparacaoService(PedidoRepository pedidos, PedidoExpedicaoRepository expedicoes, PostagemService postagem) {
    this.pedidos = pedidos;
    this.expedicoes = expedicoes;
    this.postagem = postagem;
  }

  /** Itens físicos dos pedidos ainda não conferidos, somados por produto. */
  public Lista lista() {
    var aSeparar = pedidos.aguardandoEnvio(PageRequest.of(0, LIMITE)).stream()
        .filter(p -> expedicoes.findById(p.getId()).map(e -> "SEPARANDO".equals(e.etapa)).orElse(true)).toList();
    var porProduto = new LinkedHashMap<List<String>, Linha>();
    for (Pedido p : aSeparar)
      for (ItemPedido i : fisicos(p)) {
        var chave = java.util.Arrays.asList(i.getSkuSnapshot(), i.getNomeSnapshot());
        var atual = porProduto.getOrDefault(chave, new Linha(i.getNomeSnapshot(), i.getSkuSnapshot(), 0, List.of()));
        var numeros = new ArrayList<>(atual.pedidos());
        numeros.add("#" + p.getId() + " (" + i.getQuantidade() + ")");
        porProduto.put(chave, new Linha(atual.nome(), atual.sku(), atual.quantidade() + i.getQuantidade(), numeros));
      }
    var linhas = porProduto.values().stream().sorted(Comparator.comparing(Linha::nome)).toList();
    return new Lista(linhas, aSeparar.size(), linhas.stream().mapToInt(Linha::quantidade).sum());
  }

  public Ficha ficha(Long id) {
    var p = pedidos.findById(id)
        .orElseThrow(() -> new com.paulo.ecommerce.exception.RecursoNaoEncontradoException("Pedido", id));
    var itens = fisicos(p);
    if (itens.isEmpty()) throw new IllegalArgumentException("Este pedido não tem item físico para enviar.");
    boolean naoEnviar = p.getStatus() == Pedido.Status.CANCELADO || p.getStatus() == Pedido.Status.PENDENTE
        || p.getCancelamentoSolicitadoEm() != null;
    return new Ficha(p, itens, postagem.prazos(List.of(p)).get(id).postarAte(), naoEnviar);
  }

  private static List<ItemPedido> fisicos(Pedido p) {
    return p.getItens().stream().filter(i -> i.getTipo() == Produto.Tipo.FISICO).toList();
  }
}
