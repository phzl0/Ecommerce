package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.AnuncioService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/anuncios")
public class AdminAnuncioController {
  private final AnuncioService anuncios;

  public AdminAnuncioController(AnuncioService anuncios) {
    this.anuncios = anuncios;
  }

  @GetMapping
  public String listar(Model model) {
    model.addAttribute("anuncios", anuncios.listar());
    return "admin/anuncios";
  }

  @PostMapping
  public String publicar(@RequestParam String titulo, @RequestParam String mensagem,
      @RequestParam(required = false) String destino, Principal admin, RedirectAttributes flash) {
    try {
      var a = anuncios.publicar(titulo, mensagem, destino, admin.getName());
      flash.addFlashAttribute("msg", "Anúncio entregue no Correio de " + a.destinatarios + (a.destinatarios == 1 ? " conta." : " contas."));
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
      flash.addFlashAttribute("titulo", titulo);
      flash.addFlashAttribute("mensagem", mensagem);
      flash.addFlashAttribute("destino", destino);
    }
    return "redirect:/admin/anuncios";
  }

  @PostMapping("/{id}/retirar")
  public String retirar(@PathVariable Long id, RedirectAttributes flash) {
    try {
      anuncios.retirar(id);
      flash.addFlashAttribute("msg", "Anúncio retirado do Correio dos clientes.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/anuncios";
  }
}
