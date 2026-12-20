package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ProductImageStorage;
import com.paulo.ecommerce.service.ProdutoService;
import java.io.IOException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin → produto → Visualizador 3D: uma foto por ângulo (sem a traseira) e a chave que liga o visualizador na loja. */
@Controller
@RequestMapping("/admin/produtos/{id}/visualizador")
public class AdminVisualizadorController {
  private final ProdutoService produtos;
  private final ProductImageStorage imagens;

  public AdminVisualizadorController(ProdutoService produtos, ProductImageStorage imagens) {
    this.produtos = produtos;
    this.imagens = imagens;
  }

  /** Envia ou troca a foto de um ângulo; com {@code remover}, apaga a foto do ângulo. */
  @PostMapping("/angulo")
  public String angulo(@PathVariable Long id, @RequestParam String angulo,
      @RequestParam(required = false) MultipartFile foto, @RequestParam(required = false) String remover,
      RedirectAttributes flash) {
    try {
      if (remover != null) {
        produtos.angulo(id, angulo, null);
        flash.addFlashAttribute("msg", "Foto removida.");
      } else {
        if (foto == null || foto.isEmpty()) throw new IllegalArgumentException("Escolha a foto do ângulo.");
        produtos.angulo(id, angulo, imagens.save(foto));
        flash.addFlashAttribute("msg", "Foto do ângulo salva.");
      }
    } catch (IllegalArgumentException | IllegalStateException | IOException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return voltar(id);
  }

  @PostMapping
  public String ligar(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean ligar,
      RedirectAttributes flash) {
    try {
      produtos.visualizador(id, ligar);
      flash.addFlashAttribute("msg", ligar ? "Visualizador ligado na loja." : "Visualizador desligado.");
    } catch (IllegalArgumentException erro) {
      flash.addFlashAttribute("erro", erro.getMessage());
    }
    return voltar(id);
  }

  private static String voltar(Long id) {
    return "redirect:/admin/produtos/" + id + "/editar#visualizador";
  }
}
