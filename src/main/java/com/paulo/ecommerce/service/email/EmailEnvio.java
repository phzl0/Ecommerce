package com.paulo.ecommerce.service.email;

import com.paulo.ecommerce.service.EmailService;
import jakarta.mail.internet.InternetAddress;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Entrega assíncrona. Recebe só mensagens prontas (sem entidades JPA). */
@Component
public class EmailEnvio {
  private static final Logger log = LoggerFactory.getLogger(EmailEnvio.class);

  @Autowired(required = false)
  private JavaMailSender mailSender;

  @Value("${app.mail.remetente:no-reply@localhost}")
  private String remetente;

  @Value("${app.mail.nome:LEVEL COMMERCE}")
  private String nomeRemetente;

  @Value("${app.empresa.email:}")
  private String emailAtendimento;

  /** Há servidor de e-mail configurado neste ambiente. */
  public boolean habilitado() {
    return mailSender != null;
  }

  @Async
  public void enviar(EmailMensagem mensagem) {
    if (mailSender == null) {
      log.info("E-mail desativado (sem servidor de e-mail): \"{}\"", mensagem.assunto());
      return;
    }
    try {
      var message = mailSender.createMimeMessage();
      var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
      helper.setFrom(new InternetAddress(remetente, nomeRemetente, StandardCharsets.UTF_8.name()));
      if (EmailService.emailValido(emailAtendimento)) helper.setReplyTo(emailAtendimento);
      helper.setTo(mensagem.para());
      helper.setSubject(mensagem.assunto());
      helper.setText(mensagem.texto(), mensagem.html());
      mailSender.send(message);
    } catch (Exception erro) {
      // Sem o endereço do cliente no log.
      log.warn("Falha ao enviar \"{}\": {}", mensagem.assunto(), erro.getClass().getSimpleName());
    }
  }
}
