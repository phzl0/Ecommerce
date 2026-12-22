package com.paulo.ecommerce.service;

import com.paulo.ecommerce.config.RateLimitConfig;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Direitos do titular (LGPD, art. 18): baixar os dados e excluir a conta. A exclusão apaga o que
 * identifica a pessoa e mantém só os pedidos, com o endereço de entrega, pelo prazo legal.
 */
@Service
public class PrivacidadeService {
  /** Domínio reservado (RFC 2606): nenhum e-mail é entregue nele. */
  public static final String DOMINIO_EXCLUIDO = "@conta-excluida.invalid";

  /** Tabelas com auditoria (BaseEntity) em que o próprio cliente pode aparecer como autor. */
  private static final List<String> AUDITADAS = List.of("usuarios", "pedidos", "itens_pedido", "pagamentos", "avaliacoes",
      "passe_missoes_progresso", "passe_progresso_usuarios", "passe_recompensa_resgates", "passe_xp_historico");

  private final UsuarioRepository usuarios;
  private final PedidoRepository pedidos;
  private final PedidoDevolucaoRepository devolucoes;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoReembolsoRepository reembolsos;
  private final PedidoAtendimentoRepository mensagens;
  private final EnderecoEntregaRepository enderecos;
  private final AnexoService anexos;
  @org.springframework.beans.factory.annotation.Autowired private FotoPerfilService fotoPerfil;
  private final PasswordEncoder senhas;
  private final RateLimitConfig tentativas;
  private final SessionRegistry sessoes;
  @PersistenceContext private EntityManager banco;

  public PrivacidadeService(UsuarioRepository usuarios, PedidoRepository pedidos, PedidoDevolucaoRepository devolucoes,
      PedidoReclamacaoRepository reclamacoes, PedidoReembolsoRepository reembolsos, PedidoAtendimentoRepository mensagens,
      EnderecoEntregaRepository enderecos, AnexoService anexos, PasswordEncoder senhas, RateLimitConfig tentativas,
      SessionRegistry sessoes) {
    this.usuarios = usuarios;
    this.pedidos = pedidos;
    this.devolucoes = devolucoes;
    this.reclamacoes = reclamacoes;
    this.reembolsos = reembolsos;
    this.mensagens = mensagens;
    this.enderecos = enderecos;
    this.anexos = anexos;
    this.senhas = senhas;
    this.tentativas = tentativas;
    this.sessoes = sessoes;
  }

  // ── Baixar meus dados ───────────────────────────────

  @Transactional(readOnly = true)
  public Map<String, Object> exportar(String email) {
    var u = usuarios.findByEmail(email).orElseThrow();
    var dados = new LinkedHashMap<String, Object>();
    dados.put("geradoEm", LocalDateTime.now());
    dados.put("cadastro", mapa("nome", u.getNome(), "email", u.getEmail(), "cpf", u.getCpf(), "criadoEm", u.getCriadoEm(),
        "emailConfirmadoEm", u.getEmailConfirmadoEm(), "maioridadeDeclaradaEm", u.getMaioridadeDeclaradaEm(),
        "termosVersao", u.getTermosVersao(), "termosAceitosEm", u.getTermosAceitosEm(),
        "avisoDeDescontoDesde", u.getAvisoDescontoEm()));
    dados.put("perfilDeJogador", mapa("nomeExibicao", u.getNomeExibicao(), "publico", u.isPerfilPublico(),
        "moldura", u.getMoldura(), "codigo", u.getPerfilCodigo()));
    dados.put("enderecos", enderecos.findByUsuarioIdOrderByPrincipalDescIdDesc(u.getId()).stream().map(e ->
        mapa("apelido", e.apelido, "cep", e.cep, "endereco", e.endereco, "numero", e.numero, "complemento", e.complemento,
            "bairro", e.bairro, "cidade", e.cidade, "estado", e.estado, "principal", e.principal)).toList());
    dados.put("pedidos", pedidos.findByUsuarioIdOrderByDataPedidoDesc(u.getId()).stream().map(this::pedido).toList());
    dados.put("favoritos", consulta("select p.nome, f.criadoEm from Favorito f, Produto p where p.id = f.produtoId and f.usuarioId = :u order by f.id", u, "produto", "criadoEm"));
    dados.put("carrinho", consulta("select p.nome, s.quantidade, s.salvo from SacolaItem s, Produto p where p.id = s.produtoId and s.usuarioId = :u order by s.id", u, "produto", "quantidade", "salvoParaDepois"));
    dados.put("avisosDeEstoque", consulta("select p.nome, a.criadoEm from AvisoEstoque a, Produto p where p.id = a.produtoId and a.usuarioId = :u order by a.id", u, "produto", "criadoEm"));
    dados.put("avaliacoes", consulta("select a.produto.nome, a.nota, a.comentario, a.criadoEm from Avaliacao a where a.usuario.id = :u order by a.id", u, "produto", "nota", "comentario", "criadoEm"));
    dados.put("opinioesDeEventos", consulta("select e.titulo, o.curtiu, o.nota, o.comentario, o.atualizadoEm from EventoOpiniao o, EventoSemanal e where e.id = o.eventoId and o.usuarioId = :u order by o.id", u, "evento", "curtiu", "nota", "comentario", "atualizadoEm"));
    dados.put("avaliacoesMarcadasComoUteis", consulta("select a.produto.nome, v.criadoEm from AvaliacaoVoto v, Avaliacao a where a.id = v.avaliacaoId and v.usuarioId = :u order by v.id", u, "produto", "criadoEm"));
    dados.put("perguntas", consulta("select p.nome, q.pergunta, q.resposta, q.criadaEm from ProdutoPergunta q, Produto p where p.id = q.produtoId and q.usuarioId = :u order by q.id", u, "produto", "pergunta", "resposta", "criadaEm"));
    dados.put("historicoXp", consulta("select h.temporada.nome, h.descricao, h.xpGanho, h.xpEstornado, h.criadoEm from PasseXpHistorico h where h.usuario.id = :u order by h.id", u, "temporada", "descricao", "xp", "xpEstornado", "criadoEm"));
    dados.put("recompensas", consulta("select b.titulo, b.origem from BauItem b where b.usuarioId = :u order by b.id", u, "titulo", "origem"));
    dados.put("notificacoes", consulta("select n.titulo, n.mensagem, n.detalhe, n.criadoEm from Notificacao n where n.usuarioId = :u order by n.id", u, "titulo", "mensagem", "textoCompleto", "criadoEm"));
    return dados;
  }

  private Map<String, Object> pedido(Pedido p) {
    var m = mapa("numero", p.getNumero(), "data", p.getDataPedido(), "status", p.getStatus(), "subtotal", p.getSubtotal(),
        "desconto", p.getDesconto(), "frete", p.getFrete(), "total", p.getTotal(), "reembolsado", p.getValorReembolsado(),
        "destinatario", p.getNomeDestinatario(), "telefone", p.getTelefoneContato(), "endereco", p.getEnderecoEntrega(),
        "complemento", p.getComplementoEntrega(), "cidade", p.getCidadeEntrega(), "estado", p.getEstadoEntrega(),
        "cep", p.getCepEntrega(), "observacoes", p.getObservacoes());
    m.put("itens", p.getItens().stream().map(i -> mapa("produto", i.getNomeSnapshot(), "quantidade", i.getQuantidade(),
        "precoUnitario", i.getPrecoUnitario())).toList());
    m.put("atendimento", mensagens.findTop100ByPedidoIdAndPublicoTrueOrderByIdDesc(p.getId()).stream()
        .map(a -> mapa("de", a.cliente ? "Você" : "Loja", "mensagem", a.mensagem, "em", a.criadoEm)).toList());
    return m;
  }

  private List<Map<String, Object>> consulta(String jpql, Usuario u, String... campos) {
    return banco.createQuery(jpql, Object[].class).setParameter("u", u.getId()).getResultList().stream().map(linha -> {
      var m = new LinkedHashMap<String, Object>();
      for (int i = 0; i < campos.length; i++) m.put(campos[i], linha[i]);
      return (Map<String, Object>) m;
    }).toList();
  }

  private static Map<String, Object> mapa(Object... pares) {
    var m = new LinkedHashMap<String, Object>();
    for (int i = 0; i < pares.length; i += 2) m.put((String) pares[i], pares[i + 1]);
    return m;
  }

  // ── Excluir minha conta ─────────────────────────────

  /** O que precisa terminar antes da exclusão; vazio = pode excluir. */
  @Transactional(readOnly = true)
  public List<String> pendencias(String email) {
    return pendencias(usuarios.findByEmail(email).orElseThrow());
  }

  private List<String> pendencias(Usuario u) {
    var lista = new ArrayList<String>();
    for (var p : pedidos.findByUsuarioIdOrderByDataPedidoDesc(u.getId())) {
      boolean fisico = p.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
      if (p.getStatus() == Pedido.Status.PENDENTE) lista.add("Pedido " + p.getNumero() + " aguarda pagamento: pague ou cancele.");
      else if (fisico && Set.of(Pedido.Status.CONFIRMADO, Pedido.Status.ENVIADO).contains(p.getStatus()))
        lista.add("Pedido " + p.getNumero() + " ainda não foi entregue.");
      if (devolucoes.findByPedidoIdOrderByIdDesc(p.getId()).stream().anyMatch(d -> !Set.of("CONCLUIDA", "RECUSADA").contains(d.estado)))
        lista.add("Pedido " + p.getNumero() + " tem uma troca ou devolução em andamento.");
      if (reclamacoes.findFirstByPedidoIdAndEstado(p.getId(), "ABERTA").isPresent())
        lista.add("Pedido " + p.getNumero() + " tem uma reclamação aberta.");
      if (reembolsos.findByPedidoIdOrderByIdDesc(p.getId()).stream().anyMatch(r -> "PENDENTE".equals(r.estado)))
        lista.add("Pedido " + p.getNumero() + " tem um reembolso em análise.");
    }
    return lista;
  }

  @Transactional
  public void excluir(String email, String senha) {
    var u = usuarios.findLockedByEmail(email).orElseThrow();
    if (u.getRole() != Usuario.Role.CLIENTE)
      throw new IllegalArgumentException("Contas administrativas não são excluídas por aqui.");
    String limite = "excluir-conta:" + u.getId();
    if (tentativas.isBlockeado(limite))
      throw new IllegalArgumentException("Muitas tentativas com a senha incorreta. Aguarde 15 minutos.");
    if (senha == null || !senhas.matches(senha, u.getSenha())) {
      tentativas.registrarTentativaFalha(limite);
      throw new IllegalArgumentException("Senha incorreta.");
    }
    tentativas.resetar(limite);
    var pendencias = pendencias(u);
    if (!pendencias.isEmpty())
      throw new IllegalArgumentException("Antes de excluir a conta: " + String.join(" ", pendencias));

    Long id = u.getId();
    anexos.apagarDoUsuario(id);
    fotoPerfil.apagarDoUsuario(u);
    // Opiniões de eventos: comentário público sai junto com a conta (antes, as curtidas recebidas e dadas).
    banco.createQuery("delete from EventoOpiniaoCurtida c where c.opiniaoId in (select o.id from EventoOpiniao o where o.usuarioId = :u)")
        .setParameter("u", id).executeUpdate();
    for (String entidade : List.of("EventoOpiniaoCurtida", "EventoOpiniao", "Favorito", "SacolaItem", "AvaliacaoVoto", "AvisoEstoque", "EnderecoEntrega", "Notificacao", "ConfirmacaoEmail", "RecuperacaoSenha", "ContaEvento", "EmailTroca", "EmailPreferencia"))
      banco.createQuery("delete from " + entidade + " x where x.usuarioId = :u").setParameter("u", id).executeUpdate();
    String substituto = "excluida-" + id + DOMINIO_EXCLUIDO;
    u.anonimizar(substituto, senhas.encode(UUID.randomUUID().toString()));
    usuarios.saveAndFlush(u);
    for (String tabela : AUDITADAS)
      for (String coluna : List.of("criado_por", "atualizado_por")) trocarAutor(tabela, coluna, email, substituto);
    trocarAutor("pedido_atendimentos", "autor", email, "Cliente");
    trocarAutor("estoque_movimentos", "autor", email, "Cliente");
    trocarAutor("pedido_reembolsos", "solicitado_por", email, "Cliente");
    encerrarSessoes(email);
  }

  /** Troca de e-mail confirmada (etapa D2): os registros de autoria passam para o e-mail novo, para a exclusão futura achá-los. */
  @Transactional
  public void autoriaParaNovoEmail(String antigo, String novo) {
    for (String tabela : AUDITADAS)
      for (String coluna : List.of("criado_por", "atualizado_por")) trocarAutor(tabela, coluna, antigo, novo);
    trocarAutor("pedido_atendimentos", "autor", antigo, novo);
    trocarAutor("estoque_movimentos", "autor", antigo, novo);
    trocarAutor("pedido_reembolsos", "solicitado_por", antigo, novo);
  }

  private void trocarAutor(String tabela, String coluna, String de, String para) {
    banco.createNativeQuery("update " + tabela + " set " + coluna + " = :para where " + coluna + " = :de")
        .setParameter("para", para).setParameter("de", de).executeUpdate();
  }

  private void encerrarSessoes(String email) {
    sessoes.getAllPrincipals().stream()
        .filter(p -> p instanceof UserDetails d && d.getUsername().equalsIgnoreCase(email))
        .flatMap(p -> sessoes.getAllSessions(p, false).stream())
        .forEach(s -> s.expireNow());
  }
}
