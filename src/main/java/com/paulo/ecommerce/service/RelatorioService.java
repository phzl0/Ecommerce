package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.PedidoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relatórios de vendas do admin e exportação em CSV (separador ";" e vírgula decimal, que o Excel
 * em português abre direto). Venda = pedido pago: confirmado, enviado ou entregue; recompensas e
 * remessas de troca ficam de fora.
 */
@Service
public class RelatorioService {
  public static final int MAXIMO_DIAS = 366;
  private static final Set<Pedido.Status> PAGOS =
      EnumSet.of(Pedido.Status.CONFIRMADO, Pedido.Status.ENVIADO, Pedido.Status.ENTREGUE);
  private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  public record Periodo(LocalDate inicio, LocalDate fim) {
    public Periodo {
      if (inicio == null || fim == null || fim.isBefore(inicio))
        throw new IllegalArgumentException("Informe um período válido.");
      if (ChronoUnit.DAYS.between(inicio, fim) >= MAXIMO_DIAS)
        throw new IllegalArgumentException("O período pode ter no máximo " + MAXIMO_DIAS + " dias.");
    }

    public static Periodo ultimosDias(int dias) {
      LocalDate hoje = LocalDate.now();
      return new Periodo(hoje.minusDays(dias - 1L), hoje);
    }
  }

  public record Totais(
      long pedidos, BigDecimal receita, BigDecimal produtos, BigDecimal frete, BigDecimal descontos,
      BigDecimal reembolsado, BigDecimal ticketMedio) {}

  public record Dia(LocalDate dia, long pedidos, BigDecimal receita) {}

  public record ProdutoVendido(String nome, String sku, Produto.Tipo tipo, long quantidade, BigDecimal receita) {}

  public record Relatorio(
      Periodo periodo, Totais totais, BigDecimal receitaFisicos, BigDecimal receitaDigitais,
      long pedidosCancelados, List<Dia> dias, List<ProdutoVendido> produtos) {}

  private final PedidoRepository pedidos;

  public RelatorioService(PedidoRepository pedidos) {
    this.pedidos = pedidos;
  }

  private List<Pedido> doPeriodo(Periodo p) {
    return pedidos.doPeriodo(p.inicio().atStartOfDay(), p.fim().plusDays(1).atStartOfDay());
  }

  static boolean venda(Pedido p) {
    return PAGOS.contains(p.getStatus()) && !p.isRecompensa() && p.getPedidoOrigemId() == null;
  }

  @Transactional(readOnly = true)
  public Relatorio vendas(Periodo periodo) {
    var todos = doPeriodo(periodo);
    var vendas = todos.stream().filter(RelatorioService::venda).toList();
    BigDecimal receita = soma(vendas, Pedido::getTotal);
    BigDecimal produtos = soma(vendas, Pedido::getSubtotal);
    BigDecimal frete = soma(vendas, Pedido::getFrete);
    BigDecimal descontos = soma(vendas, Pedido::getDesconto);
    BigDecimal reembolsado = soma(vendas, Pedido::getValorReembolsado);
    BigDecimal ticket =
        vendas.isEmpty() ? BigDecimal.ZERO
            : receita.divide(BigDecimal.valueOf(vendas.size()), 2, RoundingMode.HALF_UP);

    Map<LocalDate, long[]> contagem = new TreeMap<>();
    Map<LocalDate, BigDecimal> receitaDia = new TreeMap<>();
    for (LocalDate d = periodo.inicio(); !d.isAfter(periodo.fim()); d = d.plusDays(1)) {
      contagem.put(d, new long[1]);
      receitaDia.put(d, BigDecimal.ZERO);
    }
    BigDecimal fisicos = BigDecimal.ZERO, digitais = BigDecimal.ZERO;
    Map<String, ProdutoVendido> porProduto = new LinkedHashMap<>();
    for (Pedido p : vendas) {
      LocalDate d = p.getDataPedido().toLocalDate();
      contagem.get(d)[0]++;
      receitaDia.merge(d, p.getTotal(), BigDecimal::add);
      for (ItemPedido i : itens(p)) {
        BigDecimal valor = i.getPrecoUnitario().multiply(BigDecimal.valueOf(i.getQuantidade()));
        if (i.getTipo() == Produto.Tipo.DIGITAL) digitais = digitais.add(valor);
        else fisicos = fisicos.add(valor);
        String chave = i.getSkuSnapshot() != null ? i.getSkuSnapshot() : i.getNomeSnapshot();
        porProduto.merge(
            chave,
            new ProdutoVendido(i.getNomeSnapshot(), i.getSkuSnapshot(), i.getTipo(), i.getQuantidade(), valor),
            (a, b) -> new ProdutoVendido(a.nome(), a.sku(), a.tipo(), a.quantidade() + b.quantidade(),
                a.receita().add(b.receita())));
      }
    }
    List<Dia> dias = new ArrayList<>();
    contagem.forEach((d, c) -> dias.add(new Dia(d, c[0], receitaDia.get(d))));
    var ranking = porProduto.values().stream()
        .sorted(Comparator.comparing(ProdutoVendido::receita).reversed()).limit(20).toList();
    long cancelados = todos.stream().filter(p -> p.getStatus() == Pedido.Status.CANCELADO).count();
    return new Relatorio(periodo,
        new Totais(vendas.size(), receita, produtos, frete, descontos, reembolsado, ticket),
        fisicos, digitais, cancelados, dias, ranking);
  }

  /** Todos os pedidos do período (inclusive cancelados e pendentes), um por linha. */
  @Transactional(readOnly = true)
  public String csvPedidos(Periodo periodo) {
    var csv = new StringBuilder("﻿");
    linha(csv, "Pedido", "Número", "Data", "Cliente", "E-mail", "Status", "Pagamento", "Tipo",
        "Itens", "Produtos", "Desconto", "Frete", "Total", "Reembolsado", "Venda");
    for (Pedido p : doPeriodo(periodo)) {
      var itens = itens(p);
      boolean fisico = itens.stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
      boolean digital = itens.stream().anyMatch(i -> i.getTipo() == Produto.Tipo.DIGITAL);
      linha(csv,
          String.valueOf(p.getId()), p.getNumero(), p.getDataPedido().format(DATA_HORA),
          p.getUsuario() == null ? "" : p.getUsuario().getNome(),
          p.getUsuario() == null ? "" : p.getUsuario().getEmail(),
          String.valueOf(p.getStatus()),
          p.getPagamento() == null ? "" : String.valueOf(p.getPagamento().getStatus()),
          fisico && digital ? "Misto" : digital ? "Digital" : "Físico",
          String.valueOf(itens.stream().mapToInt(ItemPedido::getQuantidade).sum()),
          dinheiro(p.getSubtotal()), dinheiro(p.getDesconto()), dinheiro(p.getFrete()),
          dinheiro(p.getTotal()), dinheiro(p.getValorReembolsado()), venda(p) ? "Sim" : "Não");
    }
    return csv.toString();
  }

  /** Linhas de clientes já resumidas (ver ClienteAdminService); CPF sai mascarado. */
  public String csvClientes(List<ClienteAdminService.Linha> clientes) {
    var csv = new StringBuilder("﻿");
    linha(csv, "Cliente", "Nome", "E-mail", "CPF", "Cadastro", "Pedidos", "Valor pago",
        "Último pedido", "Termos aceitos", "Situação");
    for (var l : clientes) {
      var u = l.cliente();
      linha(csv, String.valueOf(u.getId()), u.getNome(), u.getEmail(),
          l.cpfMascarado() == null ? "Pendente" : l.cpfMascarado(),
          u.getCriadoEm() == null ? "" : u.getCriadoEm().format(DATA),
          String.valueOf(l.resumo().pedidos()), dinheiro(l.resumo().valorPago()),
          l.resumo().ultimoPedido() == null ? "" : l.resumo().ultimoPedido().format(DATA),
          u.getTermosVersao() == null ? "" : u.getTermosVersao(),
          u.isBloqueado() ? "Bloqueada" : "Ativa");
    }
    return csv.toString();
  }

  private static List<ItemPedido> itens(Pedido p) {
    return p.getItens() == null ? List.of() : p.getItens();
  }

  private static BigDecimal soma(List<Pedido> lista, java.util.function.Function<Pedido, BigDecimal> campo) {
    return lista.stream().map(campo).filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static String dinheiro(BigDecimal valor) {
    return valor == null ? "0,00" : valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
  }

  static void linha(StringBuilder csv, String... campos) {
    for (int i = 0; i < campos.length; i++) {
      if (i > 0) csv.append(';');
      csv.append(celula(campos[i]));
    }
    csv.append("\r\n");
  }

  /** Aspas sempre; prefixo ' em textos que o Excel executaria como fórmula. */
  static String celula(String valor) {
    String v = valor == null ? "" : valor;
    if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0 && !v.matches("-?[0-9]+(,[0-9]+)?")) v = "'" + v;
    return "\"" + v.replace("\"", "\"\"") + "\"";
  }
}
