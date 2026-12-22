package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EmailConfig;
import com.paulo.ecommerce.model.LojaConfig;
import com.paulo.ecommerce.repository.EmailConfigRepository;
import com.paulo.ecommerce.repository.LojaConfigRepository;
import com.paulo.ecommerce.service.email.EmailTipo;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configurações da loja ajustáveis no admin: e-mails automáticos, prazos, limites e alertas. */
@Service
@Transactional
public class ConfiguracaoService {
  /** Marcadores aceitos no assunto e no texto principal dos e-mails. */
  public static final List<String> MARCADORES = List.of("{nome}", "{pedido}", "{produto}");
  private static final Pattern MARCADOR = Pattern.compile("\\{[^}]*}");

  /** Valores da seção "Prazos, limites e alertas". */
  public record Prazos(String emailAlertas, int reclamacaoDiasResposta, int reclamacaoDiasSemPrevisao,
      int reclamacaoDiasReembolsoAuto, int cancelamentoDiasConfirmar, int perguntasMaxPendentes,
      int avaliacaoLembreteDias, int avaliacaoDigitalDias, int margemMinimaPromocao) {}

  public record EmailView(EmailTipo tipo, boolean ativo, String assunto, String intro) {}

  private final LojaConfigRepository lojas;
  private final EmailConfigRepository emails;

  public ConfiguracaoService(LojaConfigRepository lojas, EmailConfigRepository emails) {
    this.lojas = lojas;
    this.emails = emails;
  }

  /** A linha salva ou, se ainda não existir, os padrões (sem gravar). */
  @Transactional(readOnly = true)
  public LojaConfig loja() {
    return lojas.findById((short) 1).orElseGet(LojaConfig::new);
  }

  public void salvarLoja(Prazos v, String admin) {
    String alertas = v.emailAlertas() == null || v.emailAlertas().isBlank() ? null : v.emailAlertas().strip();
    if (alertas != null && !EmailService.emailValido(alertas))
      throw new IllegalArgumentException("Informe um e-mail de alertas válido ou deixe em branco.");
    faixa(v.reclamacaoDiasResposta(), 1, 10, "Prazo de resposta da reclamação: de 1 a 10 dias úteis.");
    faixa(v.reclamacaoDiasSemPrevisao(), 5, 60, "Previsão para pedidos sem prazo gravado: de 5 a 60 dias.");
    faixa(v.reclamacaoDiasReembolsoAuto(), 0, 10, "Reembolso automático da reclamação: de 0 a 10 dias após o prazo.");
    faixa(v.cancelamentoDiasConfirmar(), 1, 10, "Prazo para confirmar cancelamento: de 1 a 10 dias úteis.");
    faixa(v.perguntasMaxPendentes(), 1, 50, "Perguntas aguardando resposta por cliente: de 1 a 50.");
    faixa(v.avaliacaoLembreteDias(), 1, 30, "Lembrete de avaliação: de 1 a 30 dias após a entrega.");
    faixa(v.avaliacaoDigitalDias(), 0, 30, "Avaliação de pedido digital: de 0 a 30 dias após liberar o código.");
    faixa(v.margemMinimaPromocao(), 0, 90, "Margem mínima em promoção: de 0 a 90%.");
    var c = lojas.findById((short) 1).orElseGet(LojaConfig::new);
    c.emailAlertas = alertas; c.reclamacaoDiasResposta = v.reclamacaoDiasResposta();
    c.reclamacaoDiasSemPrevisao = v.reclamacaoDiasSemPrevisao(); c.reclamacaoDiasReembolsoAuto = v.reclamacaoDiasReembolsoAuto();
    c.cancelamentoDiasConfirmar = v.cancelamentoDiasConfirmar(); c.perguntasMaxPendentes = v.perguntasMaxPendentes();
    c.avaliacaoLembreteDias = v.avaliacaoLembreteDias(); c.avaliacaoDigitalDias = v.avaliacaoDigitalDias();
    c.margemMinimaPromocao = v.margemMinimaPromocao();
    c.atualizadoEm = LocalDateTime.now(); c.atualizadoPor = admin;
    lojas.save(c);
  }

  @Transactional(readOnly = true)
  public EmailView email(EmailTipo tipo) {
    var c = emails.findById(tipo.getChave()).orElse(null);
    if (c == null) return new EmailView(tipo, true, null, null);
    return new EmailView(tipo, c.ativo || tipo.isObrigatorio(), tipo.isEditavel() ? c.assunto : null, tipo.isEditavel() ? c.intro : null);
  }

  @Transactional(readOnly = true)
  public List<EmailView> emails() {
    return Arrays.stream(EmailTipo.values()).map(this::email).toList();
  }

  public void salvarEmail(String chave, boolean ativo, String assunto, String intro, String admin) {
    var tipo = EmailTipo.daChave(chave);
    if (tipo == null) throw new IllegalArgumentException("Tipo de e-mail desconhecido.");
    if (!ativo && tipo.isObrigatorio())
      throw new IllegalArgumentException("\"" + tipo.getNome() + "\" protege a conta do cliente e não pode ser desligado.");
    var c = emails.findById(chave).orElseGet(() -> { var n = new EmailConfig(); n.tipo = chave; return n; });
    c.ativo = ativo;
    if (tipo.isEditavel()) {
      c.assunto = texto(assunto, 150, "O assunto pode ter até 150 caracteres.");
      c.intro = texto(intro, 1000, "O texto principal pode ter até 1000 caracteres.");
    }
    c.atualizadoEm = LocalDateTime.now(); c.atualizadoPor = admin;
    emails.save(c);
  }

  /** Troca os marcadores pelos valores do e-mail; marcador sem valor vira vazio. */
  public static String aplicar(String modelo, String nome, String pedido, String produto) {
    return modelo.replace("{nome}", nome == null ? "" : nome).replace("{pedido}", pedido == null ? "" : pedido)
        .replace("{produto}", produto == null ? "" : produto).replaceAll(" {2,}", " ").strip();
  }

  private static String texto(String valor, int max, String erro) {
    if (valor == null || valor.isBlank()) return null;
    String t = valor.strip().replace("\r\n", "\n");
    if (t.length() > max) throw new IllegalArgumentException(erro);
    if (t.chars().anyMatch(ch -> Character.isISOControl(ch) && ch != '\n'))
      throw new IllegalArgumentException("Remova caracteres de controle do texto.");
    var m = MARCADOR.matcher(t);
    while (m.find())
      if (!MARCADORES.contains(m.group()))
        throw new IllegalArgumentException("Marcador desconhecido " + m.group() + ". Use " + String.join(", ", MARCADORES) + ".");
    return t;
  }

  private static void faixa(int valor, int min, int max, String erro) {
    if (valor < min || valor > max) throw new IllegalArgumentException(erro);
  }
}
