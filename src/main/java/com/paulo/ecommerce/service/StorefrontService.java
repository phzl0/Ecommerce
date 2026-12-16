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
                List.of(
                        new StoreBannerResponse(
                                "Tecnologia para o seu dia",
                                "Encontre acessórios, áudio e equipamentos para trabalho e lazer.",
                                "DESTAQUES DA LOJA",
                                "Explorar catálogo",
                                "/catalogo",
                                "https://images.unsplash.com/photo-1498050108023-c5249f4df085?auto=format&fit=crop&w=1400&q=80"
                        ),
                        new StoreBannerResponse(
                                "Descubra os eventos da LEVEL",
                                "Acompanhe as campanhas da semana e desbloqueie selos na sua conta.",
                                "LEVEL REWARDS",
                                "Ver eventos",
                                "/eventos",
                                "https://images.unsplash.com/photo-1516321318423-f06f85e504b3?auto=format&fit=crop&w=1400&q=80"
                        )
                ),
                categoriaService.listarTodas().stream().map(this::toCategory).toList(),
                cards(raizes("relevancia",8)),
                cards(raizes("recentes",6))
        );
    }

    public StoreCatalogResponse carregarCatalogo(String busca,
                                                 Long categoriaId,
                                                 BigDecimal precoMin,
                                                 BigDecimal precoMax,
                                                 String ordenacao) {
        return carregarCatalogo(busca,categoriaId,precoMin,precoMax,ordenacao,"","","",0);
    }
    private List<Produto> raizes(String ordem,int limite){return produtos.catalogo("",null,null,null,"","","",ordem,java.time.LocalDateTime.now(),org.springframework.data.domain.PageRequest.of(0,limite)).getContent();}
    public StoreCatalogResponse carregarCatalogo(String busca,Long categoriaId,BigDecimal min,BigDecimal max,String ordem,String cor,String tamanho,String tipo,int pagina){
        if(min!=null&&min.signum()<0||max!=null&&max.signum()<0||min!=null&&max!=null&&min.compareTo(max)>0)throw new IllegalArgumentException("Confira a faixa de preços.");
        if(!java.util.Set.of("","FISICO","DIGITAL").contains(tipo))throw new IllegalArgumentException("Tipo de produto inválido.");
        var page=produtos.catalogo(busca==null?"":busca.strip(),categoriaId,min,max,cor.strip(),tamanho.strip(),tipo,ordem,java.time.LocalDateTime.now(),org.springframework.data.domain.PageRequest.of(Math.max(0,pagina),24));
        return new StoreCatalogResponse(categoriaService.listarTodas().stream().map(this::toCategory).toList(),cards(page.getContent()),page.getTotalElements(),page.getNumber(),page.hasNext());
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
        var resumo = avaliacaoService.resumoPorFamilia(List.of(raiz.getId())).getOrDefault(raiz.getId(), new AvaliacaoService.Resumo(0, 0));

        return new StoreProductDetailResponse(
                produto.getId(),
                raiz.getNome(),
                produto.getSku(),
                produto.getMarca(),
                produto.getDescricaoCurta(),
                produto.getDescricao()==null||produto.getDescricao().isBlank()?raiz.getDescricao():produto.getDescricao(),
                imagens.isEmpty()?null:imagens.get(0),
                produto.precoAtual(),
                produto.getEstoque(),
                produto.isDestaque(),
                resumo.media(),
                resumo.total(),
                toCategory(raiz.getCategoria()),
                relacionados,
                avaliacoes.stream()
                        .limit(5)
                        .map(avaliacao -> new StoreReviewResponse(
                                nomePublico(avaliacao.getUsuario().getNome()),
                                avaliacao.getNota(),
                                avaliacao.getComentario(),
                                avaliacao.getCriadoEm() == null ? "" : avaliacao.getCriadoEm().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                        ))
                        .toList(),
                produto.getTipo().name(),raiz.getId(),produto.opcao(),
                familia.stream().map(v->new StoreProductDetailResponse.Variacao(v.getId(),v.getSku(),v.opcao().isBlank()?"Opção padrão":v.opcao(),v.precoAtual(),v.getEstoque(),v.getImagemUrl())).toList(),imagens,
                produto.getPesoKg(),produto.getComprimentoCm(),produto.getLarguraCm(),produto.getAlturaCm(),produto.xpExtraAtual(),produto.getXpExtraFim(),
                produto.precoOriginal(),produto.emPromocao()?produto.getPromocaoFim():null,
                ficha==null?List.of():ficha.lines().map(l->l.split(": ",2)).filter(l->l.length==2)
                        .map(l->new StoreProductDetailResponse.Caracteristica(l[0],l[1])).toList(),
                java.util.stream.IntStream.rangeClosed(1,5).mapToObj(n->avaliacoes.stream().filter(a->a.getNota()==6-n).count()).toList()
        );
    }

    /** Monta os cards buscando notas e regra de frete grátis uma única vez para a lista. */
    private List<StoreProductCardResponse> cards(List<Produto> lista) {
        if (lista.isEmpty()) return List.of();
        var notas = avaliacaoService.resumoPorFamilia(lista.stream().map(Produto::getId).toList());
        var gratisAcima = frete.config().gratisAcima;
        return lista.stream().map(p -> toCard(p, notas.get(p.getId()), gratisAcima)).toList();
    }

    private StoreProductCardResponse toCard(Produto produto, AvaliacaoService.Resumo notas, BigDecimal gratisAcima) {
        var familia=produtoService.familia(produto).stream().filter(Produto::publicado).toList();
        var oferta=familia.stream().min(java.util.Comparator.comparing(Produto::precoAtual)).orElse(produto);
        int saldo=(int)Math.min(Integer.MAX_VALUE,familia.stream().mapToLong(Produto::getEstoque).sum());
        return new StoreProductCardResponse(
                produto.getId(),
                produto.getNome(),
                produto.getSku(),
                produto.getMarca(),
                produto.getDescricaoCurta(),
                produto.getImagemUrl(),
                oferta.precoAtual(),
                saldo,
                produto.isDestaque(),
                toCategory(produto.getCategoria()), familia.size()>1, familia.stream().mapToInt(Produto::xpExtraAtual).max().orElse(0),
                oferta.precoOriginal(), notas==null?0:notas.media(), notas==null?0:notas.total(),
                produto.getTipo()==Produto.Tipo.FISICO&&gratisAcima!=null&&oferta.precoAtual().compareTo(gratisAcima)>=0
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
