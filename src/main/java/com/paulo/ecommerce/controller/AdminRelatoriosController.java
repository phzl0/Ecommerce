package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ClienteAdminService;
import com.paulo.ecommerce.service.IndicadoresService;
import com.paulo.ecommerce.service.RelatorioService;
import com.paulo.ecommerce.service.RelatorioService.Periodo;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/admin/relatorios")
public class AdminRelatoriosController {
  private final RelatorioService relatorios;
  private final ClienteAdminService clientes;
  private final IndicadoresService indicadores;

  public AdminRelatoriosController(
      RelatorioService relatorios, ClienteAdminService clientes, IndicadoresService indicadores) {
    this.relatorios = relatorios;
    this.clientes = clientes;
    this.indicadores = indicadores;
  }

  @GetMapping("/indicadores")
  public String indicadores(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
      Model model) {
    try {
      model.addAttribute("i", indicadores.calcular(periodo(inicio, fim)));
    } catch (IllegalArgumentException e) {
      model.addAttribute("erro", e.getMessage());
      model.addAttribute("i", indicadores.calcular(Periodo.ultimosDias(30)));
    }
    return "admin/indicadores";
  }

  private static Periodo periodo(LocalDate inicio, LocalDate fim) {
    if (inicio == null && fim == null) return Periodo.ultimosDias(30);
    LocalDate f = fim == null ? LocalDate.now() : fim;
    return new Periodo(inicio == null ? f.minusDays(29) : inicio, f);
  }

  @GetMapping
  public String pagina(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
      Model model) {
    try {
      model.addAttribute("r", relatorios.vendas(periodo(inicio, fim)));
    } catch (IllegalArgumentException e) {
      model.addAttribute("erro", e.getMessage());
      model.addAttribute("r", relatorios.vendas(Periodo.ultimosDias(30)));
    }
    return "admin/relatorios";
  }

  @GetMapping("/pedidos.csv")
  public ResponseEntity<byte[]> pedidos(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
    Periodo p = periodo(inicio, fim);
    return csv("pedidos-" + p.inicio() + "-a-" + p.fim() + ".csv", relatorios.csvPedidos(p));
  }

  @GetMapping("/clientes.csv")
  public ResponseEntity<byte[]> clientesCsv() {
    return csv("clientes-" + LocalDate.now() + ".csv", relatorios.csvClientes(clientes.exportar()));
  }

  private static ResponseEntity<byte[]> csv(String nome, String conteudo) {
    return ResponseEntity.ok()
        .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(conteudo.getBytes(StandardCharsets.UTF_8));
  }
}
