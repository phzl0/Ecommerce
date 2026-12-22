package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.EventoResgateRepository;
import com.paulo.ecommerce.repository.PasseEventoRepository;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.RelatorioService.Periodo;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicadores do teste (CLAUDE.md, seção 7), calculados direto do banco. Admins ficam fora de
 * todas as contagens. Recompensas e remessas de troca não contam como compra.
 */
@Service
public class IndicadoresService {
  public static final int DIAS_PROGRESSAO = 30;
  public static final int NIVEIS_META = 3;

  /** Fração com numerador e denominador, para a tela mostrar "x de y". */
  public record Taxa(long parte, long total) {
    public double percentual() {
      return total == 0 ? 0 : parte * 100.0 / total;
    }
  }

  public record Progressao(Taxa taxa, long aindaNaJanela) {}

  public record Engajamento(Taxa taxa) {}

  public record Funil(long visualizaram, long iniciaramCheckout, long aprovados) {
    public Taxa checkoutSobreVisualizacao() { return new Taxa(iniciaramCheckout, visualizaram); }
    public Taxa aprovadoSobreCheckout() { return new Taxa(aprovados, iniciaramCheckout); }
    public Taxa aprovadoSobreVisualizacao() { return new Taxa(aprovados, visualizaram); }
  }

  public record Recompra(Taxa em60, Taxa em90) {}

  public record Indicadores(
      Periodo periodo, Progressao progressao, Engajamento engajamento,
      Funil funilFisico, Funil funilDigital, Recompra recompraFisico, Recompra recompraDigital) {}

  private final UsuarioRepository usuarios;
  private final PasseXpHistoricoRepository xp;
  private final PasseEventoRepository acoes;
  private final EventoResgateRepository resgates;
  private final PedidoRepository pedidos;
  private final ProdutoRepository produtos;

  public IndicadoresService(
      UsuarioRepository usuarios, PasseXpHistoricoRepository xp, PasseEventoRepository acoes,
      EventoResgateRepository resgates, PedidoRepository pedidos, ProdutoRepository produtos) {
    this.usuarios = usuarios;
    this.xp = xp;
    this.acoes = acoes;
    this.resgates = resgates;
    this.pedidos = pedidos;
    this.produtos = produtos;
  }

  @Transactional(readOnly = true)
  public Indicadores calcular(Periodo periodo) {
    return calcular(periodo, LocalDate.now());
  }

  /** {@code hoje} define quais janelas (30, 60, 90 dias) já se completaram. */
  @Transactional(readOnly = true)
  public Indicadores calcular(Periodo periodo, LocalDate hoje) {
    LocalDateTime inicio = periodo.inicio().atStartOfDay();
    LocalDateTime fim = periodo.fim().plusDays(1).atStartOfDay();
    Set<Long> admins = new HashSet<>();
    usuarios.findByRoleInOrderByNomeAsc(Usuario.Role.EQUIPE).forEach(a -> admins.add(a.getId()));

    // Pedidos do período e dos 90 dias seguintes (janela da recompra).
    List<Pedido> compras = new ArrayList<>();
    for (Pedido p : pedidos.doPeriodo(inicio, fim.plusDays(90)))
      if (p.getUsuario() != null && !admins.contains(p.getUsuario().getId())
          && !p.isRecompensa() && p.getPedidoOrigemId() == null) compras.add(p);
    List<Pedido> doPeriodo = compras.stream().filter(p -> p.getDataPedido().isBefore(fim)).toList();

    return new Indicadores(
        periodo,
        progressao(inicio, fim, hoje),
        engajamento(periodo, inicio, fim, doPeriodo, admins),
        funil(periodo, doPeriodo, admins, Produto.Tipo.FISICO),
        funil(periodo, doPeriodo, admins, Produto.Tipo.DIGITAL),
        recompra(compras, fim, hoje, Produto.Tipo.FISICO),
        recompra(compras, fim, hoje, Produto.Tipo.DIGITAL));
  }

  /**
   * 1. Clientes cadastrados no período que, nos primeiros 30 dias, subiram ao menos 3 níveis só
   * com XP de missões (ações gratuitas). Só entra quem já completou os 30 dias.
   */
  private Progressao progressao(LocalDateTime inicio, LocalDateTime fim, LocalDate hoje) {
    Map<Long, LocalDateTime> cadastro = new HashMap<>();
    long naJanela = 0;
    for (Object[] r : usuarios.clientesCadastrados(inicio, fim)) {
      LocalDateTime em = (LocalDateTime) r[1];
      if (em == null) continue;
      if (em.plusDays(DIAS_PROGRESSAO).isAfter(hoje.atStartOfDay())) naJanela++;
      else cadastro.put((Long) r[0], em);
    }
    // XP líquido por cliente e temporada, dentro da janela de 30 dias.
    Map<Long, Map<Long, int[]>> porCliente = new HashMap<>();
    Map<Long, com.paulo.ecommerce.model.CurvaXp> curvas = new HashMap<>();
    for (List<Long> lote : lotes(cadastro.keySet())) {
      for (Object[] r : xp.xpGratuito(lote)) {
        Long usuario = (Long) r[0];
        LocalDateTime em = (LocalDateTime) r[6];
        if (em == null || !em.isBefore(cadastro.get(usuario).plusDays(DIAS_PROGRESSAO))) continue;
        if (r[1] != null) curvas.computeIfAbsent((Long) r[2], k -> ((com.paulo.ecommerce.model.PasseTemporada) r[1]).curva());
        int liquido = Boolean.TRUE.equals(r[5]) ? 0 : Math.max(0, (Integer) r[3] - (Integer) r[4]);
        int[] soma = porCliente.computeIfAbsent(usuario, k -> new HashMap<>())
            .computeIfAbsent((Long) r[2], k -> new int[] {0});
        soma[0] += liquido;
      }
    }
    long atingiram = porCliente.values().stream()
        .filter(temporadas -> temporadas.entrySet().stream()
            .mapToInt(t -> curvas.containsKey(t.getKey()) ? curvas.get(t.getKey()).liberados(t.getValue()[0]) : 0)
            .sum() >= NIVEIS_META)
        .count();
    return new Progressao(new Taxa(atingiram, cadastro.size()), naJanela);
  }

  /** 2. Clientes ativos no período (ação no passe, XP ou pedido) que resgataram algum evento. */
  private Engajamento engajamento(
      Periodo periodo, LocalDateTime inicio, LocalDateTime fim, List<Pedido> doPeriodo, Set<Long> admins) {
    Set<Long> ativos = new HashSet<>(acoes.usuariosAtivos(periodo.inicio(), periodo.fim()));
    ativos.addAll(xp.usuariosComXp(inicio, fim));
    doPeriodo.forEach(p -> ativos.add(p.getUsuario().getId()));
    ativos.removeAll(admins);
    long engajados = resgates.usuariosQueResgataram(inicio, fim).stream().filter(ativos::contains).count();
    return new Engajamento(new Taxa(engajados, ativos.size()));
  }

  /**
   * 3. Clientes distintos em cada etapa: viram um produto do tipo, criaram pedido com esse tipo,
   * tiveram pedido com esse tipo pago. Visualização só é registrada para quem está logado.
   */
  private Funil funil(Periodo periodo, List<Pedido> doPeriodo, Set<Long> admins, Produto.Tipo tipo) {
    List<Object[]> views = new ArrayList<>();
    Set<Long> produtosVistos = new HashSet<>();
    for (Object[] v : acoes.visualizacoes(periodo.inicio(), periodo.fim())) {
      Long produto = produtoDaReferencia((String) v[1]);
      if (produto == null) continue;
      views.add(new Object[] {v[0], produto});
      produtosVistos.add(produto);
    }
    Map<Long, Produto.Tipo> tipos = new HashMap<>();
    for (List<Long> lote : lotes(produtosVistos))
      produtos.findAllById(lote).forEach(p -> tipos.put(p.getId(), p.getTipo()));
    Set<Long> viram = new HashSet<>();
    for (Object[] v : views) if (tipos.get((Long) v[1]) == tipo) viram.add((Long) v[0]);
    viram.removeAll(admins);
    Set<Long> checkout = new HashSet<>(), pagos = new HashSet<>();
    for (Pedido p : doPeriodo) {
      if (!temTipo(p, tipo)) continue;
      checkout.add(p.getUsuario().getId());
      if (RelatorioService.venda(p)) pagos.add(p.getUsuario().getId());
    }
    return new Funil(viram.size(), checkout.size(), pagos.size());
  }

  /**
   * 4. Clientes com primeira compra paga do tipo no período: quantos compraram de novo (mesmo
   * tipo) em até 60 e 90 dias. Só entra quem já completou a janela.
   */
  private Recompra recompra(List<Pedido> compras, LocalDateTime fim, LocalDate hoje, Produto.Tipo tipo) {
    Map<Long, List<LocalDateTime>> pagosPorCliente = new HashMap<>();
    for (Pedido p : compras)
      if (RelatorioService.venda(p) && temTipo(p, tipo))
        pagosPorCliente.computeIfAbsent(p.getUsuario().getId(), k -> new ArrayList<>()).add(p.getDataPedido());
    long base60 = 0, voltou60 = 0, base90 = 0, voltou90 = 0;
    LocalDateTime agora = hoje.atStartOfDay();
    for (List<LocalDateTime> datas : pagosPorCliente.values()) {
      datas.sort(Comparator.naturalOrder());
      LocalDateTime primeira = datas.get(0);
      if (!primeira.isBefore(fim)) continue; // primeira compra fora do período
      boolean segunda60 = datas.size() > 1 && !datas.get(1).isAfter(primeira.plusDays(60));
      boolean segunda90 = datas.size() > 1 && !datas.get(1).isAfter(primeira.plusDays(90));
      if (!primeira.plusDays(60).isAfter(agora)) { base60++; if (segunda60) voltou60++; }
      if (!primeira.plusDays(90).isAfter(agora)) { base90++; if (segunda90) voltou90++; }
    }
    return new Recompra(new Taxa(voltou60, base60), new Taxa(voltou90, base90));
  }

  /** "produto-123" → 123; referências fora do padrão ficam de fora. */
  private static Long produtoDaReferencia(String ref) {
    if (ref == null || !ref.matches("produto-[0-9]{1,18}")) return null;
    return Long.parseLong(ref.substring(8));
  }

  private static boolean temTipo(Pedido p, Produto.Tipo tipo) {
    if (p.isPasseMensal()) return false;
    List<ItemPedido> itens = p.getItens();
    return itens != null && itens.stream().anyMatch(i -> i.getTipo() == tipo);
  }

  private static List<List<Long>> lotes(Collection<Long> ids) {
    List<Long> todos = new ArrayList<>(ids);
    List<List<Long>> lotes = new ArrayList<>();
    for (int i = 0; i < todos.size(); i += 1000) lotes.add(todos.subList(i, Math.min(todos.size(), i + 1000)));
    return lotes;
  }
}
