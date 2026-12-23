package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Financeiro do marketplace (etapa 4). Decidido em 22/12/2026: o dinheiro fica disponível X dias depois da entrega
 * confirmada e o dono repassa à mão, com comprovante. A comissão é a gravada no item na hora da compra. Cupom da
 * LEVEL não reduz o que o vendedor recebe (o desconto é da LEVEL); o frete do pacote vai para quem posta.
 */
@Service
public class VendedorFinanceiroService {
  private static final BigDecimal CEM = new BigDecimal("100");
  private final VendedorLancamentoRepository lancamentos;
  private final VendedorRepasseRepository repasses;
  private final VendedorRepository vendedores;
  private final ItemPedidoRepository itens;
  private final PedidoPacoteRepository pacotes;
  private final LojaConfigRepository configs;
  private final NotificacaoService notificacoes;

  public VendedorFinanceiroService(VendedorLancamentoRepository lancamentos, VendedorRepasseRepository repasses,
      VendedorRepository vendedores, ItemPedidoRepository itens, PedidoPacoteRepository pacotes,
      LojaConfigRepository configs, NotificacaoService notificacoes) {
    this.lancamentos = lancamentos;
    this.repasses = repasses;
    this.vendedores = vendedores;
    this.itens = itens;
    this.pacotes = pacotes;
    this.configs = configs;
    this.notificacoes = notificacoes;
  }

  public int diasLiberacao() {
    return configs.findById((short) 1).map(c -> c.marketplaceDiasLiberacao).orElse(7);
  }

  @Transactional
  public void definirDiasLiberacao(int dias, String admin) {
    if (dias < 0 || dias > 60) throw new IllegalArgumentException("Liberação do saldo: de 0 a 60 dias após a entrega.");
    var c = configs.findById((short) 1).orElseGet(LojaConfig::new);
    c.marketplaceDiasLiberacao = dias;
    c.atualizadoEm = LocalDateTime.now();
    c.atualizadoPor = admin;
    configs.save(c);
  }

  static BigDecimal comissao(BigDecimal bruto, BigDecimal percentual) {
    BigDecimal p = percentual == null ? BigDecimal.ZERO : percentual;
    return bruto.multiply(p).divide(CEM, 2, RoundingMode.HALF_UP);
  }

  /** Pedido entregue: um lançamento por item de vendedor (uma vez só por item). */
  @Transactional
  public void registrarVendas(Pedido pedido, LocalDate entregueEm) {
    LocalDate liberar = entregueEm.plusDays(diasLiberacao());
    var fretePago = new HashSet<Long>();
    for (var i : itens.findByPedidoIdOrderByIdAsc(pedido.getId())) {
      if (i.getVendedor() == null || lancamentos.existsByItemPedidoIdAndTipo(i.getId(), VendedorLancamento.Tipo.VENDA)) continue;
      Long vendedorId = i.getVendedor().getId();
      var l = new VendedorLancamento();
      l.vendedorId = vendedorId;
      l.pedidoId = pedido.getId();
      l.itemPedidoId = i.getId();
      l.tipo = VendedorLancamento.Tipo.VENDA;
      l.descricao = abreviar(i.getQuantidade() + "x " + i.getNomeSnapshot() + " · pedido " + pedido.getNumero());
      l.bruto = (i.getPrecoNormal() != null ? i.getPrecoNormal() : i.getPrecoUnitario()).multiply(BigDecimal.valueOf(i.getQuantidade()));
      l.comissao = comissao(l.bruto, i.getComissaoPercentual());
      l.frete = BigDecimal.ZERO;
      if (i.getEnvioPor() == Produto.Envio.VENDEDOR && fretePago.add(vendedorId))
        l.frete = pacotes.findByPedidoIdAndVendedorId(pedido.getId(), vendedorId).map(x -> x.frete).orElse(BigDecimal.ZERO);
      l.liquido = l.bruto.subtract(l.comissao).add(l.frete);
      l.liberarEm = liberar;
      lancamentos.save(l);
    }
  }

  /** Reembolso de compra com item de vendedor (etapa 5): desconta do saldo, proporcional ao que voltou. */
  @Transactional
  public void estornar(Long vendedorId, Long pedidoId, String descricao, BigDecimal bruto, BigDecimal comissao) {
    var l = new VendedorLancamento();
    l.vendedorId = vendedorId;
    l.pedidoId = pedidoId;
    l.tipo = VendedorLancamento.Tipo.ESTORNO;
    l.descricao = abreviar(descricao);
    l.bruto = bruto.negate();
    l.comissao = comissao.negate();
    l.frete = BigDecimal.ZERO;
    l.liquido = bruto.subtract(comissao).negate();
    l.liberarEm = LocalDate.now();
    lancamentos.save(l);
  }

  /**
   * Reembolso confirmado num pedido com item de vendedor: cada venda já lançada desse pedido recebe um estorno
   * proporcional ao valor devolvido (valor ÷ total do pedido). Antes da entrega não há venda lançada, então nada muda.
   */
  @Transactional
  public void estornarReembolso(Pedido pedido, BigDecimal valor) {
    if (pedido.getTotal() == null || pedido.getTotal().signum() <= 0 || valor == null || valor.signum() <= 0) return;
    BigDecimal fator = valor.min(pedido.getTotal()).divide(pedido.getTotal(), 6, RoundingMode.HALF_UP);
    for (var venda : lancamentos.findByPedidoIdAndTipo(pedido.getId(), VendedorLancamento.Tipo.VENDA)) {
      BigDecimal bruto = venda.bruto.multiply(fator).setScale(2, RoundingMode.HALF_UP);
      BigDecimal comissao = venda.comissao.multiply(fator).setScale(2, RoundingMode.HALF_UP);
      if (bruto.signum() > 0)
        estornar(venda.vendedorId, pedido.getId(), "Reembolso ao cliente · pedido " + pedido.getNumero(), bruto, comissao);
    }
  }

  public record Linha(LocalDateTime criadoEm, String tipo, String descricao, BigDecimal bruto, BigDecimal comissao,
      BigDecimal frete, BigDecimal liquido, LocalDate liberarEm, boolean repassado) {}

  public record Extrato(BigDecimal disponivel, BigDecimal aLiberar, int diasLiberacao, List<Linha> linhas,
      List<VendedorRepasse> repasses) {}

  @Transactional(readOnly = true)
  public Extrato extrato(Vendedor v) {
    LocalDate hoje = LocalDate.now();
    var linhas = lancamentos.findTop200ByVendedorIdOrderByIdDesc(v.getId()).stream()
        .map(l -> new Linha(l.criadoEm, l.tipo == VendedorLancamento.Tipo.VENDA ? "Venda" : "Estorno", l.descricao, l.bruto,
            l.comissao, l.frete, l.liquido, l.liberarEm, l.repasseId != null)).toList();
    return new Extrato(lancamentos.disponivel(v.getId(), hoje), lancamentos.aLiberar(v.getId(), hoje), diasLiberacao(),
        linhas, repasses.findTop50ByVendedorIdOrderByIdDesc(v.getId()));
  }

  public record Saldo(Long vendedorId, String nomeLoja, String recebimentoFinal, BigDecimal disponivel, BigDecimal aLiberar) {}

  @Transactional(readOnly = true)
  public List<Saldo> saldos() {
    LocalDate hoje = LocalDate.now();
    return lancamentos.comSaldoAberto().stream().map(id -> vendedores.findById(id).orElseThrow())
        .map(v -> new Saldo(v.getId(), v.getNomeLoja(), VendedorService.finalDe(v.getRecebimento()),
            lancamentos.disponivel(v.getId(), hoje), lancamentos.aLiberar(v.getId(), hoje)))
        .sorted(Comparator.comparing(Saldo::disponivel).reversed()).toList();
  }

  @Transactional(readOnly = true)
  public List<VendedorRepasse> ultimosRepasses() { return repasses.findTop100ByOrderByIdDesc(); }

  @Transactional(readOnly = true)
  public Map<Long, String> nomes() {
    var mapa = new HashMap<Long, String>();
    vendedores.findAll().forEach(v -> mapa.put(v.getId(), v.getNomeLoja()));
    return mapa;
  }

  /** Repasse de tudo o que já está disponível. O comprovante (id da transferência ou Pix) é obrigatório. */
  @Transactional
  public VendedorRepasse repassar(Long vendedorId, String comprovante, String admin) {
    String limpo = comprovante == null ? "" : comprovante.strip();
    if (limpo.length() < 4 || limpo.length() > 200) throw new IllegalArgumentException("Informe o comprovante da transferência (4 a 200 caracteres).");
    var v = vendedores.findById(vendedorId).orElseThrow(() -> new IllegalArgumentException("Vendedor não encontrado."));
    var abertos = lancamentos.findByVendedorIdAndRepasseIdIsNullAndLiberarEmLessThanEqual(vendedorId, LocalDate.now());
    BigDecimal total = abertos.stream().map(l -> l.liquido).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (total.signum() <= 0) throw new IllegalArgumentException("Não há saldo disponível para repassar.");
    var r = new VendedorRepasse();
    r.vendedorId = vendedorId;
    r.valor = total;
    r.comprovante = limpo;
    r.pagoPor = admin;
    repasses.save(r);
    abertos.forEach(l -> l.repasseId = r.id);
    notificacoes.registrar(v.getUsuario().getId(), "Repasse enviado",
        "A LEVEL transferiu " + SituacaoPedido.moeda(total) + " para a sua conta.", "/vendedor/financeiro");
    return r;
  }

  private static String abreviar(String texto) {
    return texto.length() <= 200 ? texto : texto.substring(0, 197) + "...";
  }
}
