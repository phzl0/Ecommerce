package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.VerificacaoAdminService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela do código de acesso ao painel (verificação em duas etapas). */
@Controller
@RequestMapping("/admin/verificacao")
public class VerificacaoAdminController {
  private final VerificacaoAdminService verificacao;
  private final UsuarioRepository usuarios;

  public VerificacaoAdminController(VerificacaoAdminService verificacao, UsuarioRepository usuarios) {
    this.verificacao = verificacao;
    this.usuarios = usuarios;
  }

  @GetMapping
  public String pagina(Principal pessoa, HttpSession sessao, Model model) {
    if (verificacao.verificada(sessao, pessoa.getName())) return "redirect:" + destino(sessao);
    var usuario = usuarios.findByEmail(pessoa.getName()).orElseThrow();
    var envio = verificacao.enviar(sessao, usuario, false);
    if (envio.aviso() != null && !model.containsAttribute("erro")) model.addAttribute("erro", envio.aviso());
    if (envio.codigoLocal() != null) model.addAttribute("codigoLocal", envio.codigoLocal());
    model.addAttribute("email", mascarar(usuario.getEmail()));
    return "admin/verificacao";
  }

  @PostMapping
  public String conferir(@RequestParam(required = false) String codigo, Principal pessoa, HttpServletRequest request,
      RedirectAttributes flash) {
    try {
      verificacao.conferir(request.getSession(), pessoa.getName(), codigo);
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
      return "redirect:/admin/verificacao";
    }
    request.changeSessionId();
    return "redirect:" + destino(request.getSession());
  }

  @PostMapping("/reenviar")
  public String reenviar(Principal pessoa, HttpSession sessao, RedirectAttributes flash) {
    var envio = verificacao.enviar(sessao, usuarios.findByEmail(pessoa.getName()).orElseThrow(), true);
    if (envio.aviso() != null) flash.addFlashAttribute("erro", envio.aviso());
    else flash.addFlashAttribute("msg", "Enviamos um novo código.");
    if (envio.codigoLocal() != null) flash.addFlashAttribute("codigoLocal", envio.codigoLocal());
    return "redirect:/admin/verificacao";
  }

  /** Só volta para páginas do admin; qualquer outra coisa vai para a visão geral. */
  private static String destino(HttpSession sessao) {
    Object salvo = sessao.getAttribute(VerificacaoAdminService.DESTINO);
    sessao.removeAttribute(VerificacaoAdminService.DESTINO);
    String d = salvo instanceof String s ? s : "";
    return d.matches("/admin(/[\\w\\-./]*)?(\\?[\\w\\-.=&%+]*)?") && !d.contains("..") && !d.startsWith("/admin/verificacao") ? d : "/admin";
  }

  private static String mascarar(String email) {
    int arroba = email.indexOf('@');
    if (arroba <= 1) return email;
    return email.charAt(0) + "•••" + email.substring(arroba);
  }
}
