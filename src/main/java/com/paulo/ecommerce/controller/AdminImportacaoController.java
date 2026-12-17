package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ImportacaoProdutosService;
import com.paulo.ecommerce.service.planilha.Planilha;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

/** Admin → Produtos → Importar planilha: modelo, prévia com erros por linha e importação. */
@Controller
@RequestMapping("/admin/produtos")
public class AdminImportacaoController {
  private static final long MAX_BYTES = 2L * 1024 * 1024;
  private static final String SESSAO = "importacaoProdutos";
  private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

  /** Planilha lida, guardada na sessão entre a prévia e a confirmação. */
  record Pendente(String token, String arquivo, List<Planilha.Linha> linhas) implements java.io.Serializable {}

  private final ImportacaoProdutosService importacao;

  public AdminImportacaoController(ImportacaoProdutosService importacao) {
    this.importacao = importacao;
  }

  @GetMapping("/importar")
  public String pagina(Model model) {
    model.addAttribute("colunas", importacao.cabecalho());
    return "admin/produtos/importar";
  }

  @PostMapping("/importar")
  public String previa(@RequestParam("arquivo") MultipartFile arquivo, HttpSession sessao, Principal admin, Model model) {
    model.addAttribute("colunas", importacao.cabecalho());
    try {
      if (arquivo.isEmpty()) throw new IllegalArgumentException("Escolha a planilha.");
      if (arquivo.getSize() > MAX_BYTES) throw new IllegalArgumentException("A planilha passa de 2 MB. Divida em arquivos menores.");
      var linhas = Planilha.ler(arquivo.getOriginalFilename(), arquivo.getBytes());
      var ignoradas = importacao.colunasIgnoradas(linhas);
      var relatorio = importacao.processar(linhas, false, admin.getName());
      var pendente = new Pendente(UUID.randomUUID().toString(), nome(arquivo.getOriginalFilename()), linhas);
      sessao.setAttribute(SESSAO, pendente);
      model.addAttribute("relatorio", relatorio);
      model.addAttribute("ignoradas", ignoradas);
      model.addAttribute("token", pendente.token());
      model.addAttribute("arquivo", pendente.arquivo());
    } catch (IllegalArgumentException | IOException erro) {
      model.addAttribute("erro", erro instanceof IOException ? "Não foi possível ler a planilha." : erro.getMessage());
    }
    return "admin/produtos/importar";
  }

  @PostMapping("/importar/confirmar")
  public String confirmar(@RequestParam String token, HttpSession sessao, Principal admin, Model model) {
    model.addAttribute("colunas", importacao.cabecalho());
    if (!(sessao.getAttribute(SESSAO) instanceof Pendente pendente) || !pendente.token().equals(token)) {
      model.addAttribute("erro", "A prévia expirou ou já foi importada. Envie a planilha de novo.");
      return "admin/produtos/importar";
    }
    sessao.removeAttribute(SESSAO);
    model.addAttribute("relatorio", importacao.processar(pendente.linhas(), true, admin.getName()));
    model.addAttribute("arquivo", pendente.arquivo());
    return "admin/produtos/importar";
  }

  @GetMapping("/importar/modelo.{formato}")
  public ResponseEntity<byte[]> modelo(@PathVariable String formato) throws IOException {
    return arquivo("modelo-produtos", formato, importacao.exemplo());
  }

  @GetMapping("/exportar.{formato}")
  public ResponseEntity<byte[]> exportar(@PathVariable String formato) throws IOException {
    return arquivo("produtos-" + java.time.LocalDate.now(), formato, importacao.exportar());
  }

  private ResponseEntity<byte[]> arquivo(String nome, String formato, List<List<String>> linhas) throws IOException {
    boolean csv = "csv".equals(formato);
    if (!csv && !"xlsx".equals(formato)) return ResponseEntity.notFound().build();
    byte[] corpo = csv ? Planilha.csv(importacao.cabecalho(), linhas) : Planilha.xlsx("Produtos", importacao.cabecalho(), linhas);
    return ResponseEntity.ok()
        .contentType(csv ? new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8) : XLSX)
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome + "." + formato).build().toString())
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(corpo);
  }

  private static String nome(String original) {
    String n = original == null ? "planilha" : original.replaceAll(".*[/\\\\]", "");
    return n.length() > 80 ? n.substring(0, 80) : n;
  }
}
