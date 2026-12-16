package com.paulo.ecommerce.service.email;

/** E-mail já renderizado: não guarda entidades, então pode ir para outra thread com segurança. */
public record EmailMensagem(String para, String assunto, String html, String texto) {}
