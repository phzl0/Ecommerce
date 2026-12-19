package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.PerguntaService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/perguntas")
public class AdminPerguntaController {
  private final PerguntaService perguntas;

  public AdminPerguntaController(PerguntaService perguntas) {
    this.perguntas = perguntas;
  }

  @GetMapping
  public String listar(Model model) {
    model.addAttribute("pendentes", perguntas.pendentes());
    model.addAttribute("respondidas", perguntas.respondidas());
    return "admin/perguntas";
  }

  @PostMapping("/{id}/responder")
  public String responder(@PathVariable Long id, @RequestParam String resposta, Principal admin, RedirectAttributes flash) {
    try {
      perguntas.responder(id, resposta, admin.getName());
      flash.addFlashAttribute("msg", "Resposta publicada. O cliente foi avisado.");
    } catch (IllegalArgumentException | IllegalStateException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/perguntas";
  }

  @PostMapping("/{id}/ocultar")
  public String ocultar(@PathVariable Long id, Principal admin, RedirectAttributes flash) {
    perguntas.ocultar(id, admin.getName());
    flash.addFlashAttribute("msg", "Pergunta ocultada da loja.");
    return "redirect:/admin/perguntas";
  }
}
