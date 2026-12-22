package com.paulo.ecommerce;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.email.EmailEnvio;
import com.paulo.ecommerce.service.email.EmailMensagem;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Verificação em duas etapas do admin: código por e-mail, tentativas limitadas e só o admin é bloqueado. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false", "app.admin.verificacao-duas-etapas=true"})
@ActiveProfiles("local") @AutoConfigureMockMvc
class VerificacaoAdminIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @MockitoSpyBean EmailEnvio envio;
  Usuario pessoa;
  RequestPostProcessor eu;

  @BeforeEach void conta() {
    pessoa = new Usuario(); pessoa.setNome("Caio Operação"); pessoa.setEmail("op-" + UUID.randomUUID() + "@example.test");
    pessoa.setSenha("hashed-test"); pessoa.setRole(Usuario.Role.OPERACAO); usuarios.saveAndFlush(pessoa);
    eu = user(pessoa.getEmail()).roles("OPERACAO");
  }

  private String ultimoCodigo() {
    var enviado = ArgumentCaptor.forClass(EmailMensagem.class);
    // O envio é assíncrono (@Async): espera o e-mail desta pessoa chegar em vez de conferir na hora.
    Mockito.verify(envio, Mockito.timeout(5000).atLeastOnce()).enviar(Mockito.argThat(m -> m.para().equals(pessoa.getEmail())));
    Mockito.verify(envio, Mockito.atLeastOnce()).enviar(enviado.capture());
    var ultimo = enviado.getAllValues().stream().filter(m -> m.para().equals(pessoa.getEmail())).reduce((a, b) -> b).orElseThrow();
    var m = Pattern.compile("código (\\d{6})").matcher(ultimo.texto());
    assertTrue(m.find(), ultimo.texto());
    return m.group(1);
  }

  @Test
  void adminAsksForTheEmailedCodeOncePerSession() throws Exception {
    var sessao = new MockHttpSession();
    mvc.perform(get("/admin/pedidos?status=PENDENTE").session(sessao).with(eu))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin/verificacao"));
    mvc.perform(post("/admin/pedidos/1/status").session(sessao).with(eu).with(csrf()))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin/verificacao"));
    mvc.perform(get("/admin/verificacao").session(sessao).with(eu)).andExpect(status().isOk())
        .andExpect(content().string(containsString("Confirme que é você")))
        .andExpect(content().string(not(containsString(pessoa.getEmail()))));
    String codigo = ultimoCodigo();
    // Abrir a tela de novo não manda outro código.
    mvc.perform(get("/admin/verificacao").session(sessao).with(eu)).andExpect(status().isOk());
    assertEquals(codigo, ultimoCodigo());
    String errado = codigo.equals("000000") ? "111111" : "000000";
    mvc.perform(post("/admin/verificacao").param("codigo", errado).session(sessao).with(eu).with(csrf()))
        .andExpect(redirectedUrl("/admin/verificacao")).andExpect(flash().attribute("erro", containsString("Restam 4")));
    mvc.perform(post("/admin/verificacao").param("codigo", codigo.substring(0, 3) + " " + codigo.substring(3))
            .session(sessao).with(eu).with(csrf()))
        .andExpect(redirectedUrl("/admin/pedidos?status=PENDENTE"));
    mvc.perform(get("/admin/pedidos").session(sessao).with(eu)).andExpect(status().isOk());
    // A loja não pede código.
    mvc.perform(get("/api/auth/me").session(sessao).with(eu)).andExpect(status().isOk());
  }

  @Test
  void fiveWrongTriesDiscardTheCodeAndResendWaitsAMinute() throws Exception {
    var sessao = new MockHttpSession();
    mvc.perform(get("/admin/verificacao").session(sessao).with(eu)).andExpect(status().isOk());
    String codigo = ultimoCodigo();
    String errado = codigo.equals("123456") ? "654321" : "123456";
    for (int i = 0; i < 5; i++)
      mvc.perform(post("/admin/verificacao").param("codigo", errado).session(sessao).with(eu).with(csrf()));
    mvc.perform(post("/admin/verificacao").param("codigo", codigo).session(sessao).with(eu).with(csrf()))
        .andExpect(flash().attribute("erro", containsString("expirou")));
    mvc.perform(post("/admin/verificacao/reenviar").session(sessao).with(eu).with(csrf()))
        .andExpect(flash().attribute("erro", containsString("Aguarde")));
    mvc.perform(get("/admin").session(sessao).with(eu)).andExpect(redirectedUrl("/admin/verificacao"));
  }

  @Test
  void returnAddressStaysInsideTheAdmin() throws Exception {
    var sessao = new MockHttpSession();
    sessao.setAttribute("admin2fa.destino", "//malicioso.example/admin");
    mvc.perform(get("/admin/verificacao").session(sessao).with(eu));
    mvc.perform(post("/admin/verificacao").param("codigo", ultimoCodigo()).session(sessao).with(eu).with(csrf()))
        .andExpect(redirectedUrl("/admin"));
  }
}
