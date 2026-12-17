package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** E-mails da equipe do admin: código de verificação e convite. Sempre enviados (não dá para desligar no admin). */
@Service
public class EmailEquipe {
  private final EmailService email;

  @Value("${app.url:http://localhost:8080}")
  private String appUrl;

  public EmailEquipe(EmailService email) {
    this.email = email;
  }

  public void enviarCodigo(Usuario usuario, String codigo, int minutos) {
    var m = email.base(usuario.getEmail(), usuario.getNome(), "Seu código de acesso ao painel",
        "Código válido por " + minutos + " minutos.", "equipe-codigo");
    m.put("codigo", codigo);
    m.put("minutos", minutos);
    email.despachar(email.render(m, "Código de acesso ao painel: " + codigo,
        "Use o código " + codigo + " para entrar no painel da LEVEL COMMERCE. Ele vale por " + minutos
            + " minutos. Se não foi você que tentou entrar, troque sua senha agora e avise o dono da loja."));
  }

  public void enviarConvite(Usuario usuario, String funcao) {
    var m = email.base(usuario.getEmail(), usuario.getNome(), "Você agora faz parte da equipe",
        "Acesso ao painel como " + funcao + ".", "equipe-convite");
    m.put("funcao", funcao);
    m.put("botaoTexto", "Criar minha senha");
    m.put("botaoUrl", appUrl + "/recuperar-senha");
    email.despachar(email.render(m, "Acesso ao painel da LEVEL COMMERCE",
        "Você foi adicionado à equipe da LEVEL COMMERCE com a função " + funcao + ". Para entrar, crie sua senha"
            + " em \"Esqueci minha senha\" com este e-mail. A cada entrada no painel, enviamos um código para este e-mail."));
  }
}
