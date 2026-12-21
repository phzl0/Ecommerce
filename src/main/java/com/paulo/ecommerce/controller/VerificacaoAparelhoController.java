package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.Dispositivo;
import com.paulo.ecommerce.service.VerificacaoAparelhoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Página do código de aparelho novo do cliente (etapa D2). */
@Controller
@RequestMapping("/verificar-acesso")
public class VerificacaoAparelhoController {
  private final VerificacaoAparelhoService verificacao;

  public VerificacaoAparelhoController(VerificacaoAparelhoService verificacao) {
    this.verificacao = verificacao;
  }

  @GetMapping
  public String pagina(HttpServletRequest request, Model model) {
    var sessao = request.getSession(false);
    if (!VerificacaoAparelhoService.pendente(sessao)) return "redirect:/";
    var envio = verificacao.enviar(sessao, false, request.getHeader("User-Agent"));
    if (envio.aviso() != null && !model.containsAttribute("erro")) model.addAttribute("erro", envio.aviso());
    if (envio.codigoLocal() != null) model.addAttribute("codigoLocal", envio.codigoLocal());
    model.addAttribute("email", mascarar(verificacao.quem(sessao).getEmail()));
    model.addAttribute("aparelho", Dispositivo.rotulo(request.getHeader("User-Agent")));
    return "auth/verificar-acesso";
  }

  @PostMapping
  public String conferir(@RequestParam(required = false) String codigo, HttpServletRequest request, HttpServletResponse response,
      RedirectAttributes flash) {
    try {
      return "redirect:" + verificacao.conferir(request, response, codigo);
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
      return "redirect:/verificar-acesso";
    }
  }

  @PostMapping("/reenviar")
  public String reenviar(HttpServletRequest request, RedirectAttributes flash) {
    var sessao = request.getSession(false);
    if (!VerificacaoAparelhoService.pendente(sessao)) return "redirect:/";
    var envio = verificacao.enviar(sessao, true, request.getHeader("User-Agent"));
    if (envio.aviso() != null) flash.addFlashAttribute("erro", envio.aviso());
    else flash.addFlashAttribute("msg", "Enviamos um novo código.");
    if (envio.codigoLocal() != null) flash.addFlashAttribute("codigoLocal", envio.codigoLocal());
    return "redirect:/verificar-acesso";
  }

  static String mascarar(String email) {
    int arroba = email.indexOf('@');
    if (arroba <= 1) return email;
    return email.charAt(0) + "•••" + email.substring(arroba);
  }
}
