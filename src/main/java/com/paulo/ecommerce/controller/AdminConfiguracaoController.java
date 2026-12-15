package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ConfiguracaoService;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/configuracoes")
public class AdminConfiguracaoController {
  private final ConfiguracaoService configuracoes;
  private final String emailAtendimento;

  public AdminConfiguracaoController(ConfiguracaoService configuracoes,
      @Value("${app.empresa.email:}") String emailAtendimento) {
    this.configuracoes = configuracoes;
    this.emailAtendimento = emailAtendimento;
  }

  @GetMapping
  public String pagina(Model model) {
    model.addAttribute("loja", configuracoes.loja());
    model.addAttribute("emails", configuracoes.emails());
    model.addAttribute("marcadores", String.join(", ", ConfiguracaoService.MARCADORES));
    model.addAttribute("emailAtendimento", emailAtendimento == null || emailAtendimento.isBlank() ? null : emailAtendimento);
    return "admin/configuracoes";
  }

  @PostMapping("/loja")
  public String salvarLoja(@RequestParam(required = false) String emailAlertas, @RequestParam int reclamacaoDiasResposta,
      @RequestParam int reclamacaoDiasSemPrevisao, @RequestParam int perguntasMaxPendentes,
      Principal admin, RedirectAttributes flash) {
    try {
      configuracoes.salvarLoja(emailAlertas, reclamacaoDiasResposta, reclamacaoDiasSemPrevisao, perguntasMaxPendentes, admin.getName());
      flash.addFlashAttribute("msg", "Prazos e alertas salvos.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/configuracoes";
  }

  @PostMapping("/emails/{tipo}")
  public String salvarEmail(@PathVariable String tipo, @RequestParam(defaultValue = "false") boolean ativo,
      @RequestParam(required = false) String assunto, @RequestParam(required = false) String intro,
      @RequestParam(defaultValue = "false") boolean restaurar, Principal admin, RedirectAttributes flash) {
    try {
      if (restaurar) configuracoes.salvarEmail(tipo, true, null, null, admin.getName());
      else configuracoes.salvarEmail(tipo, ativo, assunto, intro, admin.getName());
      flash.addFlashAttribute("msg", restaurar ? "E-mail voltou ao padrão." : "E-mail salvo.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/configuracoes#email-" + tipo.replaceAll("[^a-z-]", "");
  }
}
