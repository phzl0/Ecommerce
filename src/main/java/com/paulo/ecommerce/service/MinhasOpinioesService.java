package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.AnexoCliente;
import com.paulo.ecommerce.repository.*;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Opiniões" e "Perguntas" da conta (etapa D3): o que o cliente avaliou e perguntou, sempre preso à própria conta.
 * Editar a avaliação usa o formulário do produto; excluir apaga fotos e votos, e o XP já ganho não volta a contar.
 */
@Service
public class MinhasOpinioesService {
  public record Pendente(Long produtoId, String nome, String imagem, String pedido, LocalDateTime desde) {}
  public record Feita(Long id, Long produtoId, String nome, String imagem, int nota, String comentario, List<Long> fotos,
      long uteis, LocalDateTime criadaEm) {}
  public record Opinioes(List<Pendente> pendentes, List<Feita> feitas) {}
  public record Pergunta(Long id, Long produtoId, String produto, String imagem, String pergunta, String resposta, String estado,
      LocalDateTime criadaEm, LocalDateTime respondidaEm) {}

  private final UsuarioRepository usuarios;
  private final AvaliacaoRepository avaliacoes;
  private final AvaliacaoVotoRepository votos;
  private final PedidoRepository pedidos;
  private final ProdutoPerguntaRepository perguntas;
  private final ProdutoRepository produtos;
  private final AnexoService anexos;

  public MinhasOpinioesService(UsuarioRepository usuarios, AvaliacaoRepository avaliacoes, AvaliacaoVotoRepository votos,
      PedidoRepository pedidos, ProdutoPerguntaRepository perguntas, ProdutoRepository produtos, AnexoService anexos) {
    this.usuarios = usuarios;
    this.avaliacoes = avaliacoes;
    this.votos = votos;
    this.pedidos = pedidos;
    this.perguntas = perguntas;
    this.produtos = produtos;
    this.anexos = anexos;
  }

  @Transactional(readOnly = true)
  public Opinioes opinioes(String conta) {
    Long usuario = id(conta);
    var minhas = avaliacoes.minhas(usuario);
    Set<Long> avaliados = new HashSet<>();
    minhas.forEach(a -> avaliados.add(a.getProduto().getId()));
    var fotos = anexos.de(AnexoCliente.Contexto.AVALIACAO, minhas.stream().map(a -> a.getId()).toList());
    Map<Long, Long> uteis = new HashMap<>();
    if (!minhas.isEmpty())
      for (Object[] linha : votos.contar(minhas.stream().map(a -> a.getId()).toList())) uteis.put((Long) linha[0], (Long) linha[1]);
    var feitas = minhas.stream().map(a -> new Feita(a.getId(), a.getProduto().getId(), a.getProduto().getNome(),
        a.getProduto().getImagemUrl(), a.getNota(), a.getComentario(), fotos.getOrDefault(a.getId(), List.of()),
        uteis.getOrDefault(a.getId(), 0L), a.getCriadoEm())).toList();
    // Do pedido mais novo para o mais antigo: cada produto aparece uma vez, no pedido em que pode ser avaliado.
    var pendentes = new LinkedHashMap<Long, Pendente>();
    for (var p : pedidos.findByUsuarioIdOrderByDataPedidoDesc(usuario)) {
      if (!AvaliacaoService.podePedirAvaliacao(p)) continue;
      for (var i : p.getItens()) {
        Long produto = i.getProduto().getId();
        if (avaliados.contains(produto) || pendentes.containsKey(produto)) continue;
        pendentes.put(produto, new Pendente(produto, i.getNomeSnapshot(), i.getImagemSnapshot(), p.getNumero(),
            p.getDataPedido()));
      }
    }
    return new Opinioes(List.copyOf(pendentes.values()), feitas);
  }

  @Transactional
  public void excluirAvaliacao(String conta, Long avaliacaoId) {
    Long usuario = id(conta);
    var a = avaliacoes.findById(avaliacaoId).filter(x -> x.getUsuario().getId().equals(usuario))
        .orElseThrow(() -> new IllegalArgumentException("Avaliação não encontrada."));
    anexos.substituir(usuario, List.of(), AnexoCliente.Contexto.AVALIACAO, a.getId());
    votos.apagarDaAvaliacao(a.getId());
    avaliacoes.delete(a);
  }

  @Transactional(readOnly = true)
  public List<Pergunta> perguntas(String conta) {
    var lista = perguntas.findTop100ByUsuarioIdOrderByIdDesc(id(conta));
    Map<Long, com.paulo.ecommerce.model.Produto> porId = new HashMap<>();
    produtos.findAllById(lista.stream().map(p -> p.produtoId).distinct().toList()).forEach(p -> porId.put(p.getId(), p));
    return lista.stream().map(p -> {
      var produto = porId.get(p.produtoId);
      // Resposta oculta pela loja não aparece; a pergunta fica marcada como "não publicada".
      return new Pergunta(p.id, p.produtoId, produto == null ? "Produto removido" : produto.getNome(),
          produto == null ? null : produto.getImagemUrl(), p.pergunta, "RESPONDIDA".equals(p.estado) ? p.resposta : null,
          p.estado, p.criadaEm, "RESPONDIDA".equals(p.estado) ? p.respondidaEm : null);
    }).toList();
  }

  /** Só a pergunta ainda sem resposta pode ser apagada (a respondida já é pública no produto). */
  @Transactional
  public void excluirPergunta(String conta, Long perguntaId) {
    Long usuario = id(conta);
    var p = perguntas.findById(perguntaId).filter(x -> x.usuarioId.equals(usuario))
        .orElseThrow(() -> new IllegalArgumentException("Pergunta não encontrada."));
    if (!"PENDENTE".equals(p.estado)) throw new IllegalArgumentException("Só dá para excluir perguntas que ainda não foram respondidas.");
    perguntas.delete(p);
  }

  private Long id(String conta) {
    return usuarios.findByEmail(conta).orElseThrow().getId();
  }
}
