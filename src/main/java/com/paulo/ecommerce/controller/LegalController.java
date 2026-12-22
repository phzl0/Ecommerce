package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.CadastroTitular;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Termos de uso, política de privacidade e regulamento do programa, públicos e versionados (app.legal.versao). */
@Controller
public class LegalController {
  private final CadastroTitular titular;
  private final String razaoSocial, cnpj, endereco, email, encarregado;

  public LegalController(
      CadastroTitular titular,
      @Value("${app.empresa.razao-social:[A PREENCHER: razão social]}") String razaoSocial,
      @Value("${app.empresa.cnpj:[A PREENCHER: CNPJ]}") String cnpj,
      @Value("${app.empresa.endereco:[A PREENCHER: endereço]}") String endereco,
      @Value("${app.empresa.email:[A PREENCHER: e-mail de atendimento]}") String email,
      @Value("${app.empresa.encarregado:[A PREENCHER: encarregado de dados (LGPD) e contato]}") String encarregado) {
    this.titular = titular;
    this.razaoSocial = razaoSocial;
    this.cnpj = cnpj;
    this.endereco = endereco;
    this.email = email;
    this.encarregado = encarregado;
  }

  private void dados(Model model) {
    model.addAttribute("versao", titular.versaoTermos());
    model.addAttribute("rascunho", titular.versaoTermos().contains("rascunho"));
    model.addAttribute("razaoSocial", razaoSocial);
    model.addAttribute("cnpj", cnpj);
    model.addAttribute("endereco", endereco);
    model.addAttribute("email", email);
    model.addAttribute("encarregado", encarregado);
    model.addAttribute("diasRespostaReclamacao", configuracoes.loja().reclamacaoDiasResposta);
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.ConfiguracaoService configuracoes;

  @GetMapping("/termos")
  public String termos(Model model) {
    dados(model);
    return "legal/termos";
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.FidelidadeService fidelidade;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.VipNivelRepository vipNiveis;
  @Value("${app.pass.total-levels:30}") private int totalNiveis;
  @Value("${app.pass.xp-per-level:20000}") private int xpPorNivel;
  @Value("${app.pass.tutorial-xp:50}") private int tutorialXp;
  @Value("${app.pass.coupon-value:10.00}") private java.math.BigDecimal cupomValor;
  @Value("${app.pass.coupon-minimum:100.00}") private java.math.BigDecimal cupomMinimo;

  /** Temporada nova com a configuração atual (só para descrever a curva de XP). */
  private com.paulo.ecommerce.model.PasseTemporada temporadaPadrao() {
    var t = new com.paulo.ecommerce.model.PasseTemporada();
    t.setTotalNiveis(totalNiveis);
    t.setXpPorNivel(xpPorNivel);
    t.setXpNiveis(com.paulo.ecommerce.model.CurvaXp.gerar(totalNiveis, totalNiveis * xpPorNivel));
    return t;
  }

  /** Regulamento do programa de recompensas: os números vêm da configuração atual, não do texto. */
  @GetMapping("/regulamento")
  public String regulamento(Model model) {
    dados(model);
    model.addAttribute("totalNiveis", totalNiveis);
    var curva = com.paulo.ecommerce.model.CurvaXp.de(temporadaPadrao());
    model.addAttribute("xpPrimeiroNivel", com.paulo.ecommerce.service.Pontos.formatar(curva.doNivel(1)));
    model.addAttribute("xpUltimoNivel", com.paulo.ecommerce.service.Pontos.formatar(curva.doNivel(totalNiveis)));
    model.addAttribute("xpTotal", com.paulo.ecommerce.service.Pontos.formatar(curva.total()));
    model.addAttribute("xpPorReal", com.paulo.ecommerce.service.Pontos.formatar(com.paulo.ecommerce.service.PasseService.XP_POR_REAL));
    model.addAttribute("tutorialXp", tutorialXp);
    model.addAttribute("cupomValor", cupomValor);
    model.addAttribute("cupomMinimo", cupomMinimo);
    model.addAttribute("vip", fidelidade.config());
    model.addAttribute("vipNiveis", vipNiveis.findByAtivoTrueOrderByPontosAsc());
    model.addAttribute("molduras", com.paulo.ecommerce.service.PerfilPublicoService.MOLDURAS);
    return "legal/regulamento";
  }

  @GetMapping("/privacidade")
  public String privacidade(Model model) {
    dados(model);
    return "legal/privacidade";
  }
}
