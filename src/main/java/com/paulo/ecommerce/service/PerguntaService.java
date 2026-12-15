package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.ProdutoPergunta;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Perguntas e respostas do produto (padrão de marketplace). A resposta é pública; o autor não aparece. */
@Service
@Transactional
public class PerguntaService {
  /** Limite de perguntas sem resposta por cliente (evita enxurrada); editável no admin. */
  @org.springframework.beans.factory.annotation.Autowired private ConfiguracaoService configuracoes;

  public record Publica(Long id, String pergunta, String resposta, LocalDateTime respondidaEm) {}
  public record Minha(Long id, String pergunta, LocalDateTime criadaEm) {}
  public record Vitrine(List<Publica> respondidas, List<Minha> minhasPendentes) {}
  public record ParaAdmin(ProdutoPergunta pergunta, String produto) {}

  private final ProdutoPerguntaRepository perguntas;
  private final ProdutoRepository produtos;
  private final UsuarioRepository usuarios;
  private final NotificacaoService notificacoes;
  private final EmailService email;

  public PerguntaService(ProdutoPerguntaRepository perguntas, ProdutoRepository produtos, UsuarioRepository usuarios,
      NotificacaoService notificacoes, EmailService email) {
    this.perguntas = perguntas; this.produtos = produtos; this.usuarios = usuarios;
    this.notificacoes = notificacoes; this.email = email;
  }

  @Transactional(readOnly = true)
  public Vitrine vitrine(Long produtoId, String emailCliente) {
    var respondidas = perguntas.findTop50ByProdutoIdAndEstadoOrderByRespondidaEmDesc(produtoId, "RESPONDIDA").stream()
        .map(p -> new Publica(p.id, p.pergunta, p.resposta, p.respondidaEm)).toList();
    List<Minha> minhas = emailCliente == null ? List.of() : usuarios.findByEmail(emailCliente)
        .map(u -> perguntas.findTop20ByProdutoIdAndUsuarioIdAndEstadoOrderByIdDesc(produtoId, u.getId(), "PENDENTE").stream()
            .map(p -> new Minha(p.id, p.pergunta, p.criadaEm)).toList())
        .orElse(List.of());
    return new Vitrine(respondidas, minhas);
  }

  /** Idempotente pela chave do cliente. */
  public Long perguntar(Long produtoId, String emailCliente, String texto, String chave) {
    var u = usuarios.findByEmail(emailCliente).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", 0L));
    var existente = perguntas.findByUsuarioIdAndChave(u.getId(), chave);
    if (existente.isPresent()) return existente.get().id;
    var produto = produtos.findById(produtoId).filter(p -> p.isAtivo())
        .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", produtoId));
    String pergunta = limpar(texto, 10, 500, "Escreva a pergunta com 10 a 500 caracteres.");
    int limite = configuracoes.loja().perguntasMaxPendentes;
    if (perguntas.countByUsuarioIdAndEstado(u.getId(), "PENDENTE") >= limite)
      throw new IllegalStateException("Você já tem " + limite
          + " perguntas aguardando resposta. Assim que a loja responder, você pode enviar outras.");
    var p = new ProdutoPergunta();
    p.produtoId = produtoId; p.usuarioId = u.getId(); p.pergunta = pergunta; p.chave = chave;
    perguntas.save(p);
    for (Usuario admin : usuarios.findByRole(Usuario.Role.ADMIN))
      notificacoes.registrar(admin.getId(), "Nova pergunta sobre um produto", cortar(produto.getNome(), 300), "/admin/perguntas");
    return p.id;
  }

  /** Responder ou corrigir a resposta. O cliente é avisado só na primeira resposta. */
  public void responder(Long id, String texto, String admin) {
    var p = perguntas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pergunta", id));
    String resposta = limpar(texto, 2, 1000, "Escreva a resposta com 2 a 1000 caracteres.");
    boolean primeira = p.respondidaEm == null;
    p.resposta = resposta; p.estado = "RESPONDIDA"; p.respondidaPor = admin;
    if (primeira) p.respondidaEm = LocalDateTime.now();
    if (!primeira) return;
    var produto = produtos.findById(p.produtoId).orElse(null);
    String nome = produto == null ? "o produto" : produto.getNome();
    notificacoes.registrar(p.usuarioId, "Sua pergunta foi respondida", cortar(nome, 300), "/produto/" + p.produtoId);
    usuarios.findById(p.usuarioId).ifPresent(u -> email.enviarPerguntaRespondida(u, nome, p.produtoId, p.pergunta, resposta));
  }

  /** Spam ou ofensa: some da loja, sem avisar o autor. */
  public void ocultar(Long id, String admin) {
    var p = perguntas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pergunta", id));
    p.estado = "OCULTA"; p.respondidaPor = admin;
  }

  @Transactional(readOnly = true)
  public List<ParaAdmin> pendentes() { return comProduto(perguntas.findTop100ByEstadoOrderByCriadaEmAsc("PENDENTE")); }

  @Transactional(readOnly = true)
  public List<ParaAdmin> respondidas() { return comProduto(perguntas.findTop50ByEstadoOrderByRespondidaEmDesc("RESPONDIDA")); }

  @Transactional(readOnly = true)
  public long totalPendentes() { return perguntas.countByEstado("PENDENTE"); }

  private List<ParaAdmin> comProduto(List<ProdutoPergunta> lista) {
    Map<Long, String> nomes = produtos.findAllById(lista.stream().map(p -> p.produtoId).distinct().toList()).stream()
        .collect(Collectors.toMap(p -> p.getId(), p -> p.getNome(), (a, b) -> a));
    return lista.stream().map(p -> new ParaAdmin(p, nomes.getOrDefault(p.produtoId, "Produto #" + p.produtoId))).toList();
  }

  private static String limpar(String texto, int min, int max, String erro) {
    if (texto == null) throw new IllegalArgumentException(erro);
    String t = texto.strip();
    if (t.length() < min || t.length() > max || t.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n'))
      throw new IllegalArgumentException(erro);
    return t;
  }

  private static String cortar(String texto, int max) {
    return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
  }
}
