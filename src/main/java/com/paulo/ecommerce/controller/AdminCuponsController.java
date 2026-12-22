package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.CupomCampanha;
import com.paulo.ecommerce.service.CupomCampanhaService;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/cupons")
public class AdminCuponsController {
  private final CupomCampanhaService cupons;

  public AdminCuponsController(CupomCampanhaService cupons) {
    this.cupons = cupons;
  }

  @GetMapping
  public String lista(Model model) {
    model.addAttribute("cupons", cupons.listar());
    model.addAttribute("tipos", CupomCampanha.Tipo.values());
    return "admin/cupons";
  }

  @PostMapping
  public String criar(
      @RequestParam String codigo,
      @RequestParam String descricao,
      @RequestParam CupomCampanha.Tipo tipo,
      @RequestParam BigDecimal valor,
      @RequestParam(required = false) BigDecimal pedidoMinimo,
      @RequestParam(required = false) BigDecimal descontoMaximo,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime inicioEm,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fimEm,
      @RequestParam(required = false) Integer limiteTotal,
      @RequestParam(required = false) Integer limitePorCliente,
      @RequestParam(defaultValue = "false") boolean apenasPrimeiraCompra,
      @RequestParam(defaultValue = "false") boolean publico,
      Principal admin,
      RedirectAttributes flash) {
    try {
      var c = cupons.criar(new CupomCampanhaService.Formulario(codigo, descricao, tipo, valor, pedidoMinimo,
          descontoMaximo, inicioEm, fimEm, limiteTotal, limitePorCliente, apenasPrimeiraCompra, publico), admin.getName());
      flash.addFlashAttribute("msg", "Cupom " + c.codigo + " criado.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/cupons";
  }

  @PostMapping("/{id}/publico")
  public String publico(@PathVariable Long id, @RequestParam boolean publico, RedirectAttributes flash) {
    try {
      cupons.alterarPublico(id, publico);
      flash.addFlashAttribute("msg", publico ? "O cupom aparece na loja enquanto estiver vigente." : "O cupom não aparece mais na loja. O código continua valendo.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/cupons";
  }

  @PostMapping("/{id}/ativo")
  public String ativo(@PathVariable Long id, @RequestParam boolean ativo, RedirectAttributes flash) {
    try {
      cupons.alterarAtivo(id, ativo);
      flash.addFlashAttribute("msg", ativo ? "Cupom reativado." : "Cupom desativado.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/cupons";
  }
}
