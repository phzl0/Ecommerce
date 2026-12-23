package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.FreteConfig;
import com.paulo.ecommerce.model.FreteRegiao;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.FreteConfigRepository;
import com.paulo.ecommerce.repository.FreteRegiaoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Frete próprio por região (pela UF de entrega) e peso, com prazo em dias úteis. Fica no lugar da
 * tabela fixa por valor até a integração com o Melhor Envio. O cálculo é sempre do servidor.
 */
@Service
public class FreteService {
  public record Item(Produto produto, int quantidade) {}

  /** {@code valor} é null quando ainda falta a UF de entrega. */
  public record Cotacao(BigDecimal valor, Integer prazoMin, Integer prazoMax, String regiao, boolean gratis) {
    public static final Cotacao SEM_FRETE = new Cotacao(BigDecimal.ZERO, null, null, null, false);
  }

  public record Ajuste(String regiao, BigDecimal valorAte1kg, BigDecimal valorKgAdicional, int prazoMin, int prazoMax) {}

  private static final Map<String, String> REGIAO_POR_UF = Map.ofEntries(
      Map.entry("SP", "SUDESTE"), Map.entry("RJ", "SUDESTE"), Map.entry("MG", "SUDESTE"), Map.entry("ES", "SUDESTE"),
      Map.entry("PR", "SUL"), Map.entry("SC", "SUL"), Map.entry("RS", "SUL"),
      Map.entry("DF", "CENTRO_OESTE"), Map.entry("GO", "CENTRO_OESTE"), Map.entry("MT", "CENTRO_OESTE"),
      Map.entry("MS", "CENTRO_OESTE"),
      Map.entry("BA", "NORDESTE"), Map.entry("SE", "NORDESTE"), Map.entry("AL", "NORDESTE"), Map.entry("PE", "NORDESTE"),
      Map.entry("PB", "NORDESTE"), Map.entry("RN", "NORDESTE"), Map.entry("CE", "NORDESTE"), Map.entry("PI", "NORDESTE"),
      Map.entry("MA", "NORDESTE"),
      Map.entry("AM", "NORTE"), Map.entry("PA", "NORTE"), Map.entry("AC", "NORTE"), Map.entry("RO", "NORTE"),
      Map.entry("RR", "NORTE"), Map.entry("AP", "NORTE"), Map.entry("TO", "NORTE"));

  /** Mesmos valores da migração V20, para bancos criados sem Flyway (testes). */
  private static final List<FreteRegiao> PADRAO = List.of(
      new FreteRegiao("SUDESTE", "Sudeste", "19.90", "4.00", 2, 5),
      new FreteRegiao("SUL", "Sul", "22.90", "4.50", 3, 6),
      new FreteRegiao("CENTRO_OESTE", "Centro-Oeste", "26.90", "5.50", 4, 8),
      new FreteRegiao("NORDESTE", "Nordeste", "29.90", "6.50", 5, 10),
      new FreteRegiao("NORTE", "Norte", "34.90", "7.50", 7, 14));

  private final FreteRegiaoRepository regioes;
  private final FreteConfigRepository configs;

  public FreteService(FreteRegiaoRepository regioes, FreteConfigRepository configs) {
    this.regioes = regioes;
    this.configs = configs;
  }

  public static String regiaoDaUf(String uf) {
    if (uf == null) return null;
    return REGIAO_POR_UF.get(uf.strip().toUpperCase(Locale.ROOT));
  }

  @Transactional(readOnly = true)
  public Cotacao cotar(String uf, List<Item> itens, BigDecimal subtotal) {
    List<Item> fisicos = itens.stream().filter(i -> i.produto().getTipo() == Produto.Tipo.FISICO).toList();
    if (fisicos.isEmpty()) return Cotacao.SEM_FRETE;
    String regiao = regiaoDaUf(uf);
    if (regiao == null) {
      if (uf != null && !uf.isBlank()) throw new IllegalArgumentException("Informe uma UF válida para a entrega.");
      return new Cotacao(null, null, null, null, false);
    }
    FreteConfig cfg = config();
    FreteRegiao r = regioes.findById(regiao).orElseGet(() -> padrao(regiao));
    // Marketplace: cada vendedor que envia o próprio produto é um pacote com frete próprio; o resto sai da LEVEL.
    var pacotes = new java.util.LinkedHashMap<Long, List<Item>>();
    for (Item i : fisicos) {
      var p = i.produto();
      Long chave = p.getVendedor() != null && p.getEnvioPor() == Produto.Envio.VENDEDOR ? p.getVendedor().getId() : 0L;
      pacotes.computeIfAbsent(chave, k -> new java.util.ArrayList<>()).add(i);
    }
    if (pacotes.size() == 1) return cotarPacote(cfg, r, regiao, fisicos, subtotal);
    BigDecimal total = BigDecimal.ZERO;
    Integer min = null, max = null;
    boolean todosGratis = true;
    for (var grupo : pacotes.values()) {
      BigDecimal cheio = grupo.stream().map(i -> i.produto().getPreco().multiply(BigDecimal.valueOf(i.quantidade())))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      var c = cotarPacote(cfg, r, regiao, grupo, cheio);
      total = total.add(c.valor());
      min = min == null ? c.prazoMin() : Math.max(min, c.prazoMin());
      max = max == null ? c.prazoMax() : Math.max(max, c.prazoMax());
      todosGratis &= c.gratis();
    }
    return new Cotacao(total.setScale(2, RoundingMode.HALF_UP), min, max, regiao, todosGratis);
  }

  private Cotacao cotarPacote(FreteConfig cfg, FreteRegiao r, String regiao, List<Item> fisicos, BigDecimal subtotal) {
    int prazoMin = cfg.diasPostagem + r.prazoMinDias;
    int prazoMax = cfg.diasPostagem + r.prazoMaxDias;
    if (cfg.gratisAcima != null && subtotal.compareTo(cfg.gratisAcima) >= 0)
      return new Cotacao(BigDecimal.ZERO, prazoMin, prazoMax, regiao, true);
    BigDecimal peso = BigDecimal.ZERO;
    for (Item i : fisicos) {
      BigDecimal unitario = i.produto().getPesoKg() == null ? cfg.pesoPadraoKg : i.produto().getPesoKg();
      peso = peso.add(unitario.multiply(BigDecimal.valueOf(i.quantidade())));
    }
    // Cada kg (ou fração) acima do primeiro soma o adicional.
    int kgExtras = Math.max(0, peso.subtract(BigDecimal.ONE).setScale(0, RoundingMode.CEILING).intValue());
    BigDecimal valor = r.valorAte1kg.add(r.valorKgAdicional.multiply(BigDecimal.valueOf(kgExtras)));
    return new Cotacao(valor.setScale(2, RoundingMode.HALF_UP), prazoMin, prazoMax, regiao, false);
  }

  /**
   * Texto da previsão: com o pagamento aprovado, vira um intervalo de datas (dias úteis, ver
   * {@link DiasUteis}); antes disso, o prazo em dias úteis a partir da aprovação.
   */
  public static String previsao(Integer min, Integer max, java.time.LocalDate aprovadoEm) {
    if (min == null || max == null) return null;
    if (aprovadoEm == null)
      return "Chega em " + min + (min.equals(max) ? "" : " a " + max) + " dias úteis após a aprovação do pagamento";
    var f = java.time.format.DateTimeFormatter.ofPattern("dd/MM");
    var de = somarDiasUteis(aprovadoEm, min);
    var ate = somarDiasUteis(aprovadoEm, max);
    return de.equals(ate) ? "Previsão de entrega: " + de.format(f)
        : "Previsão de entrega: entre " + de.format(f) + " e " + ate.format(f);
  }

  /**
   * Dia em que o prazo começa a contar: aprovado até a hora de corte, em dia útil, conta no próprio
   * dia; depois dela ou em fim de semana e feriado, no próximo dia útil. Null se ainda não foi pago.
   */
  public static java.time.LocalDate inicioContagem(com.paulo.ecommerce.model.Pedido p) {
    var pg = p.getPagamento();
    return pg == null || pg.getPagoEm() == null ? null : inicioContagem(pg.getPagoEm(), p.getHoraCorte());
  }

  static java.time.LocalDate inicioContagem(LocalDateTime em, Integer horaCorte) {
    var dia = em.toLocalDate();
    if (horaCorte == null) return dia;
    boolean util = DiasUteis.util(dia);
    return util && em.getHour() < horaCorte ? dia : somarDiasUteis(dia, 1);
  }

  static java.time.LocalDate somarDiasUteis(java.time.LocalDate inicio, int dias) {
    var d = inicio;
    for (int n = 0; n < dias; ) {
      d = d.plusDays(1);
      if (DiasUteis.util(d)) n++;
    }
    return d;
  }

  // ── Admin ──────────────────────────────────────────────

  @Transactional
  public List<FreteRegiao> tabela() {
    if (regioes.count() < PADRAO.size())
      for (FreteRegiao p : PADRAO) if (!regioes.existsById(p.regiao)) regioes.save(padrao(p.regiao));
    var ordem = PADRAO.stream().map(r -> r.regiao).toList();
    return regioes.findAll().stream().sorted(Comparator.comparingInt(r -> ordem.indexOf(r.regiao))).toList();
  }

  @Transactional
  public FreteConfig config() {
    return configs.findById((short) 1).orElseGet(() -> {
      var c = new FreteConfig();
      c.gratisAcima = new BigDecimal("299.00");
      c.pesoPadraoKg = new BigDecimal("0.500");
      c.diasPostagem = 1;
      return c;
    });
  }

  @Transactional
  public void salvar(List<Ajuste> ajustes, BigDecimal gratisAcima, BigDecimal pesoPadraoKg, int diasPostagem, int horaCorte, String admin) {
    if (pesoPadraoKg == null || pesoPadraoKg.compareTo(new BigDecimal("0.001")) < 0 || pesoPadraoKg.compareTo(new BigDecimal("100")) > 0)
      throw new IllegalArgumentException("Peso padrão: de 0,001 a 100 kg.");
    if (diasPostagem < 0 || diasPostagem > 30) throw new IllegalArgumentException("Dias para postar: de 0 a 30.");
    if (horaCorte < 1 || horaCorte > 23) throw new IllegalArgumentException("Hora de corte: de 1 a 23.");
    if (gratisAcima != null && gratisAcima.signum() < 0) throw new IllegalArgumentException("Frete grátis: valor inválido.");
    tabela();
    for (Ajuste a : ajustes) {
      var r = regioes.findById(a.regiao()).orElseThrow(() -> new IllegalArgumentException("Região desconhecida."));
      if (a.valorAte1kg() == null || a.valorAte1kg().signum() < 0 || a.valorAte1kg().compareTo(new BigDecimal("999")) > 0
          || a.valorKgAdicional() == null || a.valorKgAdicional().signum() < 0 || a.valorKgAdicional().compareTo(new BigDecimal("999")) > 0)
        throw new IllegalArgumentException(r.nome + ": valores de frete entre R$ 0 e R$ 999.");
      if (a.prazoMin() < 1 || a.prazoMax() < a.prazoMin() || a.prazoMax() > 60)
        throw new IllegalArgumentException(r.nome + ": prazo mínimo a partir de 1 dia e máximo até 60, maior ou igual ao mínimo.");
      r.valorAte1kg = a.valorAte1kg().setScale(2, RoundingMode.HALF_UP);
      r.valorKgAdicional = a.valorKgAdicional().setScale(2, RoundingMode.HALF_UP);
      r.prazoMinDias = a.prazoMin();
      r.prazoMaxDias = a.prazoMax();
      r.atualizadoEm = LocalDateTime.now();
      r.atualizadoPor = admin;
    }
    var c = config();
    c.gratisAcima = gratisAcima == null || gratisAcima.signum() == 0 ? null : gratisAcima.setScale(2, RoundingMode.HALF_UP);
    c.pesoPadraoKg = pesoPadraoKg.setScale(3, RoundingMode.HALF_UP);
    c.diasPostagem = diasPostagem;
    c.horaCorte = horaCorte;
    configs.save(c);
  }

  private static FreteRegiao padrao(String regiao) {
    var p = PADRAO.stream().filter(r -> r.regiao.equals(regiao)).findFirst().orElseThrow();
    return new FreteRegiao(p.regiao, p.nome, p.valorAte1kg.toPlainString(), p.valorKgAdicional.toPlainString(),
        p.prazoMinDias, p.prazoMaxDias);
  }
}
