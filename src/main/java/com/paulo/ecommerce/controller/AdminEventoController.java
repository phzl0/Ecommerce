package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.TipoEvento;
import com.paulo.ecommerce.service.EventoOpiniaoService;
import com.paulo.ecommerce.service.EventoProdutosService;
import com.paulo.ecommerce.service.EventoSemanalService;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/eventos")
public class AdminEventoController {
  private final EventoSemanalService eventos;
  private final PasseTemporadaRepository temporadas;
  private final EventoOpiniaoService opinioes;
  private final EventoProdutosService vitrine;

  public AdminEventoController(EventoSemanalService eventos, PasseTemporadaRepository temporadas, EventoOpiniaoService opinioes,
      EventoProdutosService vitrine) {
    this.eventos = eventos;
    this.temporadas = temporadas;
    this.opinioes = opinioes;
    this.vitrine = vitrine;
  }

  @PostMapping("/{id}/opinioes/{opiniaoId}/ocultar")
  public String ocultarComentario(@PathVariable Long id, @PathVariable Long opiniaoId, @RequestParam boolean ocultar,
      RedirectAttributes flash) {
    opinioes.ocultar(opiniaoId, ocultar);
    flash.addFlashAttribute("msg", ocultar ? "Comentário ocultado. O cliente foi avisado." : "Comentário visível de novo.");
    return "redirect:/admin/eventos/" + id + "/opinioes";
  }

  /** Produtos em destaque do evento (vitrine com o multiplicador na loja; o XP vale para a compra inteira). */
  @GetMapping("/{id}/produtos")
  public String produtos(@PathVariable Long id, Model model) {
    var evento = eventos.listar(null).stream().filter(e -> e.id().equals(id)).findFirst()
        .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
    model.addAttribute("evento", evento);
    if (!model.containsAttribute("skus")) model.addAttribute("skus", String.join("\n", vitrine.skus(id)));
    model.addAttribute("maximo", EventoProdutosService.MAXIMO);
    return "admin/eventos-produtos";
  }

  @PostMapping("/{id}/produtos")
  public String salvarProdutos(@PathVariable Long id, @RequestParam(defaultValue = "") String skus, RedirectAttributes flash) {
    try {
      vitrine.definir(id, skus);
      flash.addFlashAttribute("msg", "Produtos em destaque gravados.");
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
      flash.addFlashAttribute("skus", skus);
    }
    return "redirect:/admin/eventos/" + id + "/produtos";
  }

  /** Opiniões de um evento: curtidas, notas e comentários (só a equipe lê os comentários). */
  @GetMapping("/{id}/opinioes")
  public String opinioes(@PathVariable Long id, Model model) {
    var evento = eventos.listar(null).stream().filter(e -> e.id().equals(id)).findFirst()
        .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
    model.addAttribute("evento", evento);
    model.addAttribute("resumo", opinioes.resumo(java.util.List.of(id), null).get(0));
    model.addAttribute("opinioes", opinioes.doEvento(id));
    return "admin/eventos-opinioes";
  }

  public record Rascunho(String titulo, String descricao, LocalDateTime inicio, LocalDateTime fim,
      int multiplicador, int limite, int meta, BigDecimal minimo, String selo, TipoEvento tipo) {}

  @GetMapping
  public String listar(Model model, @RequestParam(defaultValue = "false") boolean ativos) {
    var inicio = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
    model.addAttribute("rascunho", new Rascunho("Semana XP em Dobro",
        "Ganhe XP em dobro em compras aprovadas durante a campanha.",
        inicio, inicio.plusDays(7), 2, 20000, 1000, BigDecimal.ZERO, "Veterano da Semana LEVEL", TipoEvento.ESPECIAL));
    return pagina(model, ativos);
  }

  @PostMapping
  public String publicar(@RequestParam String titulo, @RequestParam String descricao,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime inicio,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fim,
      @RequestParam int multiplicador, @RequestParam(defaultValue = "0") int limite, @RequestParam int meta,
      @RequestParam BigDecimal minimo, @RequestParam String selo,
      @RequestParam(defaultValue = "ESPECIAL") TipoEvento tipo,
      @RequestParam(defaultValue = "publicar") String acao, Model model, RedirectAttributes flash) {
    try {
      if ("prever".equals(acao)) {
        var previa = eventos.preparar(titulo, descricao, inicio, fim, multiplicador, limite, meta, minimo, selo, tipo);
        model.addAttribute("previa", previa);
      } else {
        eventos.publicar(titulo, descricao, inicio, fim, multiplicador, limite, meta, minimo, selo, tipo);
        flash.addFlashAttribute("msg", "Evento publicado.");
        return "redirect:/admin/eventos";
      }
    } catch (IllegalArgumentException error) {
      model.addAttribute("erro", error.getMessage());
    }
    model.addAttribute("rascunho", new Rascunho(titulo, descricao, inicio, fim, multiplicador, limite, meta, minimo, selo, tipo));
    return pagina(model, false);
  }

  private String pagina(Model model, boolean ativos) {
    YearMonth mes = YearMonth.now();
    model.addAttribute("temporada", temporadas.findByAnoAndMes(mes.getYear(), mes.getMonthValue()).orElse(null));
    model.addAttribute("eventos", eventos.listar(null).stream()
        .filter(evento -> !ativos || evento.estado().equals("Em andamento"))
        .toList());
    model.addAttribute("ativos", ativos);
    model.addAttribute("tipos", TipoEvento.values());
    model.addAttribute("opinioes", opinioes.resumo(null).stream()
        .collect(java.util.stream.Collectors.toMap(EventoOpiniaoService.Resumo::eventoId, r -> r)));
    return "admin/eventos";
  }
}
