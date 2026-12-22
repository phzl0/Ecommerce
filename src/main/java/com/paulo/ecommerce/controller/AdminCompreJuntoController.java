package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.CompreJuntoService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin → produto → Compre junto: até dois SKUs sugeridos e o desconto sobre eles. */
@Controller
@RequestMapping("/admin/produtos/{id}/compre-junto")
public class AdminCompreJuntoController {
  private final CompreJuntoService combos;

  public AdminCompreJuntoController(CompreJuntoService combos) {
    this.combos = combos;
  }

  @PostMapping
  public String salvar(@PathVariable Long id, @RequestParam(required = false) String sku1,
      @RequestParam(required = false) String sku2, @RequestParam(required = false) Integer desconto,
      RedirectAttributes flash) {
    try {
      combos.salvar(id, sku1, sku2, desconto);
      flash.addFlashAttribute("msg", desconto == null ? "Compre junto desligado." : "Compre junto salvo.");
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return "redirect:/admin/produtos/" + id + "/editar#compre-junto";
  }
}
