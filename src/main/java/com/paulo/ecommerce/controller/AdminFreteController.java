package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.FreteService;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/frete")
public class AdminFreteController {
  private final FreteService frete;

  public AdminFreteController(FreteService frete) {
    this.frete = frete;
  }

  @GetMapping
  public String tabela(Model model) {
    model.addAttribute("regioes", frete.tabela());
    model.addAttribute("config", frete.config());
    return "admin/frete";
  }

  @PostMapping
  public String salvar(
      @RequestParam List<String> regiao,
      @RequestParam List<BigDecimal> valorAte1kg,
      @RequestParam List<BigDecimal> valorKgAdicional,
      @RequestParam List<Integer> prazoMin,
      @RequestParam List<Integer> prazoMax,
      @RequestParam(required = false) BigDecimal gratisAcima,
      @RequestParam BigDecimal pesoPadraoKg,
      @RequestParam int diasPostagem,
      @RequestParam int horaCorte,
      Principal admin,
      RedirectAttributes flash) {
    try {
      int n = regiao.size();
      if (n > 10 || valorAte1kg.size() != n || valorKgAdicional.size() != n || prazoMin.size() != n || prazoMax.size() != n)
        throw new IllegalArgumentException("Preencha todos os campos da tabela.");
      List<FreteService.Ajuste> ajustes = new ArrayList<>();
      for (int i = 0; i < n; i++) {
        if (prazoMin.get(i) == null || prazoMax.get(i) == null)
          throw new IllegalArgumentException("Preencha todos os prazos.");
        ajustes.add(new FreteService.Ajuste(regiao.get(i), valorAte1kg.get(i), valorKgAdicional.get(i),
            prazoMin.get(i), prazoMax.get(i)));
      }
      frete.salvar(ajustes, gratisAcima, pesoPadraoKg, diasPostagem, horaCorte, admin.getName());
      flash.addFlashAttribute("msg", "Tabela de frete salva. Vale para as próximas cotações.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/frete";
  }
}
