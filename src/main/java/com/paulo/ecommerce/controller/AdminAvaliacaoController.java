package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.AnexoCliente;
import com.paulo.ecommerce.model.Avaliacao;
import com.paulo.ecommerce.repository.AvaliacaoRepository;
import com.paulo.ecommerce.service.AnexoService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Conferência das fotos publicadas em avaliações. */
@Controller
@RequestMapping("/admin/avaliacoes")
public class AdminAvaliacaoController {
  private final AvaliacaoRepository avaliacoes;
  private final AnexoService anexos;

  public AdminAvaliacaoController(AvaliacaoRepository avaliacoes, AnexoService anexos) {
    this.avaliacoes = avaliacoes;
    this.anexos = anexos;
  }

  @GetMapping
  public String listar(Model model) {
    var lista = avaliacoes.comFotos(PageRequest.of(0, 60));
    model.addAttribute("avaliacoes", lista);
    model.addAttribute("fotos", anexos.de(AnexoCliente.Contexto.AVALIACAO, lista.stream().map(Avaliacao::getId).toList()));
    return "admin/avaliacoes";
  }

  @PostMapping("/fotos/{id}/remover")
  public String remover(@PathVariable Long id, RedirectAttributes flash) {
    anexos.removerDeAvaliacao(id);
    flash.addFlashAttribute("msg", "Foto removida da loja.");
    return "redirect:/admin/avaliacoes";
  }
}
