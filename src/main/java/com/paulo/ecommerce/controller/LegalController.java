package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.CadastroTitular;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Termos de uso e política de privacidade, públicos e versionados (app.legal.versao). */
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

  @GetMapping("/privacidade")
  public String privacidade(Model model) {
    dados(model);
    return "legal/privacidade";
  }
}
