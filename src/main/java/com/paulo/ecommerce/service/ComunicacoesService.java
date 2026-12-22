package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EmailPreferencia;
import com.paulo.ecommerce.repository.EmailPreferenciaRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.email.EmailTipo;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comunicações da conta (etapa D3): o cliente escolhe os e-mails não essenciais. Segurança, pedidos, pagamento,
 * trocas, reembolsos e atendimento continuam sempre ligados; o Correio da conta recebe tudo de qualquer forma.
 */
@Service
public class ComunicacoesService {
  public record Opcao(String chave, String nome, String descricao, boolean ligado, boolean fixo) {}

  /** Grupos que o cliente pode desligar (chave → tipos de e-mail). O de favoritos usa a escolha que já existia. */
  static final Map<String, List<EmailTipo>> GRUPOS = Map.of(
      "avaliacoes", List.of(EmailTipo.LEMBRETE_AVALIACAO, EmailTipo.AVALIACAO_DIGITAL),
      "perguntas", List.of(EmailTipo.PERGUNTA_RESPONDIDA));
  static final String FAVORITOS = "favoritos";
  private static final Set<String> OPCIONAIS = new HashSet<>();
  static {
    GRUPOS.values().forEach(tipos -> tipos.forEach(t -> OPCIONAIS.add(t.getChave())));
  }

  private final EmailPreferenciaRepository preferencias;
  private final UsuarioRepository usuarios;
  private final AvisoProdutoService avisos;

  public ComunicacoesService(EmailPreferenciaRepository preferencias, UsuarioRepository usuarios, AvisoProdutoService avisos) {
    this.preferencias = preferencias;
    this.usuarios = usuarios;
    this.avisos = avisos;
  }

  /** Chamado pelo envio de e-mail: o cliente desligou este tipo? */
  @Transactional(readOnly = true)
  public boolean desligado(EmailTipo tipo, String para) {
    return tipo != null && para != null && OPCIONAIS.contains(tipo.getChave()) && preferencias.desligado(para, tipo.getChave());
  }

  @Transactional(readOnly = true)
  public List<Opcao> opcoes(String conta) {
    var usuario = usuarios.findByEmail(conta).orElseThrow();
    Set<String> fora = new HashSet<>();
    preferencias.findByUsuarioId(usuario.getId()).forEach(p -> fora.add(p.tipo));
    boolean avaliacoes = GRUPOS.get("avaliacoes").stream().noneMatch(t -> fora.contains(t.getChave()));
    boolean perguntas = GRUPOS.get("perguntas").stream().noneMatch(t -> fora.contains(t.getChave()));
    return List.of(
        new Opcao("seguranca", "Segurança da conta", "Códigos de acesso, senha alterada, troca de e-mail e acessos novos.", true, true),
        new Opcao("pedidos", "Pedidos e pagamentos", "Pedido recebido, pagamento, envio, entrega, cancelamento, trocas, devoluções e reembolsos.", true, true),
        new Opcao("atendimento", "Atendimento", "Respostas da loja sobre os seus pedidos e reclamações.", true, true),
        new Opcao("avaliacoes", "Pedidos de avaliação", "Um lembrete para avaliar o que você comprou, alguns dias depois da entrega.", avaliacoes, false),
        new Opcao("perguntas", "Respostas às suas perguntas", "Quando a loja responde uma pergunta que você fez sobre um produto.", perguntas, false),
        new Opcao(FAVORITOS, "Favoritos com desconto", "Quando um produto dos seus favoritos fica mais barato no Pix.", avisos.querDesconto(conta), false));
  }

  @Transactional
  public List<Opcao> definir(String conta, String chave, boolean ligado) {
    var usuario = usuarios.findLockedByEmail(conta).orElseThrow();
    if (FAVORITOS.equals(chave)) {
      avisos.definirDesconto(conta, ligado);
    } else {
      var tipos = GRUPOS.get(chave);
      if (tipos == null) throw new IllegalArgumentException("Este e-mail não pode ser desligado.");
      var nomes = tipos.stream().map(EmailTipo::getChave).toList();
      preferencias.ligar(usuario.getId(), nomes);
      if (!ligado)
        for (String nome : nomes) {
          var p = new EmailPreferencia();
          p.usuarioId = usuario.getId();
          p.tipo = nome;
          preferencias.save(p);
        }
    }
    return opcoes(conta);
  }
}
