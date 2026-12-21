package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paulo.ecommerce.model.ContaEvento;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ContaEventoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.Dispositivo;
import com.paulo.ecommerce.service.email.EmailEnvio;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/** Etapa D1: atividade da conta, aparelhos conectados, encerrar sessões e aviso de aparelho novo. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local") @AutoConfigureMockMvc
class SegurancaContaIntegrationTest {
  static final String CHROME_LINUX = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
  static final String FIREFOX_ANDROID = "Mozilla/5.0 (Android 14; Mobile; rv:133.0) Gecko/133.0 Firefox/133.0";
  static final String SENHA = "Senha-de-teste-1!";

  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired ContaEventoRepository eventos;
  @Autowired PasswordEncoder senhas;
  @Autowired SessionRegistry registro;
  @Autowired ObjectMapper json;
  @MockitoSpyBean EmailEnvio envio;

  private Usuario conta(String nome) {
    var u = new Usuario();
    u.setNome(nome);
    u.setEmail("seg-" + UUID.randomUUID() + "@example.test");
    u.setSenha(senhas.encode(SENHA));
    u.setRole(Usuario.Role.CLIENTE);
    return usuarios.saveAndFlush(u);
  }

  private MockHttpSession entrar(Usuario u, String navegador) throws Exception {
    var resultado = mvc.perform(post("/auth/login").with(csrf()).header("User-Agent", navegador)
            .param("email", u.getEmail()).param("senha", SENHA))
        .andExpect(redirectedUrl("/")).andReturn();
    return (MockHttpSession) resultado.getRequest().getSession(false);
  }

  private JsonNode painel(MockHttpSession sessao) throws Exception {
    return json.readTree(mvc.perform(get("/api/account/security").session(sessao))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
  }

  @Test
  void loginsAreListedNewDeviceIsEmailedAndOtherSessionsCanBeEnded() throws Exception {
    var u = conta("Sara Segura");
    var notebook = entrar(u, CHROME_LINUX);
    var celular = entrar(u, FIREFOX_ANDROID);

    var lista = eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(u.getId());
    assertEquals(ContaEvento.Tipo.LOGIN_NOVO_APARELHO, lista.get(0).tipo);
    assertEquals("Firefox no Android", lista.get(0).dispositivo);
    assertEquals("local", lista.get(0).ip);
    assertEquals(ContaEvento.Tipo.LOGIN, lista.get(1).tipo);
    assertEquals(64, lista.get(0).sessaoHash.length());
    assertNotEquals(celular.getId(), lista.get(0).sessaoHash);
    Mockito.verify(envio, Mockito.timeout(5000).times(1))
        .enviar(Mockito.argThat(m -> m.para().equals(u.getEmail()) && m.assunto().equals("Novo acesso à sua conta")));

    var p = painel(celular);
    assertEquals(2, p.get("sessoes").size());
    assertTrue(p.get("sessoes").get(0).get("atual").asBoolean());
    assertEquals("Firefox no Android", p.get("sessoes").get(0).get("dispositivo").asText());
    var outra = p.get("sessoes").get(1);
    assertEquals("Chrome no Linux", outra.get("dispositivo").asText());
    assertEquals("Entrada por um aparelho novo", p.get("atividade").get(0).get("descricao").asText());

    // Outra conta não alcança a sessão desta.
    var intrusa = conta("Ivo Intruso");
    var sessaoIntrusa = entrar(intrusa, CHROME_LINUX);
    mvc.perform(post("/api/account/security/sessions/" + outra.get("id").asText() + "/end").session(sessaoIntrusa).with(csrf()))
        .andExpect(status().isBadRequest());
    assertFalse(registro.getSessionInformation(notebook.getId()).isExpired());
    assertEquals(1, painel(sessaoIntrusa).get("sessoes").size());

    // A própria sessão não se encerra por aqui.
    var atual = p.get("sessoes").get(0).get("id").asText();
    mvc.perform(post("/api/account/security/sessions/" + atual + "/end").session(celular).with(csrf()))
        .andExpect(status().isBadRequest());

    mvc.perform(post("/api/account/security/sessions/" + outra.get("id").asText() + "/end").session(celular).with(csrf()))
        .andExpect(status().isOk());
    assertTrue(registro.getSessionInformation(notebook.getId()).isExpired());
    // O aparelho encerrado vira visitante: leitura repete o endereço sem a conta; ação recebe 401 em português.
    mvc.perform(get("/api/auth/me").session(notebook)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/api/auth/me"));
    var ninguem = new MockHttpSession();
    mvc.perform(get("/api/auth/me").session(ninguem)).andExpect(jsonPath("$.authenticated").value(false));
    var outroAparelho = entrar(u, CHROME_LINUX);
    mvc.perform(post("/api/account/security/sessions/" + outra.get("id").asText() + "/end").session(celular).with(csrf()))
        .andExpect(status().isBadRequest());
    mvc.perform(post("/api/account/security/sessions/end-others").session(celular).with(csrf())).andExpect(status().isOk());
    mvc.perform(post("/api/account/security/sessions/end-others").session(outroAparelho).with(csrf()))
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Sua sessão foi encerrada. Entre de novo."));
    assertEquals(ContaEvento.Tipo.OUTRAS_SESSOES_ENCERRADAS, eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(u.getId()).get(0).tipo);
  }

  @Test
  void passwordChangeIsRecordedAndEmailedAndEndOthersLeavesThisSession() throws Exception {
    var u = conta("Paulo Senha");
    var a = entrar(u, CHROME_LINUX);
    var b = entrar(u, CHROME_LINUX); // mesmo aparelho: sem aviso
    Mockito.verify(envio, Mockito.after(500).never())
        .enviar(Mockito.argThat(m -> m.para().equals(u.getEmail()) && m.assunto().equals("Novo acesso à sua conta")));

    mvc.perform(post("/api/account/security/sessions/end-others").session(b).with(csrf()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.encerradas").value(1));
    assertTrue(registro.getSessionInformation(a.getId()).isExpired());
    assertFalse(registro.getSessionInformation(b.getId()).isExpired());

    mvc.perform(put("/api/account/profile").session(b).with(csrf()).contentType("application/json")
            .content("{\"nome\":\"Paulo Senha\",\"senha\":\"Outra-senha-2@\",\"senhaAtual\":\"" + SENHA + "\"}"))
        .andExpect(status().isOk());
    assertEquals(ContaEvento.Tipo.SENHA_ALTERADA, eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(u.getId()).get(0).tipo);
    Mockito.verify(envio, Mockito.timeout(5000).times(1))
        .enviar(Mockito.argThat(m -> m.para().equals(u.getEmail()) && m.assunto().equals("Sua senha foi alterada")));
  }

  @Test
  void deviceLabelsAndCutIps() {
    assertEquals("Chrome no Linux", Dispositivo.rotulo(CHROME_LINUX));
    assertEquals("Firefox no Android", Dispositivo.rotulo(FIREFOX_ANDROID));
    assertEquals("Safari no iPhone", Dispositivo.rotulo("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Version/17.0 Mobile/15E148 Safari/604.1"));
    assertEquals("Edge no Windows", Dispositivo.rotulo("Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36 Edg/131.0"));
    assertEquals("Aparelho não identificado", Dispositivo.rotulo(null));
    assertEquals("189.12.*.*", Dispositivo.ipCortado("189.12.34.56"));
    assertEquals("local", Dispositivo.ipCortado("0:0:0:0:0:0:0:1"));
    assertEquals("2804:14c:5b8a:…", Dispositivo.ipCortado("2804:14c:5b8a:1:2:3:4:5"));
  }
}
