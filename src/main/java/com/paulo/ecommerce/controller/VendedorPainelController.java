package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.repository.CategoriaRepository;
import com.paulo.ecommerce.service.ProductImageStorage;
import com.paulo.ecommerce.service.VendedorAnuncioService;
import com.paulo.ecommerce.service.VendedorService;
import java.io.IOException;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Painel do vendedor (marketplace, etapa 2): resumo e anúncios. Só abre para loja aprovada; sem ela, volta para
 * "Vender na LEVEL". Vendas, financeiro e reclamações entram nas etapas seguintes.
 */
@Controller
@RequestMapping("/vendedor")
public class VendedorPainelController {
  private final VendedorService vendedores;
  private final VendedorAnuncioService anuncios;
  private final CategoriaRepository categorias;
  private final ProductImageStorage imagens;
  private final com.paulo.ecommerce.service.VendedorVendasService vendas;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.VendedorFinanceiroService financeiro;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.VendedorPosVendaService posVenda;

  public VendedorPainelController(VendedorService vendedores, VendedorAnuncioService anuncios,
      CategoriaRepository categorias, ProductImageStorage imagens, com.paulo.ecommerce.service.VendedorVendasService vendas) {
    this.vendedores = vendedores;
    this.anuncios = anuncios;
    this.categorias = categorias;
    this.imagens = imagens;
    this.vendas = vendas;
  }

  /** Loja não aprovada (ou de outra pessoa) nunca chega aos métodos. */
  static class SemLoja extends RuntimeException {}

  @ExceptionHandler(SemLoja.class)
  public String semLoja() {
    return "redirect:/conta/vender";
  }

  Vendedor loja(Principal conta, Model model) {
    var v = vendedores.aprovado(conta.getName()).orElseThrow(SemLoja::new);
    if (model != null) model.addAttribute("loja", v);
    return v;
  }

  @GetMapping
  public String resumo(Principal conta, Model model) {
    var v = loja(conta, model);
    var lista = anuncios.anuncios(v);
    model.addAttribute("totalAnuncios", lista.size());
    model.addAttribute("ativos", anuncios.ativos(v));
    model.addAttribute("semEstoque", lista.stream().filter(p -> p.getEstoque() == 0).count());
    model.addAttribute("aEnviar", vendas.aEnviar(v));
    model.addAttribute("saldoLiberado", financeiro.extrato(v).disponivel());
    model.addAttribute("pagina", "resumo");
    return "vendedor/resumo";
  }

  @GetMapping("/anuncios")
  public String lista(Principal conta, Model model) {
    var v = loja(conta, model);
    model.addAttribute("anuncios", anuncios.anuncios(v));
    model.addAttribute("pagina", "anuncios");
    return "vendedor/anuncios";
  }

  @GetMapping("/anuncios/novo")
  public String novo(Principal conta, Model model) {
    loja(conta, model);
    return formulario(model, VendedorAnuncioService.Formulario.vazio(), null);
  }

  @GetMapping("/anuncios/{id}")
  public String editar(@PathVariable Long id, Principal conta, Model model, RedirectAttributes flash) {
    var v = loja(conta, model);
    try {
      var p = anuncios.doVendedor(v, id);
      return formulario(model, anuncios.formulario(v, id), p);
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
      return "redirect:/vendedor/anuncios";
    }
  }

  @PostMapping("/anuncios/salvar")
  public String salvar(@ModelAttribute VendedorAnuncioService.Formulario form,
      @RequestParam(required = false) MultipartFile imagem, Principal conta, Model model, RedirectAttributes flash) {
    var v = loja(conta, model);
    try {
      String url = imagem != null && !imagem.isEmpty() ? imagens.save(imagem) : null;
      var p = anuncios.salvar(v, form, url);
      flash.addFlashAttribute("msg", form.id() == null ? "Anúncio criado." : "Anúncio salvo.");
      return "redirect:/vendedor/anuncios/" + p.getId();
    } catch (IllegalArgumentException | IllegalStateException e) {
      model.addAttribute("erro", e.getMessage());
    } catch (IOException e) {
      model.addAttribute("erro", "Não foi possível salvar a foto. Envie JPG, PNG ou WebP.");
    }
    Produto atual = null;
    if (form.id() != null) {
      try {
        atual = anuncios.doVendedor(v, form.id());
      } catch (IllegalArgumentException outro) {
        return "redirect:/vendedor/anuncios";
      }
    }
    return formulario(model, form, atual);
  }

  @PostMapping("/anuncios/{id}/estoque")
  public String estoque(@PathVariable Long id, @RequestParam int delta, @RequestParam String motivo, Principal conta,
      RedirectAttributes flash) {
    var v = loja(conta, null);
    try {
      anuncios.ajustarEstoque(v, id, delta, motivo);
      flash.addFlashAttribute("msg", "Estoque ajustado.");
    } catch (IllegalArgumentException | IllegalStateException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/vendedor/anuncios/" + id;
  }

  @PostMapping("/anuncios/{id}/publicar")
  public String publicar(@PathVariable Long id, @RequestParam boolean publicar, Principal conta, RedirectAttributes flash) {
    var v = loja(conta, null);
    try {
      anuncios.publicar(v, id, publicar);
      flash.addFlashAttribute("msg", publicar ? "Anúncio ativo na loja." : "Anúncio pausado.");
    } catch (IllegalArgumentException | IllegalStateException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/vendedor/anuncios";
  }

  @GetMapping("/vendas")
  public String vendas(Principal conta, Model model) {
    var v = loja(conta, model);
    model.addAttribute("vendas", vendas.vendas(v));
    model.addAttribute("pagina", "vendas");
    return "vendedor/vendas";
  }

  @PostMapping("/vendas/{pedidoId}/enviar")
  public String enviar(@PathVariable Long pedidoId, @RequestParam String transportadora, @RequestParam String codigo,
      @RequestParam(required = false) String url, Principal conta, RedirectAttributes flash) {
    var v = loja(conta, null);
    try {
      vendas.enviar(v, pedidoId, transportadora, codigo, url);
      flash.addFlashAttribute("msg", "Rastreio informado. O cliente foi avisado.");
    } catch (IllegalArgumentException | IllegalStateException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/vendedor/vendas";
  }

  @GetMapping("/financeiro")
  public String financeiro(Principal conta, Model model) {
    var v = loja(conta, model);
    model.addAttribute("extrato", financeiro.extrato(v));
    model.addAttribute("pagina", "financeiro");
    return "vendedor/financeiro";
  }

  @GetMapping("/reclamacoes")
  public String reclamacoes(Principal conta, Model model) {
    var v = loja(conta, model);
    model.addAttribute("casos", posVenda.casos(v));
    model.addAttribute("pagina", "reclamacoes");
    return "vendedor/reclamacoes";
  }

  @PostMapping("/reclamacoes/{pedidoId}/responder")
  public String responder(@PathVariable Long pedidoId, @RequestParam String mensagem, Principal conta, RedirectAttributes flash) {
    var v = loja(conta, null);
    try {
      posVenda.responder(v, pedidoId, mensagem);
      flash.addFlashAttribute("msg", "Resposta enviada ao cliente.");
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/vendedor/reclamacoes";
  }

  private String formulario(Model model, VendedorAnuncioService.Formulario form, Produto atual) {
    model.addAttribute("form", form);
    model.addAttribute("atual", atual);
    model.addAttribute("categorias", categorias.findAll(org.springframework.data.domain.Sort.by("nome")));
    model.addAttribute("pagina", "anuncios");
    return "vendedor/anuncio-form";
  }
}
