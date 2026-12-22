package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ComunidadeService;
import com.paulo.ecommerce.service.EventoSemanalService;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Missão da Comunidade no admin: regras (só antes da largada), grupos e entrega dos prêmios na hora. */
@Controller
@RequestMapping("/admin/eventos/{id}/comunidade")
public class AdminComunidadeController {
  private final ComunidadeService comunidade;
  private final EventoSemanalService eventos;

  public AdminComunidadeController(ComunidadeService comunidade, EventoSemanalService eventos) {
    this.comunidade = comunidade;
    this.eventos = eventos;
  }

  @GetMapping
  public String pagina(@PathVariable Long id, Model model) {
    var evento = eventos.listar(null).stream().filter(e -> e.id().equals(id) && "COMUNIDADE".equals(e.tipo())).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    model.addAttribute("evento", evento);
    model.addAttribute("regras", comunidade.regras(id));
    model.addAttribute("painel", comunidade.visao(id, null).orElseThrow());
    model.addAttribute("grupos", comunidade.grupos(id));
    model.addAttribute("editavel", LocalDateTime.now().isBefore(evento.inicio()));
    return "admin/eventos-comunidade";
  }

  @PostMapping("/regras")
  public String regras(@PathVariable Long id, @RequestParam int meta, @RequestParam int tamanho, @RequestParam int metaGrupo,
      @RequestParam int xpMarco, @RequestParam int xpGrupo, RedirectAttributes flash) {
    try {
      comunidade.configurar(id, meta, tamanho, metaGrupo, xpMarco, xpGrupo);
      flash.addFlashAttribute("msg", "Regras da missão gravadas.");
    } catch (IllegalArgumentException | IllegalStateException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return "redirect:/admin/eventos/" + id + "/comunidade";
  }

  @PostMapping("/processar")
  public String processar(@PathVariable Long id, RedirectAttributes flash) {
    int novos = comunidade.processar(id);
    flash.addFlashAttribute("msg", novos == 0 ? "Nenhum prêmio novo para entregar." : novos + " prêmios entregues.");
    return "redirect:/admin/eventos/" + id + "/comunidade";
  }
}
