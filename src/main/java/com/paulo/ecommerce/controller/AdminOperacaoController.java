package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.repository.PedidoDevolucaoRepository;
import com.paulo.ecommerce.repository.PedidoReclamacaoRepository;
import com.paulo.ecommerce.repository.ProdutoPerguntaRepository;
import com.paulo.ecommerce.service.PostagemService;
import com.paulo.ecommerce.service.RelatorioService.Periodo;
import com.paulo.ecommerce.service.SaudeLojaService;
import com.paulo.ecommerce.service.SeparacaoService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Impressos da expedição e painel de saúde da loja. */
@Controller
@RequestMapping("/admin")
public class AdminOperacaoController {
  private final SeparacaoService separacao;
  private final SaudeLojaService saude;
  private final PostagemService postagem;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoDevolucaoRepository devolucoes;
  private final ProdutoPerguntaRepository perguntas;

  public AdminOperacaoController(
      SeparacaoService separacao, SaudeLojaService saude, PostagemService postagem,
      PedidoReclamacaoRepository reclamacoes, PedidoDevolucaoRepository devolucoes, ProdutoPerguntaRepository perguntas) {
    this.separacao = separacao;
    this.saude = saude;
    this.postagem = postagem;
    this.reclamacoes = reclamacoes;
    this.devolucoes = devolucoes;
    this.perguntas = perguntas;
  }

  @GetMapping("/expedicao/lista")
  public String lista(Model model) {
    model.addAttribute("lista", separacao.lista());
    model.addAttribute("geradaEm", LocalDateTime.now());
    return "admin/lista-separacao";
  }

  @GetMapping("/pedidos/{id}/ficha")
  public String ficha(@PathVariable Long id, Model model, RedirectAttributes flash) {
    try {
      model.addAttribute("f", separacao.ficha(id));
      return "admin/ficha-pedido";
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
      return "redirect:/admin/pedidos/" + id;
    }
  }

  @GetMapping("/saude")
  public String saude(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
      Model model) {
    Periodo periodo = Periodo.ultimosDias(60);
    try {
      if (inicio != null && fim != null) periodo = new Periodo(inicio, fim);
    } catch (IllegalArgumentException e) {
      model.addAttribute("erro", e.getMessage());
    }
    model.addAttribute("s", saude.calcular(periodo));
    model.addAttribute("postagem", postagem.resumo());
    model.addAttribute("reclamacoesAbertas", reclamacoes.countByEstado("ABERTA"));
    model.addAttribute("devolucoesAbertas", devolucoes.countByEstado("SOLICITADA"));
    model.addAttribute("perguntasAbertas", perguntas.countByEstado("PENDENTE"));
    return "admin/saude";
  }
}
