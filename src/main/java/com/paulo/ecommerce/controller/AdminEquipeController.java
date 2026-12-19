package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.config.AcessoEquipe;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.service.EquipeService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin → Equipe (só o dono): quem acessa o painel e com qual função. */
@Controller
@RequestMapping("/admin/equipe")
public class AdminEquipeController {
  private final EquipeService equipe;

  public AdminEquipeController(EquipeService equipe) {
    this.equipe = equipe;
  }

  @GetMapping
  public String pagina(Model model, Principal dono) {
    model.addAttribute("pessoas", equipe.listar());
    model.addAttribute("funcoes", Usuario.Role.EQUIPE);
    model.addAttribute("descricoes", AcessoEquipe.DESCRICOES);
    model.addAttribute("eu", dono.getName());
    return "admin/equipe";
  }

  @PostMapping
  public String adicionar(@RequestParam(required = false) String nome, @RequestParam String email,
      @RequestParam String funcao, Principal dono, RedirectAttributes flash) {
    try {
      boolean nova = equipe.adicionar(nome, email, funcao, dono.getName());
      flash.addFlashAttribute("msg", nova
          ? "Pessoa adicionada. Enviamos um e-mail para ela criar a senha."
          : "Conta adicionada à equipe. A função vale no próximo login.");
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return "redirect:/admin/equipe";
  }

  @PostMapping("/{id}/funcao")
  public String funcao(@PathVariable Long id, @RequestParam String funcao, Principal dono, RedirectAttributes flash) {
    try {
      equipe.mudarFuncao(id, funcao, dono.getName());
      flash.addFlashAttribute("msg", "Função alterada. A pessoa precisa entrar de novo.");
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return "redirect:/admin/equipe";
  }

  @PostMapping("/{id}/remover")
  public String remover(@PathVariable Long id, Principal dono, RedirectAttributes flash) {
    try {
      equipe.remover(id, dono.getName());
      flash.addFlashAttribute("msg", "Pessoa tirada da equipe. A conta continua existindo como cliente.");
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return "redirect:/admin/equipe";
  }
}
