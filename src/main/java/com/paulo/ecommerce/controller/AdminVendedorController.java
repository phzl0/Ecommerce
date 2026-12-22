package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.service.VendedorService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Vendedores do marketplace (etapa 1): análise do cadastro, suspensão e selo de loja oficial. Só o dono. */
@Controller
@RequestMapping("/admin/vendedores")
public class AdminVendedorController {
  private final VendedorService vendedores;

  public AdminVendedorController(VendedorService vendedores) {
    this.vendedores = vendedores;
  }

  @GetMapping
  public String listar(@RequestParam(required = false) String status, Model model) {
    Vendedor.Status filtro = null;
    if (status != null && !status.isBlank()) {
      try {
        filtro = Vendedor.Status.valueOf(status);
      } catch (IllegalArgumentException outro) {
        filtro = null;
      }
    }
    model.addAttribute("vendedores", vendedores.listar(filtro));
    model.addAttribute("filtro", filtro == null ? "" : filtro.name());
    model.addAttribute("situacoes", Vendedor.Status.values());
    return "admin/vendedores";
  }

  @PostMapping("/{id}/aprovar")
  public String aprovar(@PathVariable Long id, Principal admin, RedirectAttributes flash) {
    return agir(flash, "Loja aprovada. O vendedor foi avisado no Correio.", () -> vendedores.aprovar(id, admin.getName()));
  }

  @PostMapping("/{id}/recusar")
  public String recusar(@PathVariable Long id, @RequestParam String motivo, Principal admin, RedirectAttributes flash) {
    return agir(flash, "Cadastro recusado. O vendedor foi avisado com o motivo.", () -> vendedores.recusar(id, motivo, admin.getName()));
  }

  @PostMapping("/{id}/suspender")
  public String suspender(@PathVariable Long id, @RequestParam String motivo, Principal admin, RedirectAttributes flash) {
    return agir(flash, "Loja suspensa.", () -> vendedores.suspender(id, motivo, admin.getName()));
  }

  @PostMapping("/{id}/oficial")
  public String oficial(@PathVariable Long id, @RequestParam boolean oficial, RedirectAttributes flash) {
    return agir(flash, oficial ? "Selo de loja oficial ligado." : "Selo de loja oficial retirado.", () -> vendedores.lojaOficial(id, oficial));
  }

  private static String agir(RedirectAttributes flash, String ok, Runnable acao) {
    try {
      acao.run();
      flash.addFlashAttribute("msg", ok);
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/vendedores";
  }
}
