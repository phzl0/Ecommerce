package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ClienteAdminService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/clientes")
public class AdminClientesController {
  private final ClienteAdminService clientes;

  public AdminClientesController(ClienteAdminService clientes) {
    this.clientes = clientes;
  }

  @GetMapping
  public String lista(
      @RequestParam(defaultValue = "") String busca,
      @RequestParam(defaultValue = "false") boolean bloqueados,
      @RequestParam(defaultValue = "0") int pagina,
      Model model) {
    model.addAttribute("pagina", clientes.buscar(busca, bloqueados, pagina));
    model.addAttribute("busca", busca.strip());
    model.addAttribute("bloqueados", bloqueados);
    return "admin/clientes/lista";
  }

  @GetMapping("/{id}")
  public String detalhe(@PathVariable Long id, Model model) {
    model.addAttribute("d", clientes.detalhe(id));
    return "admin/clientes/detalhe";
  }

  @PostMapping("/{id}/bloquear")
  public String bloquear(
      @PathVariable Long id, @RequestParam(defaultValue = "") String motivo,
      Principal admin, RedirectAttributes flash) {
    try {
      clientes.bloquear(id, admin.getName(), motivo);
      flash.addFlashAttribute("msg", "Conta bloqueada. As sessões abertas do cliente foram encerradas.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/clientes/" + id;
  }

  @PostMapping("/{id}/desbloquear")
  public String desbloquear(@PathVariable Long id, RedirectAttributes flash) {
    try {
      clientes.desbloquear(id);
      flash.addFlashAttribute("msg", "Conta desbloqueada.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/clientes/" + id;
  }
}
