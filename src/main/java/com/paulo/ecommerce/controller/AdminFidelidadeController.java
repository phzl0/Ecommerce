package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.FidelidadeService;
import java.math.BigDecimal;
import java.time.YearMonth;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/fidelidade")
public class AdminFidelidadeController {
  @org.springframework.beans.factory.annotation.Autowired private BauItemRepository bau;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.PasseService passe;
  @org.springframework.beans.factory.annotation.Autowired private VipBeneficioRepository beneficios;
  private final FidelidadeService fidelidade;
  private final FidelidadeConfigRepository configuracoes;
  private final VipNivelRepository niveis;
  private final ProdutoRepository produtos;
  private final PasseTemporadaRepository temporadas;
  private final PasseRecompensaNivelRepository recompensas;
  private final RecompensaOpcaoRepository opcoes;
  private final PasseMissaoTemplateRepository missoes;

  public AdminFidelidadeController(FidelidadeService fidelidade, FidelidadeConfigRepository configuracoes,
      VipNivelRepository niveis, ProdutoRepository produtos, PasseTemporadaRepository temporadas,
      PasseRecompensaNivelRepository recompensas, RecompensaOpcaoRepository opcoes,
      PasseMissaoTemplateRepository missoes) {
    this.fidelidade = fidelidade; this.configuracoes = configuracoes; this.niveis = niveis;
    this.produtos = produtos; this.temporadas = temporadas; this.recompensas = recompensas;
    this.opcoes = opcoes; this.missoes = missoes;
  }

  @GetMapping
  @Transactional
  public String pagina(Model model) {
    passe.garantirPasseAtual();
    model.addAttribute("resgates", bau.findTop100ByOrderByIdDesc());
    var mes = YearMonth.now();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    model.addAttribute("config", fidelidade.config());
    model.addAttribute("niveis", niveis.findAll().stream().sorted(java.util.Comparator.comparing((VipNivel n) -> n.numero,
        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())).thenComparingLong(n -> n.pontos)).toList());
    model.addAttribute("beneficios", beneficios.findAllByOrderByVipMinimoAscOrdemAscIdAsc());
    model.addAttribute("selos", VipNivel.SELOS);
    model.addAttribute("produtos", produtos.findAll().stream().filter(p -> p.getTipo() == Produto.Tipo.FISICO).toList());
    model.addAttribute("recompensas", recompensas.findByTemporadaIdOrderByNivelAsc(temporada.getId()));
    model.addAttribute("opcoes", opcoes.findAll());
    model.addAttribute("missoes", missoes.findByTemporadaIdAndAtivaTrueOrderByPeriodicidadeAscOrdemExibicaoAsc(temporada.getId()));
    return "admin/fidelidade";
  }

  @PostMapping("/config")
  @Transactional
  public String config(@RequestParam BigDecimal precoPasse, @RequestParam int diasInatividade,
      @RequestParam int pontosPorReal, @RequestParam int pontosMissao, @RequestParam int pontosEvento,
      @RequestParam int bonusPrimeiroPasse, @RequestParam int bonusPasseTemporada, RedirectAttributes flash) {
    if (precoPasse.signum() <= 0 || precoPasse.compareTo(new BigDecimal("9999.99")) > 0
        || precoPasse.scale() > 2 || diasInatividade < 1 || diasInatividade > 3650
        || pontosPorReal < 0 || pontosPorReal > 10_000 || pontosMissao < 0 || pontosMissao > 100_000
        || pontosEvento < 0 || pontosEvento > 1_000_000 || bonusPrimeiroPasse < 0 || bonusPrimeiroPasse > 1_000_000
        || bonusPasseTemporada < 0 || bonusPasseTemporada > 1_000_000) {
      flash.addFlashAttribute("erro", "Confira os limites dos valores informados.");
      return "redirect:/admin/fidelidade";
    }
    var c = fidelidade.config();
    c.precoPasse = precoPasse; c.diasInatividade = diasInatividade; c.pontosPorReal = pontosPorReal;
    c.pontosMissao = pontosMissao; c.pontosEvento = pontosEvento;
    c.bonusPrimeiroPasse = bonusPrimeiroPasse; c.bonusPasseTemporada = bonusPasseTemporada;
    configuracoes.save(c);
    flash.addFlashAttribute("msg", "Configuração salva. Pontos já concedidos e preços de pedidos existentes foram preservados.");
    return "redirect:/admin/fidelidade";
  }

  @PostMapping("/nivel")
  @Transactional
  public String nivel(@RequestParam String nome, @RequestParam int numero, @RequestParam long pontos,
      @RequestParam String premio, @RequestParam(required=false) String selo,
      @RequestParam(required=false) Long produtoId, RedirectAttributes flash) {
    String erro = validarNivel(null, nome, numero, pontos, premio, selo);
    if (erro != null) {
      flash.addFlashAttribute("erro", erro);
      return "redirect:/admin/fidelidade#niveis";
    }
    var n = new VipNivel(); n.nome = nome.trim(); n.numero = numero; n.pontos = pontos; n.premio = premio.trim();
    n.selo = selo == null || selo.isBlank() ? null : selo;
    n.produto = produtoId == null ? null : produtos.findById(produtoId).orElseThrow();
    if (n.produto != null && n.produto.getTipo() != Produto.Tipo.FISICO) throw new IllegalArgumentException("Selecione um produto físico.");
    niveis.save(n);
    flash.addFlashAttribute("msg", "VIP " + numero + " criado.");
    return "redirect:/admin/fidelidade#niveis";
  }

  /** Edita nome, pontos, prêmio e selo; o número do VIP não muda (o Baú guarda o resgate pelo nível). */
  @PostMapping("/nivel/{id}/editar")
  @Transactional
  public String editarNivel(@PathVariable Long id, @RequestParam String nome, @RequestParam long pontos,
      @RequestParam String premio, @RequestParam(required=false) String selo, RedirectAttributes flash) {
    var n = niveis.findById(id).orElseThrow();
    String erro = n.numero == null ? "Este nível não tem número VIP." : validarNivel(id, nome, n.numero, pontos, premio, selo);
    if (erro != null) {
      flash.addFlashAttribute("erro", erro);
      return "redirect:/admin/fidelidade#niveis";
    }
    n.nome = nome.trim(); n.pontos = pontos; n.premio = premio.trim();
    n.selo = selo == null || selo.isBlank() ? null : selo;
    flash.addFlashAttribute("msg", "VIP " + n.numero + " atualizado.");
    return "redirect:/admin/fidelidade#niveis";
  }

  /** Regras explicadas também na tela: número livre de 1 a 15 e pontos entre o nível anterior e o seguinte. */
  private String validarNivel(Long id, String nome, int numero, long pontos, String premio, String selo) {
    if (nome == null || nome.isBlank() || nome.length() > 80 || premio == null || premio.isBlank() || premio.length() > 120)
      return "Preencha o nome (até 80 letras) e o prêmio (até 120).";
    if (numero < 1 || numero > 15) return "O número do VIP vai de 1 a 15 (o VIP 0 é o começo de todo cliente).";
    if (pontos < 1 || pontos > 10_000_000_000L) return "Os pontos vão de 1 a 10.000.000.000.";
    if (selo != null && !selo.isBlank() && !VipNivel.SELOS.contains(selo)) return "Selo inválido.";
    for (var outro : niveis.findAll()) {
      if (outro.numero == null || outro.id.equals(id)) continue;
      if (outro.numero == numero) return "Já existe um VIP " + numero + ". Edite o existente em vez de criar outro.";
      if (outro.numero < numero && outro.pontos >= pontos)
        return "O VIP " + numero + " precisa de mais pontos que o VIP " + outro.numero + " (" + outro.pontos + ").";
      if (outro.numero > numero && outro.pontos <= pontos)
        return "O VIP " + numero + " precisa de menos pontos que o VIP " + outro.numero + " (" + outro.pontos + ").";
    }
    return null;
  }

  @PostMapping("/beneficio")
  @Transactional
  public String beneficio(@RequestParam String nome, @RequestParam(required=false) String descricao,
      @RequestParam int vipMinimo, @RequestParam(defaultValue="false") boolean exemplo, RedirectAttributes flash) {
    if (nome.isBlank() || nome.length() > 80 || (descricao != null && descricao.length() > 200) || vipMinimo < 0 || vipMinimo > 15) {
      flash.addFlashAttribute("erro", "Confira o nome (até 80 letras), a descrição (até 200) e o VIP mínimo (0 a 15).");
      return "redirect:/admin/fidelidade#beneficios";
    }
    var b = new VipBeneficio(); b.nome = nome.trim(); b.descricao = descricao == null || descricao.isBlank() ? null : descricao.trim();
    b.vipMinimo = vipMinimo; b.exemplo = exemplo;
    beneficios.save(b);
    flash.addFlashAttribute("msg", "Benefício criado.");
    return "redirect:/admin/fidelidade#beneficios";
  }

  @PostMapping("/beneficio/{id}/estado")
  @Transactional
  public String beneficioEstado(@PathVariable Long id) {
    var b = beneficios.findById(id).orElseThrow(); b.ativo = !b.ativo;
    return "redirect:/admin/fidelidade#beneficios";
  }

  @PostMapping("/nivel/{id}/estado")
  @Transactional
  public String estado(@PathVariable Long id) {
    var n = niveis.findById(id).orElseThrow(); n.ativo = !n.ativo;
    return "redirect:/admin/fidelidade";
  }

  @PostMapping("/opcao")
  @Transactional
  public String opcao(@RequestParam Long recompensaId, @RequestParam Long produtoId, RedirectAttributes flash) {
    var recompensa = recompensas.findById(recompensaId).orElseThrow();
    if (recompensa.getTemporada().isGerenciada()) throw new IllegalArgumentException("Use o editor de temporadas para gerenciar este prêmio.");
    var produto = produtos.findById(produtoId).orElseThrow();
    var existentes = opcoes.findByRecompensaIdOrderByIdAsc(recompensaId);
    if (produto.getTipo() != Produto.Tipo.FISICO || existentes.size() >= 2
        || existentes.stream().anyMatch(o -> o.produto.getId().equals(produtoId))) {
      flash.addFlashAttribute("erro", "Selecione até dois produtos físicos diferentes por recompensa.");
      return "redirect:/admin/fidelidade";
    }
    var opcao = new RecompensaOpcao(); opcao.recompensa = recompensa; opcao.produto = produto;
    opcoes.save(opcao);
    recompensa.setTipoDigital("Fisico");
    return "redirect:/admin/fidelidade";
  }

  @PostMapping("/missao")
  @Transactional
  public String missao(@RequestParam String titulo, @RequestParam PasseAcaoTipo acao,
      @RequestParam PassePeriodicidade periodicidade, @RequestParam int meta, @RequestParam int xp,
      @RequestParam(defaultValue="false") boolean premium, RedirectAttributes flash) {
    if (titulo.isBlank() || titulo.length() > 120 || meta < 1 || meta > 100 || xp < 1 || xp > 300_000
        || (premium && acao != PasseAcaoTipo.CHECKIN && acao != PasseAcaoTipo.VIEW_PRODUCT
            && acao != PasseAcaoTipo.ADD_TO_CART)) {
      flash.addFlashAttribute("erro", "Missões Premium devem usar ações simples, sem compra ou avaliação obrigatória.");
      return "redirect:/admin/fidelidade";
    }
    var mes = YearMonth.now();
    var m = new PasseMissaoTemplate();
    var temporada = temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElseThrow();
    if(temporada.isGerenciada()) throw new IllegalStateException("Use o editor de temporadas para gerenciar as missões.");
    m.setTemporada(temporada);
    m.setCodigo("admin-" + java.util.UUID.randomUUID());
    m.setTitulo(titulo); m.setDescricao(titulo); m.setAcaoTipo(acao); m.setPeriodicidade(periodicidade);
    m.setMetaValor(meta); m.setXpRecompensa(xp); m.setPremium(premium); m.setOrdemExibicao(100);
    missoes.save(m);
    return "redirect:/admin/fidelidade";
  }
}
