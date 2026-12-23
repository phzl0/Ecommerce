package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reputação pública do vendedor (marketplace, etapa 6), no formato do termômetro do Mercado Livre: 5 faixas de cor
 * pela proporção de problemas (reclamações, devoluções e cancelamentos depois de pago) sobre os pedidos concluídos.
 * Com menos de 5 pedidos concluídos, "sem reputação ainda". O selo "LEVEL Líder" é só reconhecimento (50 unidades
 * entregues e termômetro verde), sem vantagem paga. Regra fixa e determinística.
 */
@Service
public class ReputacaoVendedorService {
  public static final int MINIMO_PEDIDOS = 5;
  public static final long LIDER_UNIDADES = 50;
  private final ItemPedidoRepository itens;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoDevolucaoRepository devolucoes;
  private final ProdutoRepository produtos;
  @org.springframework.beans.factory.annotation.Autowired private VendedorRepository vendedores;

  public ReputacaoVendedorService(ItemPedidoRepository itens, PedidoReclamacaoRepository reclamacoes,
      PedidoDevolucaoRepository devolucoes, ProdutoRepository produtos) {
    this.itens = itens;
    this.reclamacoes = reclamacoes;
    this.devolucoes = devolucoes;
    this.produtos = produtos;
  }

  /** O que a loja mostra do vendedor. Nunca CNPJ, e-mail, telefone ou dados de recebimento. */
  public record VendedorPublico(String nome, String slug, boolean lojaOficial, long vendas, int nivel, String nivelRotulo,
      boolean lider, int desde, String descricao, long anuncios) {}

  static int nivel(long concluidos, long problemas) {
    if (concluidos < MINIMO_PEDIDOS) return 0;
    double taxa = (double) problemas / concluidos;
    if (taxa <= 0.02) return 5;
    if (taxa <= 0.04) return 4;
    if (taxa <= 0.07) return 3;
    if (taxa <= 0.10) return 2;
    return 1;
  }

  static String rotulo(int nivel) {
    return switch (nivel) {
      case 5 -> "Excelente";
      case 4 -> "Muito boa";
      case 3 -> "Boa";
      case 2 -> "Regular";
      case 1 -> "Ruim";
      default -> "Sem reputação ainda";
    };
  }

  /** Pelo id (o produto pode vir do cache, sem sessão para abrir o vendedor). */
  @Transactional(readOnly = true)
  public VendedorPublico publicoPorId(Long vendedorId) {
    return vendedores.findById(vendedorId).map(this::publico).orElse(null);
  }

  @Transactional(readOnly = true)
  public VendedorPublico publico(Vendedor v) {
    long vendas = itens.unidadesEntregues(v.getId());
    long concluidos = itens.pedidosConcluidos(v.getId());
    var pedidosIds = itens.pedidosDoVendedor(v.getId());
    var meusItens = new java.util.HashSet<Long>();
    for (Long id : pedidosIds) itens.doVendedorNoPedido(id, v.getId()).forEach(i -> meusItens.add(i.getId()));
    long problemas = pedidosIds.isEmpty() ? 0
        : reclamacoes.findByPedidoIdInOrderByIdDesc(pedidosIds).size()
            + devolucoes.findByPedidoIdInOrderByIdDesc(pedidosIds).stream().filter(d -> meusItens.contains(d.itemId)).count()
            + itens.pedidosCanceladosDepoisDePagos(v.getId());
    int nivel = nivel(concluidos, problemas);
    return new VendedorPublico(v.getNomeLoja(), v.getSlug(), v.isLojaOficial(), vendas, nivel, rotulo(nivel),
        nivel == 5 && vendas >= LIDER_UNIDADES, v.getCriadoEm().getYear(), v.getDescricao(),
        produtos.countByVendedorIdAndAtivoTrue(v.getId()));
  }
}
