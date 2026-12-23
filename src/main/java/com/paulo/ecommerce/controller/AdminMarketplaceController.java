package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.VendedorFinanceiroService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Repasses do marketplace (etapa 4): saldo de cada vendedor e o registro manual da transferência. Só o dono. */
@Controller
@RequestMapping("/admin/marketplace")
public class AdminMarketplaceController {
  private final VendedorFinanceiroService financeiro;

  public AdminMarketplaceController(VendedorFinanceiroService financeiro) {
    this.financeiro = financeiro;
  }

  @GetMapping
  public String painel(Model model) {
    model.addAttribute("saldos", financeiro.saldos());
    model.addAttribute("repasses", financeiro.ultimosRepasses());
    model.addAttribute("nomes", financeiro.nomes());
    model.addAttribute("diasLiberacao", financeiro.diasLiberacao());
    return "admin/marketplace";
  }

  @PostMapping("/repasses")
  public String repassar(@RequestParam Long vendedorId, @RequestParam String comprovante, Principal admin, RedirectAttributes flash) {
    try {
      var r = financeiro.repassar(vendedorId, comprovante, admin.getName());
      flash.addFlashAttribute("msg", "Repasse de R$ " + r.valor.toPlainString().replace('.', ',') + " registrado. O vendedor foi avisado.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/marketplace";
  }

  @PostMapping("/liberacao")
  public String liberacao(@RequestParam int dias, Principal admin, RedirectAttributes flash) {
    try {
      financeiro.definirDiasLiberacao(dias, admin.getName());
      flash.addFlashAttribute("msg", "Prazo de liberação salvo. Vale para as próximas entregas.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/marketplace";
  }
}
