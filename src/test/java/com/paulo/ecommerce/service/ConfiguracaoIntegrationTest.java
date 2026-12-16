package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class ConfiguracaoIntegrationTest {
  @Autowired ConfiguracaoService configuracoes;
  @Autowired EmailService emails;
  @Autowired ReclamacaoService reclamacoes;
  @Autowired MockMvc mvc;

  private static Usuario cliente() {
    var u = new Usuario(); u.setNome("Marina Souza"); u.setEmail("marina@example.test"); return u;
  }

  @Test
  void adminTurnsEmailsOffAndCustomizesSubjectAndText() {
    assertNotNull(emails.boasVindas(cliente()));
    configuracoes.salvarEmail("boas-vindas", false, null, null, "admin@example.test");
    assertNull(emails.boasVindas(cliente()), "desligado não é montado nem enviado");

    configuracoes.salvarEmail("boas-vindas", true, "Bem-vinda, {nome}!", "Oi {nome}, que bom ter você <aqui>.", "admin@example.test");
    var m = emails.boasVindas(cliente());
    assertEquals("Bem-vinda, Marina!", m.assunto());
    assertTrue(m.html().contains("Oi Marina, que bom ter você &lt;aqui&gt;."), "texto escapado");
    assertFalse(m.html().contains("Sua conta foi criada. A partir de agora"), "texto padrão substituído");
    assertTrue(m.texto().contains("Oi Marina"));

    configuracoes.salvarEmail("boas-vindas", true, null, null, "admin@example.test");
    assertTrue(emails.boasVindas(cliente()).html().contains("Sua conta foi criada"));

    assertThrows(IllegalArgumentException.class,
        () -> configuracoes.salvarEmail("recuperacao-senha", false, null, null, "admin"), "segurança não desliga");
    assertNotNull(emails.recuperacaoSenha("marina@example.test", "token-de-teste"));
    assertThrows(IllegalArgumentException.class,
        () -> configuracoes.salvarEmail("boas-vindas", true, "Oi {cpf}", null, "admin"), "marcador desconhecido");
    assertThrows(IllegalArgumentException.class,
        () -> configuracoes.salvarEmail("nao-existe", true, null, null, "admin"));
  }

  @Test
  void deadlinesLimitsAndAlertAddressComeFromAdmin() {
    assertEquals(2, reclamacoes.diasParaResponder());
    configuracoes.salvarLoja(new ConfiguracaoService.Prazos("operacao@example.test", 4, 20, 3, 5, 8, 7, 3, 20), "admin@example.test");
    assertEquals(4, reclamacoes.diasParaResponder());
    assertEquals(8, configuracoes.loja().perguntasMaxPendentes);
    assertEquals(3, configuracoes.loja().reclamacaoDiasReembolsoAuto);
    assertEquals(5, configuracoes.loja().cancelamentoDiasConfirmar);
    assertEquals("operacao@example.test", emails.alertaLoja("Teste", "Mensagem", "Abrir", "/admin").para());
    assertThrows(IllegalArgumentException.class, () -> configuracoes.salvarLoja(new ConfiguracaoService.Prazos(null, 0, 20, 1, 2, 8, 7, 3, 20), "admin"));
    assertThrows(IllegalArgumentException.class, () -> configuracoes.salvarLoja(new ConfiguracaoService.Prazos("não é e-mail", 2, 20, 1, 2, 8, 7, 3, 20), "admin"));
    assertThrows(IllegalArgumentException.class, () -> configuracoes.salvarLoja(new ConfiguracaoService.Prazos(null, 2, 20, 11, 2, 8, 7, 3, 20), "admin"));
  }

  @Test
  void onlyAdminsOpenAndSaveTheSettingsPage() throws Exception {
    mvc.perform(get("/admin/configuracoes").with(user("adm@example.test").roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Pergunta respondida")));
    mvc.perform(get("/admin/configuracoes").with(user("cli@example.test").roles("CLIENTE"))).andExpect(status().isForbidden());
    mvc.perform(post("/admin/configuracoes/loja").with(user("adm@example.test").roles("ADMIN")).with(csrf())
            .param("emailAlertas", "").param("reclamacaoDiasResposta", "3").param("reclamacaoDiasSemPrevisao", "15")
            .param("reclamacaoDiasReembolsoAuto", "1").param("cancelamentoDiasConfirmar", "2")
            .param("perguntasMaxPendentes", "5")
            .param("avaliacaoLembreteDias", "7").param("avaliacaoDigitalDias", "3").param("margemMinimaPromocao", "25"))
        .andExpect(status().is3xxRedirection());
    assertEquals(3, reclamacoes.diasParaResponder());
    mvc.perform(post("/admin/configuracoes/emails/pedido-enviado").with(user("adm@example.test").roles("ADMIN")).with(csrf())
            .param("assunto", "Seu pedido {pedido} saiu!"))
        .andExpect(status().is3xxRedirection());
    var v = configuracoes.email(com.paulo.ecommerce.service.email.EmailTipo.PEDIDO_ENVIADO);
    assertFalse(v.ativo(), "checkbox desmarcado = desligado");
    assertEquals("Seu pedido {pedido} saiu!", v.assunto());
  }
}
