package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.store.StoreCatalogResponse;
import com.paulo.ecommerce.dto.store.StoreBannerResponse;
import com.paulo.ecommerce.dto.store.StoreCategoryResponse;
import com.paulo.ecommerce.dto.store.StoreHomeResponse;
import com.paulo.ecommerce.dto.store.StoreProductCardResponse;
import com.paulo.ecommerce.dto.store.StoreProductDetailResponse;
import com.paulo.ecommerce.dto.store.StoreReviewResponse;
import com.paulo.ecommerce.model.Categoria;
import com.paulo.ecommerce.model.Produto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class StorefrontService {

    @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.ProdutoRepository produtos;
    private final ProdutoService produtoService;
    private final CategoriaService categoriaService;
    private final AvaliacaoService avaliacaoService;
    @org.springframework.beans.factory.annotation.Autowired private FreteService frete;
    @org.springframework.beans.factory.annotation.Autowired private AnexoService anexos;
    @org.springframework.beans.factory.annotation.Autowired private CompreJuntoService combos;

    @org.springframework.beans.factory.annotation.Autowired private ReputacaoVendedorService reputacao;
    @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.repository.VendedorRepository vendedoresRepo;
    public StorefrontService(ProdutoService produtoService,
                             CategoriaService categoriaService,
                             AvaliacaoService avaliacaoService) {
        this.produtoService = produtoService;
        this.categoriaService = categoriaService;
        this.avaliacaoService = avaliacaoService;
    }

    public StoreHomeResponse carregarHome() {
        return new StoreHomeResponse(
                "LEVEL COMMERCE",
                "Tecnologia, lifestyle e performance em uma vitrine premium.",
                "Uma loja pensada para conversao, com curadoria forte e visual de marca.",
                // Banners de exemplo: promoção, lançamento e parceria com marca inventada (marcados como exemplo).
                List.of(
                        banner("Monte o seu setup", "Notebooks, monitores, áudio e acessórios para jogar e trabalhar.",
                                "DESTAQUES DA LOJA", "Explorar catálogo", "/catalogo", "setup"),
                        banner("Semana do Setup: até 30% off", "Periféricos selecionados com preço de exemplo. Campanha demonstrativa.",
                                "PROMOÇÃO · EXEMPLO", "Ver ofertas", "/ofertas", "promocao"),
                        banner("Chegou o Headphone Pulse ANC", "Cancelamento de ruído para jogar sem distração. Lançamento de exemplo.",
                                "LANÇAMENTO · EXEMPLO", "Conhecer", "/catalogo?busca=Pulse", "lancamento"),
                        banner("LEVEL × NovaForge", "Parceria fictícia com uma marca inventada, só para mostrar o espaço de parcerias.",
                                "PARCERIA FICTÍCIA", "Ver produtos", "/catalogo", "parceria"),
                        banner("Descubra os eventos da LEVEL", "Acompanhe as campanhas da semana e desbloqueie selos na sua conta.",
                                "LEVEL REWARDS", "Ver eventos", "/eventos", "eventos")
                ),
                categoriaService.listarTodas().stream().map(this::toCategory).toList(),
                cards(raizes("relevancia",8)),
                cards(raizes("recentes",6))
        );
    }

    private static final java.util.Map<String, String> ARTE_BANNER = java.util.Map.of(
            "setup", "banner-setup.svg", "promocao", "banner-promocao.svg", "lancamento", "banner-lancamento.svg",
            "parceria", "banner-parceria.svg", "eventos", "banner-eventos.svg");

    private static StoreBannerResponse banner(String titulo, String subtitulo, String destaque, String cta, String href, String tema) {
        return new StoreBannerResponse(titulo, subtitulo, destaque, cta, href, "/app/demo/" + ARTE_BANNER.get(tema), tema);
    }

    public StoreCatalogResponse carregarCatalogo(String busca,
                                                 Long categoriaId,
                                                 BigDecimal precoMin,
                                                 BigDecimal precoMax,
                                                 String ordenacao) {
        return carregarCatalogo(busca,categoriaId,precoMin,precoMax,ordenacao,"","","",0,Filtros.NENHUM);
    }
    /** Filtros de marca, frete grátis, desconto no Pix e nota mínima (0 = qualquer). */
    public record Filtros(String marca,boolean freteGratis,boolean pix,int nota){public static final Filtros NENHUM=new Filtros("",false,false,0);}
    @org.springframework.beans.factory.annotation.Autowired private FacetasService facetas;
    @org.springframework.beans.factory.annotation.Autowired private BuscaService buscas;
    private static final BigDecimal SEM_FRETE_GRATIS=new BigDecimal("999999999");
    private List<Produto> raizes(String ordem,int limite){return produtos.catalogo(false,List.of(-1L),"",false,java.time.LocalDateTime.now(),false,SEM_FRETE_GRATIS,null,null,null,"","","",0,ordem,org.springframework.data.domain.PageRequest.of(0,limite)).getContent();}
    public StoreCatalogResponse carregarCatalogo(String busca,Long categoriaId,BigDecimal min,BigDecimal max,String ordem,String cor,String tamanho,String tipo,int pagina){
        return carregarCatalogo(busca,categoriaId,min,max,ordem,cor,tamanho,tipo,pagina,Filtros.NENHUM);
    }
    public StoreCatalogResponse carregarCatalogo(String busca,Long categoriaId,BigDecimal min,BigDecimal max,String ordem,String cor,String tamanho,String tipo,int pagina,Filtros filtros){
        if(min!=null&&min.signum()<0||max!=null&&max.signum()<0||min!=null&&max!=null&&min.compareTo(max)>0)throw new IllegalArgumentException("Confira a faixa de preços.");
        if(!java.util.Set.of("","FISICO","DIGITAL").contains(tipo))throw new IllegalArgumentException("Tipo de produto inválido.");
        if(filtros.nota()<0||filtros.nota()>5)throw new IllegalArgumentException("Nota mínima inválida.");
        boolean comBusca=busca!=null&&!busca.isBlank();
        var achados=comBusca?buscas.buscar(busca):new BuscaService.Resultado(List.of(),false);
        var gratisAcima=frete.config().gratisAcima;
        var page=produtos.catalogo(comBusca,achados.ids().isEmpty()?List.of(-1L):achados.ids(),filtros.marca().strip(),filtros.pix(),java.time.LocalDateTime.now(),
                filtros.freteGratis(),gratisAcima==null?SEM_FRETE_GRATIS:gratisAcima,categoriaId,min,max,cor.strip(),tamanho.strip(),tipo,
                filtros.nota()==0?0:filtros.nota()-0.05,ordem,org.springframework.data.domain.PageRequest.of(Math.max(0,pagina),24));
        return new StoreCatalogResponse(categoriaService.listarTodas().stream().map(this::toCategory).toList(),cards(page.getContent()),page.getTotalElements(),page.getNumber(),page.hasNext(),
                facetas.calcular(new FacetasService.Selecao(comBusca?achados.ids():null,categoriaId,filtros.marca().strip(),tipo,cor.strip(),tamanho.strip(),min,max,filtros.pix(),filtros.freteGratis(),gratisAcima,filtros.nota())),achados.aproximada());
    }

    public record Sugestoes(List<Sugestao> produtos,List<StoreCategoryResponse> categorias){}
    public record Sugestao(Long id,String nome,String imagemUrl,BigDecimal preco){}
    /** Enquanto o cliente digita: até 6 produtos, na ordem de semelhança, e categorias com o termo. */
    public Sugestoes sugerir(String texto){
        if(texto==null||texto.strip().length()<2)return new Sugestoes(List.of(),List.of());
        var ids=buscas.buscar(texto).ids().stream().limit(6).toList();
        var lista=produtos.findAllById(ids).stream().sorted(java.util.Comparator.comparingInt(p->ids.indexOf(p.getId()))).toList();
        var termos=BuscaService.palavras(texto);
        return new Sugestoes(cards(lista).stream().map(c->new Sugestao(c.id(),c.nome(),c.imagemUrl(),c.preco())).toList(),
                categoriaService.listarTodas().stream().filter(c->termos.stream().allMatch(BuscaService.normalizar(c.getNome())::contains)).limit(3).map(this::toCategory).toList());
    }

    /** Página pública da loja do vendedor (marketplace, etapa 6): reputação e anúncios ativos. Loja suspensa = 404. */
    public record LojaVendedor(ReputacaoVendedorService.VendedorPublico vendedor, List<StoreProductCardResponse> produtos) {}

    public LojaVendedor lojaVendedor(String slug) {
        var v = vendedoresRepo.findBySlug(slug).filter(com.paulo.ecommerce.model.Vendedor::aprovado)
                .orElseThrow(() -> new com.paulo.ecommerce.exception.RecursoNaoEncontradoException("Loja", 0L));
        var lista = produtos.findByVendedorIdAndProdutoPrincipalIdIsNullOrderByIdDesc(v.getId()).stream()
                .filter(Produto::publicado).limit(60).toList();
        return new LojaVendedor(reputacao.publico(v), cards(lista));
    }

    /** Cards na ordem pedida, para "vistos recentemente" e o histórico da conta (até 60). O que saiu da loja não volta. */
    public List<StoreProductCardResponse> porIds(List<Long> ids){
        if(ids.size()>60)throw new IllegalArgumentException("Peça até 60 produtos.");
        return cards(produtos.findAllById(ids).stream().filter(p->p.getProdutoPrincipalId()==null&&p.publicado())
                .sorted(java.util.Comparator.comparingInt(p->ids.indexOf(p.getId()))).toList());
    }

    public StoreProductDetailResponse carregarProduto(Long id) {
        Produto produto = produtoService.buscarPorId(id);
        if (!produtoService.disponivelNaLoja(produto)) throw new com.paulo.ecommerce.exception.RecursoNaoEncontradoException("Produto", id);
        Produto raiz=produto.getProdutoPrincipalId()==null?produto:produtoService.buscarPorId(produto.getProdutoPrincipalId());
        var familia=produtoService.familia(produto).stream().filter(Produto::publicado).toList();
        var imagens=produto.imagens().isEmpty()?raiz.imagens():produto.imagens();
        List<StoreProductCardResponse> relacionados = produto.getCategoria() == null
                ? List.of()
                : cards(produtoService.listarPorCategoria(produto.getCategoria().getId()).stream()
                .filter(rel -> rel.getProdutoPrincipalId()==null&&rel.publicado()&&!rel.getId().equals(raiz.getId()))
                .limit(4)
                .toList());

        var ficha = produto.getFichaTecnica() == null ? raiz.getFichaTecnica() : produto.getFichaTecnica();
        // Avaliações de todas as variações, como no card.
        var avaliacoes = avaliacaoService.listarPorFamilia(raiz.getId());
        var fotos = anexos.de(com.paulo.ecommerce.model.AnexoCliente.Contexto.AVALIACAO, avaliacoes.stream().limit(50).map(com.paulo.ecommerce.model.Avaliacao::getId).toList());
        var resumo = avaliacaoService.resumoPorFamilia(List.of(raiz.getId())).getOrDefault(raiz.getId(), new AvaliacaoService.Resumo(0, 0));

        return new StoreProductDetailResponse(
                produto.getId(),
                raiz.getNome(),
                produto.getSku(),
                produto.getMarca(),
                produto.getDescricaoCurta(),
                produto.getDescricao()==null||produto.getDescricao().isBlank()?raiz.getDescricao():produto.getDescricao(),
                imagens.isEmpty()?null:imagens.get(0),
                produto.getPreco(),
                produto.getEstoque(),
                produto.isDestaque(),
                resumo.media(),
                resumo.total(),
                toCategory(raiz.getCategoria()),
                relacionados,
                avaliacoes.stream()
                        .limit(50)
                        .map(avaliacao -> new StoreReviewResponse(
                                PerfilPublicoService.nome(avaliacao.getUsuario()),
                                avaliacao.getNota(),
                                avaliacao.getComentario(),
                                avaliacao.getCriadoEm() == null ? "" : avaliacao.getCriadoEm().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                                fotos.getOrDefault(avaliacao.getId(), List.of())
                        ))
                        .toList(),
                produto.getTipo().name(),raiz.getId(),produto.opcao(),
                familia.stream().map(v->new StoreProductDetailResponse.Variacao(v.getId(),v.getSku(),v.opcao().isBlank()?"Opção padrão":v.opcao(),v.getPreco(),v.getEstoque(),v.getImagemUrl())).toList(),imagens,
                produto.getPesoKg(),produto.getComprimentoCm(),produto.getLarguraCm(),produto.getAlturaCm(),produto.xpExtraAtual(),produto.getXpExtraFim(),
                produto.precoPix(),produto.precoPix()!=null?produto.getPromocaoFim():null,
                ficha==null?List.of():ficha.lines().map(l->l.split(": ",2)).filter(l->l.length==2)
                        .map(l->new StoreProductDetailResponse.Caracteristica(l[0],l[1])).toList(),
                java.util.stream.IntStream.rangeClosed(1,5).mapToObj(n->avaliacoes.stream().filter(a->a.getNota()==6-n).count()).toList(),
                produto.getGarantiaMeses()!=null?produto.getGarantiaMeses():raiz.getGarantiaMeses(),
                compreJunto(produto, raiz),
                produto.visualizador().isEmpty() ? raiz.visualizador() : produto.visualizador(),
                raiz.getVendedor() == null ? null : reputacao.publicoPorId(raiz.getVendedor().getId()),
                raiz.getEnvioPor().name()
        );
    }

    private StoreProductDetailResponse.CompreJunto compreJunto(Produto produto, Produto raiz) {
        var itens = combos.sugestoes(produto, produtoService::disponivelNaLoja).stream()
                .map(s -> new StoreProductDetailResponse.ItemCombo(s.produto().getId(), s.produto().getNome(),
                        s.produto().opcao().isBlank() ? null : s.produto().opcao(),
                        s.produto().getImagemUrl() != null ? s.produto().getImagemUrl() : s.produto().imagens().stream().findFirst().orElse(null),
                        s.produto().getPreco(), s.precoCombo(), s.produto().getEstoque(), s.produto().getTipo().name()))
                .toList();
        return itens.isEmpty() ? null : new StoreProductDetailResponse.CompreJunto(raiz.getCompreJuntoDesconto(), itens);
    }

    /** Monta os cards buscando notas e regra de frete grátis uma única vez para a lista. */
    List<StoreProductCardResponse> cards(List<Produto> lista) {
        if (lista.isEmpty()) return List.of();
        var notas = avaliacaoService.resumoPorFamilia(lista.stream().map(Produto::getId).toList());
        var gratisAcima = frete.config().gratisAcima;
        // Uma consulta para as variações de todos os cartões (antes eram duas por cartão).
        var raizes = lista.stream().map(Produto::raizId).collect(java.util.stream.Collectors.toSet());
        var porRaiz = produtos.familias(raizes).stream().filter(Produto::publicado)
                .sorted(java.util.Comparator.comparing(Produto::getId))
                .collect(java.util.stream.Collectors.groupingBy(Produto::raizId));
        return lista.stream().map(p -> toCard(p, porRaiz.getOrDefault(p.raizId(), List.of()), notas.get(p.getId()), gratisAcima)).toList();
    }

    private StoreProductCardResponse toCard(Produto produto, List<Produto> familia, AvaliacaoService.Resumo notas, BigDecimal gratisAcima) {
        var oferta=familia.stream().min(java.util.Comparator.comparing(Produto::getPreco)).orElse(produto);
        int saldo=(int)Math.min(Integer.MAX_VALUE,familia.stream().mapToLong(Produto::getEstoque).sum());
        return new StoreProductCardResponse(
                produto.getId(),
                produto.getNome(),
                produto.getSku(),
                produto.getMarca(),
                produto.getDescricaoCurta(),
                produto.getImagemUrl(),
                oferta.getPreco(),
                saldo,
                produto.isDestaque(),
                toCategory(produto.getCategoria()), familia.size()>1, familia.stream().mapToInt(Produto::xpExtraAtual).max().orElse(0),
                oferta.precoPix(), notas==null?0:notas.media(), notas==null?0:notas.total(),
                produto.getTipo()==Produto.Tipo.FISICO&&gratisAcima!=null&&oferta.getPreco().compareTo(gratisAcima)>=0
        );
    }

    /** Avaliações são públicas: mostra só o primeiro nome e a inicial do último. */
    static String nomePublico(String nome) {
        if (nome == null || nome.isBlank()) return "Cliente";
        var partes = nome.strip().split("\\s+");
        return partes.length == 1 ? partes[0] : partes[0] + " " + Character.toUpperCase(partes[partes.length - 1].charAt(0)) + ".";
    }

    private StoreCategoryResponse toCategory(Categoria categoria) {
        if (categoria == null) {
            return null;
        }
        return new StoreCategoryResponse(
                categoria.getId(),
                categoria.getNome(),
                categoria.getDescricao()
        );
    }
}
