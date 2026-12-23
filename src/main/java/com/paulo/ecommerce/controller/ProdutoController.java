package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.MetaPaginaService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.HtmlUtils;

/** Entrega a vitrine (index.html) com título, descrição e prévia próprios de cada página, além de robots.txt e sitemap.xml. */
@Controller
public class ProdutoController {
    private static final java.util.regex.Pattern TITULO = java.util.regex.Pattern.compile("<title>.*?</title>\\s*<");
    private static final java.util.regex.Pattern DESCRICAO = java.util.regex.Pattern.compile("\\s*<meta name=\"description\"[^>]*>");
    private final MetaPaginaService metas;
    private final com.paulo.ecommerce.config.LojaAssets assets;
    private final com.paulo.ecommerce.service.EventoFaixaService faixa;
    private final com.fasterxml.jackson.databind.ObjectMapper json;

    public ProdutoController(MetaPaginaService metas, com.paulo.ecommerce.config.LojaAssets assets,
            com.paulo.ecommerce.service.EventoFaixaService faixa, com.fasterxml.jackson.databind.ObjectMapper json) {
        this.metas = metas;
        this.assets = assets;
        this.faixa = faixa;
        this.json = json;
    }

    /** Folhas de estilo da vitrine num arquivo só; o endereço muda junto com o conteúdo. */
    @GetMapping(value = "/app/v-{versao}/loja.pacote.css", produces = "text/css")
    public ResponseEntity<String> estilos() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePublic().immutable())
            .contentType(new MediaType("text", "css", StandardCharsets.UTF_8)).body(assets.estilos());
    }

    /** A comparação Gratuito × Premium virou janela na trilha (etapa 5 de 22/12/2026): o endereço antigo a abre. */
    @GetMapping("/passe/premium")
    public String comparacaoPremium() {
        return "redirect:/passe?comparar=1";
    }

    @GetMapping({"/", "/produtos", "/produtos/{id}", "/catalogo", "/ofertas", "/comparar", "/produto/{id}", "/sacola", "/conta", "/conta/beneficios", "/conta/vip", "/conta/digitais", "/conta/bau/{id}/entrega", "/conta/endereco", "/conta/favoritos", "/conta/correio", "/conta/privacidade", "/conta/opinioes", "/conta/perguntas", "/conta/comunicacoes", "/conta/cupons", "/conta/historico", "/conta/reclamacoes", "/conta/vender", "/ajuda", "/confirmar-email", "/confirmar-troca-email", "/checkout", "/login", "/cadastro", "/recuperar-senha", "/redefinir-senha", "/pagamento/retorno", "/passe", "/passe/missoes", "/passe/historico", "/eventos", "/jogador/{codigo}", "/loja/{slug}", "/perfil", "/pedidos", "/pedidos/{id}"})
    public ResponseEntity<String> storefront(HttpServletRequest request, @RequestParam(required = false) String categoriaId) throws IOException {
        Long categoria = null;
        try { if (categoriaId != null) categoria = Long.valueOf(categoriaId); } catch (NumberFormatException ignorado) { /* sem categoria */ }
        var meta = metas.para(request.getRequestURI(), categoria);
        String pagina = assets.pagina(request.getRequestURI());
        pagina = DESCRICAO.matcher(pagina).replaceFirst("");
        pagina = TITULO.matcher(pagina).replaceFirst(java.util.regex.Matcher.quoteReplacement(metas.cabecalho(meta) + "    <"));
        // Só "há sessão": a página guarda o lugar certo (passe, barra de nível) antes de a conta carregar.
        String sessao = request.getUserPrincipal() != null ? "<meta name=\"lc-sessao\" content=\"1\">" : "";
        pagina = pagina.replace("</head>", metaEvento() + sessao + "</head>");
        return ResponseEntity.status(meta.existe() ? HttpStatus.OK : HttpStatus.NOT_FOUND)
            .cacheControl(CacheControl.noCache())
            .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
            .body(pagina);
    }

    /** Evento da faixa do topo já na página, para a faixa aparecer junto com o cabeçalho (sem a tela pular). */
    private String metaEvento() {
        var atual = faixa.atual();
        if (atual == null) return "";
        try {
            return "    <meta name=\"lc-evento\" content=\"" + HtmlUtils.htmlEscape(json.writeValueAsString(atual), "UTF-8") + "\">\n";
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return "";
        }
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> robots() {
        String texto = """
            User-agent: *
            Disallow: /admin
            Disallow: /api/
            Disallow: /conta
            Disallow: /sacola
            Disallow: /checkout
            Disallow: /pedidos
            Disallow: /perfil
            Disallow: /pagamento
            Disallow: /login
            Disallow: /cadastro

            Sitemap: %s/sitemap.xml
            """.formatted(metas.base());
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1))).body(texto);
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        var xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (var url : metas.enderecos()) {
            xml.append("  <url><loc>").append(HtmlUtils.htmlEscape(url.endereco())).append("</loc>");
            if (url.alterado() != null) xml.append("<lastmod>").append(url.alterado().format(DateTimeFormatter.ISO_LOCAL_DATE)).append("</lastmod>");
            xml.append("</url>\n");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1))).body(xml.append("</urlset>\n").toString());
    }
}
