package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.GamificacaoAjuste;
import com.paulo.ecommerce.service.AjusteGamificacaoService;
import com.paulo.ecommerce.service.CalendarioGamificacaoService;
import com.paulo.ecommerce.service.TutorialPasse;
import com.paulo.ecommerce.service.VisaoClienteService;
import java.security.Principal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Administração da gamificação (etapa 7): ajuste manual de XP/VIP com motivo e "ver como cliente" na ficha
 * do cliente, textos e painel do tutorial e o calendário de temporadas, eventos e missões especiais.
 * Ajustes, tutorial e calendário são só do dono (AcessoEquipe); o atendimento pode ver como o cliente.
 */
@Controller
@RequestMapping("/admin")
public class AdminGamificacaoController {
  private final AjusteGamificacaoService ajustes;
  private final VisaoClienteService visao;
  private final TutorialPasse tutorial;
  private final CalendarioGamificacaoService calendario;

  public AdminGamificacaoController(AjusteGamificacaoService ajustes, VisaoClienteService visao,
      TutorialPasse tutorial, CalendarioGamificacaoService calendario) {
    this.ajustes = ajustes;
    this.visao = visao;
    this.tutorial = tutorial;
    this.calendario = calendario;
  }

  @GetMapping("/clientes/{id}/jogo")
  public String verComoCliente(@PathVariable Long id, Model model) {
    model.addAttribute("v", visao.visao(id));
    model.addAttribute("ajustes", ajustes.recentes(id));
    return "admin/clientes/jogo";
  }

  @PostMapping("/clientes/{id}/ajuste")
  public String ajustar(@PathVariable Long id, @RequestParam(defaultValue = "") String tipo,
      @RequestParam(defaultValue = "0") int quantidade, @RequestParam(defaultValue = "") String motivo,
      Principal admin, RedirectAttributes flash) {
    try {
      GamificacaoAjuste.Tipo escolhido = "VIP".equals(tipo) ? GamificacaoAjuste.Tipo.VIP
          : "XP".equals(tipo) ? GamificacaoAjuste.Tipo.XP : null;
      var feito = ajustes.ajustar(id, escolhido, quantidade, motivo, admin.getName());
      String unidade = feito.tipo == GamificacaoAjuste.Tipo.XP ? " XP" : " pontos VIP";
      flash.addFlashAttribute("msg", "Ajuste registrado: " + (feito.quantidade > 0 ? "+" : "") + feito.quantidade + unidade
          + (feito.quantidade != quantidade ? " (limitado ao que a conta permite)." : "."));
    } catch (IllegalArgumentException | IllegalStateException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/clientes/" + id + "/jogo#ajuste";
  }

  @GetMapping("/tutorial")
  public String tutorial(Model model) {
    model.addAttribute("passos", tutorial.paraEditar());
    model.addAttribute("painel", tutorial.painel());
    model.addAttribute("bonus", tutorial.bonusXp());
    return "admin/tutorial";
  }

  @PostMapping("/tutorial/{chave}")
  public String salvarPasso(@PathVariable String chave, @RequestParam(defaultValue = "") String titulo,
      @RequestParam(defaultValue = "") String texto, Principal admin, RedirectAttributes flash) {
    try {
      tutorial.salvar(chave, titulo, texto, admin.getName());
      flash.addFlashAttribute("msg", "Passo salvo. Quem ainda não viu o tutorial já recebe o texto novo.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/admin/tutorial";
  }

  @GetMapping("/calendario")
  public String calendario(@RequestParam(required = false) String mes, Model model) {
    YearMonth escolhido;
    try {
      escolhido = mes == null || mes.isBlank() ? YearMonth.now() : YearMonth.parse(mes);
    } catch (DateTimeParseException invalido) {
      escolhido = YearMonth.now();
    }
    model.addAttribute("c", calendario.mes(escolhido));
    model.addAttribute("anterior", escolhido.minusMonths(1));
    model.addAttribute("proximo", escolhido.plusMonths(1));
    return "admin/calendario";
  }
}
