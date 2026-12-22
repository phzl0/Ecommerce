package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PedidoExpedicaoRepository;
import com.paulo.ecommerce.service.email.EmailEnvio;
import com.paulo.ecommerce.service.email.EmailMensagem;
import com.paulo.ecommerce.service.email.EmailTipo;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * E-mails da LEVEL COMMERCE. O conteúdo é montado na hora, na thread de quem chama (com o pedido
 * ainda consistente e o Thymeleaf escapando tudo), e a entrega só acontece depois do commit.
 * Links apontam sempre para o domínio da loja; todo e-mail leva o aviso de segurança.
 */
@Service
public class EmailService {
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
  private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  public record Linha(String nome, int quantidade, String valor) {}

  public record Etapa(String nome, boolean feita, boolean atual) {}

  @Autowired private ITemplateEngine templates;
  @Autowired private EmailEnvio envio;
  @Autowired(required = false) private PedidoExpedicaoRepository expedicoes;
  @Autowired(required = false) private ConfiguracaoService configuracoes;
  @Autowired(required = false) @org.springframework.context.annotation.Lazy private ComunicacoesService comunicacoes;
  @Autowired(required = false) private com.paulo.ecommerce.service.email.GanhosEmail ganhos;
  @Autowired(required = false) private com.paulo.ecommerce.repository.PedidoRepository pedidos;
  @Autowired(required = false) private org.springframework.transaction.PlatformTransactionManager transacoes;

  @Value("${app.url:http://localhost:8080}")
  private String appUrl;

  @Value("${app.empresa.razao-social:}")
  private String razaoSocial;

  @Value("${app.empresa.cnpj:}")
  private String cnpj;

  @Value("${app.empresa.email:}")
  private String emailAtendimento;

  // ── Conta ──────────────────────────────────────────────

  public void enviarBoasVindas(Usuario usuario) {
    despachar(boasVindas(usuario));
  }

  EmailMensagem boasVindas(Usuario usuario) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Sua conta LEVEL está pronta",
        "Conta criada. Veja como acompanhar pedidos e ganhar XP.", "boas-vindas");
    m.put("botaoTexto", "Ir para a loja");
    m.put("botaoUrl", appUrl + "/");
    return render(m, "Sua conta LEVEL está pronta",
        "Sua conta foi criada. Seus pedidos, rastreios e produtos digitais ficam em Minha conta.");
  }

  public void enviarConfirmacaoEmail(Usuario usuario, String token) {
    despachar(confirmacaoEmail(usuario, token));
  }

  EmailMensagem confirmacaoEmail(Usuario usuario, String token) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Confirme seu e-mail",
        "Um clique para garantir que os avisos dos seus pedidos cheguem até você.", "confirme-email");
    m.put("botaoTexto", "Confirmar meu e-mail");
    m.put("botaoUrl", appUrl + "/confirmar-email#token=" + token);
    return render(m, "Confirme seu e-mail na LEVEL",
        "Confirme que este e-mail é seu para receber os avisos dos seus pedidos. O link vale por 48 horas."
            + " Se você não criou uma conta na LEVEL, ignore este e-mail.");
  }

  public void enviarRecuperacaoSenha(String destinatario, String token) {
    despachar(recuperacaoSenha(destinatario, token));
  }

  EmailMensagem recuperacaoSenha(String destinatario, String token) {
    var m = base(destinatario, null, "Redefina sua senha",
        "Link válido por 15 minutos. Se não foi você, ignore este e-mail.", "recuperacao-senha");
    m.put("botaoTexto", "Criar nova senha");
    m.put("botaoUrl", appUrl + "/redefinir-senha#token=" + token);
    return render(m, "Redefina sua senha",
        "Recebemos um pedido para redefinir a senha da sua conta. O link vale por 15 minutos e só funciona"
            + " uma vez. Se não foi você, ignore este e-mail: sua senha continua a mesma.");
  }

  public void enviarSenhaAlterada(Usuario usuario) {
    despachar(senhaAlterada(usuario));
  }

  EmailMensagem senhaAlterada(Usuario usuario) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Sua senha foi alterada",
        "Se não foi você, fale com a gente agora.", "senha-alterada");
    m.put("quando", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")));
    m.put("botaoTexto", "Entrar na minha conta");
    m.put("botaoUrl", appUrl + "/login");
    return render(m, "Sua senha foi alterada",
        "A senha da sua conta foi alterada em " + m.get("quando") + " e as outras sessões foram encerradas."
            + " Se não foi você, redefina a senha pelo site e fale com o atendimento.");
  }

  /** Link que conclui a troca de e-mail, enviado ao endereço novo (etapa D2). */
  public void enviarConfirmacaoTrocaEmail(Usuario usuario, String novoEmail, String token, int minutos) {
    var m = base(novoEmail, usuario.getNome(), "Confirme seu novo e-mail", "O link vale por " + minutos + " minutos.", "email-troca-confirmar");
    m.put("minutos", minutos);
    m.put("botaoTexto", "Confirmar novo e-mail");
    m.put("botaoUrl", appUrl + "/confirmar-troca-email#token=" + token);
    despachar(render(m, "Confirme seu novo e-mail",
        "Pediram para este passar a ser o e-mail da sua conta na LEVEL. Para concluir, abra o link em até " + minutos
            + " minutos. Se não foi você, ignore este e-mail: nada muda."));
  }

  /** Aviso ao endereço antigo: troca pedida ({@code concluida} falso) ou feita. */
  public void enviarAvisoTrocaEmail(Usuario usuario, String antigo, String novoEmail, boolean concluida) {
    String titulo = concluida ? "O e-mail da sua conta foi alterado" : "Pediram a troca do e-mail da sua conta";
    var m = base(antigo, usuario.getNome(), titulo, "Para " + mascarar(novoEmail) + ".", "email-troca-aviso");
    m.put("novoMascarado", mascarar(novoEmail));
    m.put("concluida", concluida);
    m.put("quando", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")));
    despachar(render(m, titulo, (concluida
        ? "O e-mail da sua conta foi trocado para " + m.get("novoMascarado") + " em " + m.get("quando") + ". As sessões abertas foram encerradas."
        : "Pediram para trocar o e-mail da sua conta para " + m.get("novoMascarado") + ". A troca só acontece se o link enviado ao endereço novo for aberto.")
        + " Se não foi você, troque a senha agora e fale com o atendimento."));
  }

  /** Código de 6 dígitos do aparelho novo (etapa D2). O assunto traz o código, como no do painel. */
  public void enviarCodigoAcesso(Usuario usuario, String codigo, String aparelho, int minutos) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Seu código de acesso", "Código válido por " + minutos + " minutos.", "conta-codigo");
    m.put("codigo", codigo);
    m.put("minutos", minutos);
    m.put("aparelho", aparelho);
    m.put("quando", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")));
    despachar(render(m, "Código de acesso: " + codigo,
        "Use o código " + codigo + " para terminar de entrar na sua conta pelo " + aparelho + ". Ele vale por " + minutos
            + " minutos. Se não foi você, alguém sabe a sua senha: troque-a agora em \"Esqueci minha senha\"."
            + " Nunca passe este código para ninguém, nem para quem diz ser da loja."));
  }

  public void enviarNovoAcesso(Usuario usuario, String aparelho, String ip, LocalDateTime quando) {
    despachar(novoAcesso(usuario, aparelho, ip, quando));
  }

  EmailMensagem novoAcesso(Usuario usuario, String aparelho, String ip, LocalDateTime quando) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Novo acesso à sua conta",
        "Foi você? Se não foi, troque a senha agora.", "novo-acesso");
    m.put("quando", quando.format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")));
    m.put("aparelho", aparelho);
    m.put("ip", ip);
    m.put("botaoTexto", "Ver aparelhos conectados");
    m.put("botaoUrl", appUrl + "/perfil?aba=seguranca");
    return render(m, "Novo acesso à sua conta",
        "Sua conta foi acessada em " + m.get("quando") + " por " + aparelho + (ip == null ? "" : " (rede " + ip + ")") + "."
            + " Se foi você, não precisa fazer nada. Se não foi, troque a senha e encerre as outras sessões em Meu perfil → Segurança.");
  }

  // ── Pós-venda ───────────────────────────────────────

  /** {@code assunto}: do que trata a resposta, ex.: "Resposta à sua reclamação". */
  public void enviarRespostaAtendimento(Pedido pedido, String assunto, String mensagem) {
    despachar(respostaAtendimento(pedido, assunto, mensagem));
  }

  EmailMensagem respostaAtendimento(Pedido pedido, String assunto, String mensagem) {
    var m = basePedido(pedido, assunto, "A loja respondeu sobre o pedido " + pedido.getNumero() + ".", "atendimento-resposta");
    m.put("mensagem", mensagem);
    m.put("botaoTexto", "Ver conversa");
    return render(m, assunto + " · pedido " + pedido.getNumero(), mensagem);
  }

  public void enviarDevolucao(Pedido pedido, com.paulo.ecommerce.model.PedidoDevolucao d) {
    despachar(devolucao(pedido, d));
  }

  EmailMensagem devolucao(Pedido pedido, com.paulo.ecommerce.model.PedidoDevolucao d) {
    boolean troca = "TROCA".equals(d.tipo);
    String oque = troca ? "troca" : "devolução";
    String titulo, texto;
    switch (d.estado) {
      case "AUTORIZADA" -> {
        titulo = d.codigoPostagem == null ? "Sua " + oque + " foi aprovada" : "Código de postagem da sua " + oque;
        texto = d.codigoPostagem == null ? "Aguarde as instruções de postagem antes de enviar o produto."
            : "Embale o produto e leve a uma agência com o código abaixo. Você não paga o frete.";
      }
      case "RECUSADA" -> { titulo = "Sua " + oque + " não foi aprovada"; texto = "Veja o motivo abaixo. Se não concordar, responda pelo atendimento do pedido."; }
      case "RECEBIDA" -> { titulo = "Recebemos o produto"; texto = troca ? "Conferimos o produto e vamos preparar a troca." : "Conferimos o produto e vamos seguir com o reembolso."; }
      case "CONCLUIDA" -> { titulo = "Sua " + oque + " foi concluída"; texto = "Os detalhes ficam no pedido."; }
      default -> { titulo = "Recebemos seu pedido de " + oque; texto = "Vamos analisar e responder por aqui. Aguarde a aprovação antes de enviar o produto."; }
    }
    var m = basePedido(pedido, titulo, texto, "devolucao-atualizada");
    m.put("texto", texto);
    m.put("resposta", d.resposta);
    boolean postar = "AUTORIZADA".equals(d.estado) && d.codigoPostagem != null;
    m.put("codigoPostagem", postar ? d.codigoPostagem : null);
    m.put("postarAte", postar && d.postarAte != null ? d.postarAte.format(DATA) : null);
    m.put("botaoTexto", "Acompanhar " + oque);
    return render(m, titulo + " · pedido " + pedido.getNumero(), texto
        + (postar ? " Código de postagem: " + d.codigoPostagem + ", até " + m.get("postarAte") + "." : "")
        + (d.resposta == null ? "" : "\n\nResposta da loja: " + d.resposta));
  }

  public enum Reembolso { ANALISE, APROVADO, CONFIRMADO, RECUSADO }

  public void enviarReembolso(Pedido pedido, BigDecimal valor, Reembolso etapa) {
    despachar(reembolso(pedido, valor, etapa));
  }

  EmailMensagem reembolso(Pedido pedido, BigDecimal valor, Reembolso etapa) {
    String titulo = switch (etapa) {
      case ANALISE -> "Seu reembolso está em análise";
      case APROVADO -> "Seu reembolso foi aprovado";
      case CONFIRMADO -> "Reembolso confirmado";
      case RECUSADO -> "Seu reembolso não foi aprovado";
    };
    String texto = switch (etapa) {
      case ANALISE -> "Avisamos por e-mail assim que houver uma decisão.";
      case APROVADO, CONFIRMADO -> "O valor volta para a mesma forma de pagamento usada na compra. No Pix, para a conta de origem;"
          + " no cartão, na fatura, conforme o banco emissor.";
      case RECUSADO -> "Veja a resposta no atendimento do pedido. Se não concordar, responda por lá.";
    };
    var m = basePedido(pedido, titulo, "Pedido " + pedido.getNumero() + ": " + moeda(valor) + ".", "reembolso-atualizado");
    m.put("valorReembolso", moeda(valor));
    m.put("texto", texto);
    m.put("botaoTexto", "Acompanhar reembolso");
    return render(m, titulo + " · pedido " + pedido.getNumero(), "Valor: " + moeda(valor) + ". " + texto);
  }

  // ── Perguntas sobre produtos ─────────────────────────

  public void enviarPerguntaRespondida(Usuario usuario, String produto, Long produtoId, String pergunta, String resposta) {
    despachar(perguntaRespondida(usuario, produto, produtoId, pergunta, resposta));
  }

  EmailMensagem perguntaRespondida(Usuario usuario, String produto, Long produtoId, String pergunta, String resposta) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Sua pergunta foi respondida",
        "A loja respondeu sua pergunta sobre " + produto + ".", "pergunta-respondida");
    m.put("produto", produto);
    m.put("pergunta", pergunta);
    m.put("resposta", resposta);
    m.put("botaoTexto", "Ver produto");
    m.put("botaoUrl", appUrl + "/produto/" + produtoId);
    return render(m, "Sua pergunta sobre " + produto + " foi respondida",
        "Você perguntou: " + pergunta + "\n\nResposta da loja: " + resposta);
  }

  // ── Avisos de produto ───────────────────────────────

  public void enviarAvisoEstoque(Usuario usuario, String produto, Long produtoId) {
    var m = base(usuario.getEmail(), usuario.getNome(), "Voltou ao estoque", produto + " já pode ser comprado.", "aviso-estoque");
    m.put("produto", produto);
    m.put("botaoTexto", "Ver produto");
    m.put("botaoUrl", appUrl + "/produto/" + produtoId);
    despachar(render(m, produto + " voltou ao estoque",
        produto + " está disponível de novo. O estoque pode acabar: este aviso não reserva o produto."));
  }

  public void enviarFavoritoComDesconto(Usuario usuario, List<AvisoProdutoService.Oferta> ofertas) {
    var linhas = ofertas.stream().limit(10).map(o -> new Linha(o.nome(), 1, moeda(o.preco()))).toList();
    var m = base(usuario.getEmail(), usuario.getNome(), "Favorito com desconto no Pix",
        "Um produto que você guardou está mais barato no Pix.", "favorito-desconto");
    m.put("ofertas", linhas);
    m.put("produto", linhas.get(0).nome());
    m.put("botaoTexto", "Ver meus favoritos");
    m.put("botaoUrl", appUrl + "/conta/favoritos");
    despachar(render(m, linhas.size() == 1 ? linhas.get(0).nome() + " está com desconto no Pix" : "Seus favoritos estão com desconto no Pix",
        String.join("\n", linhas.stream().map(l -> l.nome() + ": " + l.valor() + " no Pix").toList())
            + "\n\nVocê pediu para receber este aviso. Para parar, desmarque a opção em Minha conta, Favoritos."));
  }

  // ── Avaliação ───────────────────────────────────────

  /** Lembrete após a entrega (físico) ou pedido de avaliação de pedido só digital. */
  public void enviarPedidoAvaliacao(Pedido pedido, List<String> produtos, boolean digital) {
    despachar(pedidoAvaliacao(pedido, produtos, digital));
  }

  EmailMensagem pedidoAvaliacao(Pedido pedido, List<String> produtos, boolean digital) {
    String numero = pedido.getNumero();
    var m = basePedido(pedido, digital ? "O que achou da sua compra?" : "Já deu para testar?",
        "Sua avaliação ajuda outros clientes a escolher.", digital ? "avaliacao-digital" : "avaliacao-lembrete");
    m.put("produtosAvaliar", produtos);
    m.put("produto", produtos.isEmpty() ? null : produtos.get(0));
    m.put("botaoTexto", "Avaliar minha compra");
    m.put("botaoUrl", appUrl + "/pedidos/" + pedido.getId() + "?avaliar=1");
    return render(m, "Como foi o pedido " + numero + "? Conte para a gente",
        (digital ? "Seus produtos digitais do pedido " + numero + " já estão com você há alguns dias."
            : "Faz alguns dias que o pedido " + numero + " chegou.")
            + " Falta avaliar: " + String.join(", ", produtos) + ". Dê uma nota de 1 a 5 e, se quiser, um comentário.");
  }

  // ── Alertas para a loja (vão para o e-mail de atendimento) ─────

  /** Alerta operacional para a própria loja; sem e-mail de atendimento válido, não envia. */
  public void enviarAlertaLoja(String titulo, String mensagem, String botaoTexto, String caminho) {
    var m = alertaLoja(titulo, mensagem, botaoTexto, caminho);
    if (m != null) despachar(m);
  }

  EmailMensagem alertaLoja(String titulo, String mensagem, String botaoTexto, String caminho) {
    String destino = configuracoes == null ? null : configuracoes.loja().emailAlertas;
    if (!emailValido(destino)) destino = emailAtendimento;
    if (!emailValido(destino)) return null;
    var m = base(destino, "equipe LEVEL", titulo, mensagem, "alerta-loja");
    m.put("mensagem", mensagem);
    m.put("botaoTexto", botaoTexto);
    m.put("botaoUrl", appUrl + caminho);
    return render(m, "[Alerta da loja] " + titulo, mensagem);
  }

  // ── Pedidos ────────────────────────────────────────────

  public void enviarConfirmacaoPedido(Pedido pedido) {
    despachar(pedidoRecebido(pedido));
  }

  EmailMensagem pedidoRecebido(Pedido pedido) {
    var m = basePedido(pedido, "Recebemos seu pedido " + pedido.getNumero(),
        "Falta só o pagamento. A reserva dos itens vale por 24 horas.", "pedido-recebido");
    m.put("botaoTexto", "Ver pedido e pagar");
    return render(m, "Recebemos seu pedido " + pedido.getNumero() + " — aguardando pagamento",
        "Recebemos seu pedido " + pedido.getNumero() + " (total " + moeda(pedido.getTotal()) + ")."
            + " Pague em até 24 horas pelo site: depois disso a reserva dos itens expira.");
  }

  public void enviarCancelamentoSolicitado(Pedido pedido) {
    despachar(cancelamentoSolicitado(pedido));
  }

  EmailMensagem cancelamentoSolicitado(Pedido pedido) {
    var m = basePedido(pedido, "Cancelamento solicitado",
        "Seu pedido não será enviado. O reembolso está em análise.", "pedido-cancelamento-solicitado");
    var saldo = pedido.getTotal().subtract(pedido.getValorReembolsado());
    m.put("valorReembolso", moeda(saldo));
    m.put("previsao", null);
    m.put("botaoTexto", "Acompanhar reembolso");
    return render(m, "Cancelamento do pedido " + pedido.getNumero() + " solicitado",
        "Recebemos o pedido de cancelamento do pedido " + pedido.getNumero() + ". Ele não será enviado."
            + " O reembolso de " + moeda(saldo) + " volta para a mesma forma de pagamento usada na compra;"
            + " acompanhe pelo detalhe do pedido.");
  }

  public void enviarAtualizacaoStatus(Pedido pedido) {
    if (pedido.getStatus() == Pedido.Status.PENDENTE) return;
    // Pagamento aprovado: o XP e os pontos VIP entram depois desta chamada. O e-mail é montado depois do commit,
    // numa transação só de leitura e separada (relendo o pedido), para mostrar os ganhos gravados; uma falha
    // aqui nunca desfaz o pagamento.
    if (pedido.getStatus() == Pedido.Status.CONFIRMADO && pedido.getId() != null && pedidos != null && transacoes != null
        && TransactionSynchronizationManager.isSynchronizationActive()) {
      Long id = pedido.getId();
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          var leitura = new org.springframework.transaction.support.TransactionTemplate(transacoes);
          leitura.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
          leitura.setReadOnly(true);
          try {
            enviarJa(leitura.execute(status -> pedidos.findById(id).map(p -> atualizacaoStatus(p)).orElse(null)));
          } catch (RuntimeException falha) {
            org.slf4j.LoggerFactory.getLogger(EmailService.class).warn("Falha ao montar o e-mail do pedido {}", id, falha);
          }
        }
      });
      return;
    }
    despachar(atualizacaoStatus(pedido));
  }

  EmailMensagem atualizacaoStatus(Pedido pedido) {
    boolean fisico = temFisico(pedido);
    boolean digital = pedido.getItens() != null
        && pedido.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.DIGITAL);
    String numero = pedido.getNumero();
    String titulo, preheader, texto;
    Map<String, Object> m;
    switch (pedido.getStatus()) {
      case CONFIRMADO -> {
        titulo = "Pagamento aprovado";
        preheader = digital && !fisico ? "Seus produtos digitais já estão na sua conta."
            : "Agora vamos separar e enviar seu pedido.";
        m = basePedido(pedido, titulo, preheader, "pedido-confirmado");
        m.put("ganhos", ganhos == null ? null : ganhos.doPedido(pedido));
        texto = "O pagamento do pedido " + numero + " foi aprovado."
            + (digital ? " Os produtos digitais já estão em Minha conta > Produtos digitais." : "")
            + (fisico ? " Vamos separar e enviar; você recebe o código de rastreio por e-mail." : "");
      }
      case ENVIADO -> {
        titulo = "Seu pedido está a caminho";
        preheader = "Pedido " + numero + " enviado. Acompanhe a entrega pelo site.";
        m = basePedido(pedido, titulo, preheader, "pedido-enviado");
        var envio = expedicoes == null ? null : expedicoes.findById(pedido.getId()).orElse(null);
        m.put("transportadora", envio == null ? null : envio.transportadora);
        m.put("codigoRastreio", envio == null ? null : envio.codigo);
        m.put("botaoTexto", "Acompanhar entrega");
        texto = "O pedido " + numero + " foi enviado"
            + (envio != null && envio.transportadora != null
                ? " por " + envio.transportadora + " (código " + envio.codigo + ")" : "")
            + ". Quando chegar, confirme o recebimento em Meus pedidos.";
      }
      case ENTREGUE -> {
        titulo = "Pedido entregue";
        preheader = "Algo errado? Você tem 7 dias para devolver por arrependimento.";
        m = basePedido(pedido, titulo, preheader, "pedido-entregue");
        var envio = expedicoes == null ? null : expedicoes.findById(pedido.getId()).orElse(null);
        LocalDateTime entregue = envio == null || envio.entregueEm == null ? LocalDateTime.now() : envio.entregueEm;
        m.put("devolucaoAte", entregue.plusDays(PosVendaService.DIAS_ARREPENDIMENTO).format(DATA));
        m.put("trocaAte", entregue.plusDays(PosVendaService.DIAS_GARANTIA).format(DATA));
        texto = "O pedido " + numero + " foi entregue. Devolução por arrependimento até " + m.get("devolucaoAte")
            + "; troca por defeito até " + m.get("trocaAte") + ", pelo detalhe do pedido.";
        if (AvaliacaoService.podePedirAvaliacao(pedido)) {
          m.put("pedirAvaliacao", true);
          m.put("botaoTexto", "Avaliar minha compra");
          m.put("botaoUrl", appUrl + "/pedidos/" + pedido.getId() + "?avaliar=1");
          texto += " Conte o que achou: sua avaliação ajuda outros clientes a escolher.";
        }
      }
      case CANCELADO -> {
        titulo = "Pedido cancelado";
        preheader = "O pedido " + numero + " foi cancelado.";
        m = basePedido(pedido, titulo, preheader, "pedido-cancelado");
        String devolvido = pedido.getValorReembolsado().signum() > 0 ? moeda(pedido.getValorReembolsado()) : null;
        m.put("valorReembolso", devolvido);
        texto = "O pedido " + numero + " foi cancelado e a reserva dos itens foi liberada."
            + (devolvido == null ? " Se houve pagamento aprovado, o reembolso aparece no detalhe do pedido."
                : " O reembolso de " + devolvido + " foi confirmado e volta para a mesma forma de pagamento.");
      }
      default -> throw new IllegalStateException("Status sem e-mail: " + pedido.getStatus());
    }
    return render(m, titulo + " · pedido " + numero, texto);
  }

  // ── Montagem ───────────────────────────────────────────

  private Map<String, Object> basePedido(Pedido pedido, String titulo, String preheader, String corpo) {
    var m = base(pedido.getUsuario().getEmail(), pedido.getUsuario().getNome(), titulo, preheader, corpo);
    m.put("numero", pedido.getNumero());
    List<Linha> linhas = new ArrayList<>();
    if (pedido.getItens() != null)
      for (ItemPedido i : pedido.getItens())
        linhas.add(new Linha(i.getNomeSnapshot(), i.getQuantidade(),
            moeda(i.getPrecoUnitario().multiply(BigDecimal.valueOf(i.getQuantidade())))));
    m.put("itens", linhas);
    m.put("subtotal", moeda(pedido.getSubtotal()));
    m.put("frete", pedido.getFrete() == null || pedido.getFrete().signum() == 0 ? null : moeda(pedido.getFrete()));
    m.put("desconto", pedido.getDesconto() == null || pedido.getDesconto().signum() == 0 ? null : moeda(pedido.getDesconto()));
    m.put("total", moeda(pedido.getTotal()));
    boolean fisico = temFisico(pedido);
    m.put("endereco", fisico ? pedido.getEnderecoEntrega() : null);
    boolean aCaminho = pedido.getStatus() == Pedido.Status.PENDENTE || pedido.getStatus() == Pedido.Status.CONFIRMADO
        || pedido.getStatus() == Pedido.Status.ENVIADO;
    var pago = FreteService.inicioContagem(pedido);
    m.put("previsao", fisico && aCaminho
        ? FreteService.previsao(pedido.getPrazoEntregaMin(), pedido.getPrazoEntregaMax(), pago) : null);
    m.put("etapas", etapas(pedido.getStatus(), fisico));
    m.put("botaoTexto", "Ver pedido");
    m.put("botaoUrl", appUrl + "/pedidos/" + pedido.getId());
    return m;
  }

  Map<String, Object> base(String para, String nome, String titulo, String preheader, String corpo) {
    var m = new java.util.HashMap<String, Object>();
    m.put("para", para);
    m.put("paraMascarado", mascarar(para));
    m.put("saudacao", nome == null || nome.isBlank() ? "Olá!" : "Olá, " + primeiroNome(nome) + "!");
    m.put("primeiroNome", nome == null || nome.isBlank() ? null : primeiroNome(nome));
    m.put("titulo", titulo);
    m.put("preheader", preheader);
    m.put("corpo", corpo);
    m.put("appUrl", appUrl);
    m.put("empresa", preenchido(razaoSocial) && preenchido(cnpj) ? razaoSocial + " · CNPJ " + cnpj : null);
    m.put("atendimento", emailValido(emailAtendimento) ? emailAtendimento : null);
    return m;
  }

  /** Aplica o que o admin configurou (desligado → null; assunto e texto principal trocados). */
  EmailMensagem render(Map<String, Object> modelo, String assunto, String resumo) {
    var tipo = EmailTipo.daChave((String) modelo.get("corpo"));
    if (tipo != null && configuracoes != null) {
      var cfg = configuracoes.email(tipo);
      if (!cfg.ativo()) return null;
      if (comunicacoes != null && comunicacoes.desligado(tipo, (String) modelo.get("para"))) return null; // desligado pelo cliente
      String nome = (String) modelo.get("primeiroNome"), pedido = (String) modelo.get("numero");
      String produto = (String) modelo.get("produto");
      if (cfg.assunto() != null) assunto = ConfiguracaoService.aplicar(cfg.assunto(), nome, pedido, produto);
      if (cfg.intro() != null) {
        String intro = ConfiguracaoService.aplicar(cfg.intro(), nome, pedido, produto);
        modelo.put("introPersonalizada", intro);
        resumo = intro + "\n\n" + resumo;
      }
    }
    var ctx = new Context(PT_BR);
    ctx.setVariables(modelo);
    ctx.setVariable("assunto", assunto);
    String html = templates.process("email/base", ctx);
    String link = modelo.get("botaoUrl") == null ? "" : "\n\n" + modelo.get("botaoTexto") + ": " + modelo.get("botaoUrl");
    String texto = modelo.get("saudacao") + "\n\n" + resumo + link
        + "\n\n— LEVEL COMMERCE\n\nSegurança: a LEVEL nunca pede senha, código de verificação ou pagamento"
        + " por e-mail, WhatsApp ou telefone. Na dúvida, digite o endereço da loja no navegador em vez de clicar em links.";
    return new EmailMensagem((String) modelo.get("para"), assunto, html, texto);
  }

  /** Entrega depois do commit (se houver transação); antes disso o pedido pode ainda ser desfeito. */
  /** Envia agora (já depois do commit), com os mesmos filtros de despachar. */
  private void enviarJa(EmailMensagem mensagem) {
    if (mensagem == null || mensagem.para().endsWith(PrivacidadeService.DOMINIO_EXCLUIDO)) return;
    envio.enviar(mensagem);
  }

  void despachar(EmailMensagem mensagem) {
    if (mensagem == null) return; // e-mail desligado no admin
    if (mensagem.para().endsWith(PrivacidadeService.DOMINIO_EXCLUIDO)) return; // conta excluída pelo titular
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          envio.enviar(mensagem);
        }
      });
    } else {
      envio.enviar(mensagem);
    }
  }

  static List<Etapa> etapas(Pedido.Status status, boolean fisico) {
    if (status == Pedido.Status.CANCELADO) return List.of();
    List<String> nomes = fisico
        ? List.of("Pedido recebido", "Pagamento aprovado", "Enviado", "Entregue")
        : List.of("Pedido recebido", "Pagamento aprovado", "Disponível na conta");
    int atual = switch (status) {
      case PENDENTE -> 0;
      case CONFIRMADO -> fisico ? 1 : 2;
      case ENVIADO -> 2;
      case ENTREGUE -> fisico ? 3 : 2;
      default -> 0;
    };
    List<Etapa> etapas = new ArrayList<>();
    for (int i = 0; i < nomes.size(); i++) etapas.add(new Etapa(nomes.get(i), i <= atual, i == atual));
    return etapas;
  }

  private static boolean temFisico(Pedido pedido) {
    return pedido.getTemporadaPasseId() == null && pedido.getItens() != null
        && pedido.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
  }

  static String moeda(BigDecimal valor) {
    return NumberFormat.getCurrencyInstance(PT_BR).format(valor == null ? BigDecimal.ZERO : valor);
  }

  static String primeiroNome(String nome) {
    String n = nome.strip();
    int espaco = n.indexOf(' ');
    return espaco > 0 ? n.substring(0, espaco) : n;
  }

  /** "paulo@gmail.com" → "p***o@gmail.com": mostra para quem foi, sem expor o endereço inteiro. */
  static String mascarar(String email) {
    if (email == null || !email.contains("@")) return "";
    String usuario = email.substring(0, email.indexOf('@'));
    String dominio = email.substring(email.indexOf('@'));
    if (usuario.length() <= 2) return usuario.charAt(0) + "***" + dominio;
    return usuario.charAt(0) + "***" + usuario.charAt(usuario.length() - 1) + dominio;
  }

  private static boolean preenchido(String v) {
    return v != null && !v.isBlank() && !v.startsWith("[");
  }

  public static boolean emailValido(String v) {
    return v != null && v.matches("[^\\s@\\[]+@[^\\s@]+\\.[^\\s@]+");
  }
}
