package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.store.StoreCatalogResponse;
import com.paulo.ecommerce.dto.store.StoreHomeResponse;
import com.paulo.ecommerce.dto.store.StoreProductDetailResponse;
import com.paulo.ecommerce.dto.store.StoreReviewRequest;
import com.paulo.ecommerce.service.AvaliacaoService;
import com.paulo.ecommerce.service.StorefrontService;
import java.math.BigDecimal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/store")
public class StorefrontApiController {

  private final StorefrontService storefrontService;
  private final AvaliacaoService avaliacaoService;

  public StorefrontApiController(
      StorefrontService storefrontService, AvaliacaoService avaliacaoService) {
    this.storefrontService = storefrontService;
    this.avaliacaoService = avaliacaoService;
  }

  @GetMapping("/home")
  public StoreHomeResponse home() {
    return storefrontService.carregarHome();
  }

  @GetMapping("/catalog")
  public StoreCatalogResponse catalog(
      @RequestParam(required = false) String busca,
      @RequestParam(required = false) Long categoriaId,
      @RequestParam(required = false) BigDecimal precoMin,
      @RequestParam(required = false) BigDecimal precoMax,
      @RequestParam(defaultValue = "relevancia") String ordenacao,
      @RequestParam(defaultValue="") String cor,@RequestParam(defaultValue="") String tamanho,@RequestParam(defaultValue="") String tipo,@RequestParam(defaultValue="0") int pagina,
      @RequestParam(defaultValue="") String marca,@RequestParam(defaultValue="false") boolean freteGratis,@RequestParam(defaultValue="false") boolean pix,@RequestParam(defaultValue="0") int nota) {
    return storefrontService.carregarCatalogo(busca, categoriaId, precoMin, precoMax, ordenacao,cor,tamanho,tipo,pagina,
        new StorefrontService.Filtros(marca,freteGratis,pix,nota));
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.CupomCampanhaService cupons;

  /** Cupons que a loja divulga. Para quem está logado, só os que ainda pode usar. */
  @GetMapping("/coupons")
  public java.util.List<com.paulo.ecommerce.service.CupomCampanhaService.Divulgado> cupons(java.security.Principal usuario) {
    return cupons.divulgados(usuario == null ? null : usuario.getName());
  }

  @GetMapping("/suggest")
  public StorefrontService.Sugestoes sugerir(@RequestParam(defaultValue = "") String q) {
    return storefrontService.sugerir(q);
  }

  @GetMapping("/products")
  public java.util.List<com.paulo.ecommerce.dto.store.StoreProductCardResponse> porIds(@RequestParam java.util.List<Long> ids) {
    return storefrontService.porIds(ids);
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.AnexoService anexos;

  /** Foto publicada numa avaliação. As de atendimento e devolução não saem por aqui. */
  @GetMapping("/review-photos/{id}")
  public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> fotoAvaliacao(@PathVariable Long id) {
    return AnexoController.imagem(anexos.abrirDeAvaliacao(id), org.springframework.http.CacheControl.maxAge(java.time.Duration.ofHours(1)));
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.FreteService frete;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.CepService ceps;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.ProdutoRepository produtos;

  public record FreteProduto(BigDecimal valor, Integer prazoMin, Integer prazoMax, boolean gratis, String uf, String cidade,
      com.paulo.ecommerce.service.EstimativaEntrega.Estimativa entrega) {}

  /** Frete de 1 unidade até o CEP (ou UF) informado, para a página do produto. Mesmo cálculo do checkout. */
  @GetMapping("/products/{id}/shipping")
  public FreteProduto frete(@PathVariable Long id, @RequestParam(required = false) String cep,
      @RequestParam(required = false) String uf) {
    var produto = produtos.findById(id).filter(com.paulo.ecommerce.model.Produto::isAtivo)
        .orElseThrow(() -> new com.paulo.ecommerce.exception.RecursoNaoEncontradoException("Produto", id));
    String cidade = null;
    if (cep != null && !cep.isBlank()) {
      var endereco = ceps.buscarCep(cep);
      if (endereco.isErro() || endereco.getUf() == null) throw new IllegalArgumentException("CEP não encontrado. Confira os números.");
      uf = endereco.getUf();
      cidade = endereco.getLocalidade();
    }
    if (com.paulo.ecommerce.service.FreteService.regiaoDaUf(uf) == null) throw new IllegalArgumentException("Informe um CEP válido.");
    var c = frete.cotar(uf, java.util.List.of(new com.paulo.ecommerce.service.FreteService.Item(produto, 1)), produto.getPreco());
    return new FreteProduto(c.valor(), c.prazoMin(), c.prazoMax(), c.gratis(), uf.toUpperCase(java.util.Locale.ROOT), cidade,
        com.paulo.ecommerce.service.EstimativaEntrega.antesDoPagamento(c.prazoMin(), c.prazoMax(), frete.config().getHoraCorte(), java.time.LocalDateTime.now()));
  }

  @GetMapping("/sellers/{slug}")
  public com.paulo.ecommerce.service.StorefrontService.LojaVendedor loja(@PathVariable String slug) {
    return storefrontService.lojaVendedor(slug);
  }

  @GetMapping("/products/{id}")
  public StoreProductDetailResponse produto(@PathVariable Long id) {
    return storefrontService.carregarProduto(id);
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.PerguntaService perguntas;

  public record PerguntaRequest(
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min = 10, max = 500) String pergunta,
      @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min = 8, max = 80) String chave) {}

  /** Perguntas respondidas (públicas) e, para quem está logado, as suas ainda sem resposta. */
  @GetMapping("/products/{id}/questions")
  public com.paulo.ecommerce.service.PerguntaService.Vitrine perguntas(
      @PathVariable Long id, java.security.Principal usuario) {
    return perguntas.vitrine(id, usuario == null ? null : usuario.getName());
  }

  @PostMapping("/products/{id}/questions")
  public com.paulo.ecommerce.service.PerguntaService.Vitrine perguntar(
      @PathVariable Long id, @jakarta.validation.Valid @RequestBody PerguntaRequest request,
      java.security.Principal usuario) {
    perguntas.perguntar(id, usuario.getName(), request.pergunta(), request.chave());
    return perguntas.vitrine(id, usuario.getName());
  }

  @PostMapping("/products/{id}/reviews")
  public StoreProductDetailResponse avaliar(
      @PathVariable Long id,
      @jakarta.validation.Valid @RequestBody StoreReviewRequest request,
      @AuthenticationPrincipal UserDetails userDetails) {
    avaliacaoService.avaliar(id, userDetails.getUsername(), request.nota(), request.comentario(), request.fotos());
    return storefrontService.carregarProduto(id);
  }
}
