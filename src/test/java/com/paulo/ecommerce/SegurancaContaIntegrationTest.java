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
import com.paulo.ecommerce.service.AcessoContaService;
import com.paulo.ecommerce.service.Dispositivo;
import com.paulo.ecommerce.service.VerificacaoAparelhoService;
import com.paulo.ecommerce.service.email.EmailMensagem;
import org.mockito.ArgumentCaptor;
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

  /** Cookie do aparelho por conta e navegador, como um navegador de verdade guardaria. */
  private final java.util.Map<String, jakarta.servlet.http.Cookie> aparelhos = new java.util.HashMap<>();

  /** Senha certa; se a loja pedir o código do aparelho novo, lê o código no e-mail e confirma. */
  private MockHttpSession entrar(Usuario u, String navegador) throws Exception {
    var sessao = senha(u, navegador);
    if (VerificacaoAparelhoService.pendente(sessao)) {
      mvc.perform(get("/verificar-acesso").session(sessao).header("User-Agent", navegador)).andExpect(status().isOk());
      var resposta = mvc.perform(post("/verificar-acesso").session(sessao).with(csrf()).header("User-Agent", navegador)
          .param("codigo", ultimoCodigo(u))).andExpect(redirectedUrl("/")).andReturn().getResponse();
      guardarAparelho(u, navegador, resposta);
    }
    return sessao;
  }

  private MockHttpSession senha(Usuario u, String navegador) throws Exception {
    var pedido = post("/auth/login").with(csrf()).header("User-Agent", navegador).param("email", u.getEmail()).param("senha", SENHA);
    var cookie = aparelhos.get(u.getId() + navegador);
    if (cookie != null) pedido.cookie(cookie);
    var resultado = mvc.perform(pedido).andExpect(status().is3xxRedirection()).andReturn();
    guardarAparelho(u, navegador, resultado.getResponse());
    return (MockHttpSession) resultado.getRequest().getSession(false);
  }

  private void guardarAparelho(Usuario u, String navegador, org.springframework.mock.web.MockHttpServletResponse resposta) {
    for (String linha : resposta.getHeaders("Set-Cookie"))
      if (linha.startsWith(AcessoContaService.COOKIE + "=")) {
        assertTrue(linha.contains("HttpOnly") && linha.contains("SameSite=Lax"), linha);
        aparelhos.put(u.getId() + navegador, new jakarta.servlet.http.Cookie(AcessoContaService.COOKIE,
            linha.substring(AcessoContaService.COOKIE.length() + 1, linha.indexOf(';'))));
      }
  }

  private String ultimoCodigo(Usuario u) {
    var enviado = ArgumentCaptor.forClass(EmailMensagem.class);
    Mockito.verify(envio, Mockito.timeout(5000).atLeastOnce())
        .enviar(Mockito.argThat(m -> m.para().equals(u.getEmail()) && m.assunto().startsWith("Código de acesso: ")));
    Mockito.verify(envio, Mockito.atLeastOnce()).enviar(enviado.capture());
    var ultimo = enviado.getAllValues().stream()
        .filter(m -> m.para().equals(u.getEmail()) && m.assunto().startsWith("Código de acesso: ")).reduce((a, b) -> b).orElseThrow();
    return ultimo.assunto().substring(ultimo.assunto().length() - 6);
  }

  private java.util.List<EmailMensagem> emailsPara(String para, String assunto, int quantos) {
    var enviado = ArgumentCaptor.forClass(EmailMensagem.class);
    Mockito.verify(envio, Mockito.timeout(5000).times(quantos)).enviar(Mockito.argThat(m -> m.para().equals(para) && m.assunto().equals(assunto)));
    Mockito.verify(envio, Mockito.atLeastOnce()).enviar(enviado.capture());
    return enviado.getAllValues().stream().filter(m -> m.para().equals(para) && m.assunto().equals(assunto)).toList();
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
    // Cliente em aparelho novo confirma pelo código (D2); o aviso "Novo acesso" fica para a equipe.
    Mockito.verify(envio, Mockito.never())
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
    var b = senha(u, CHROME_LINUX); // mesmo aparelho (cookie guardado): entra direto, sem código
    assertFalse(VerificacaoAparelhoService.pendente(b));
    Mockito.verify(envio, Mockito.after(500).never())
        .enviar(Mockito.argThat(m -> m.para().equals(u.getEmail()) && m.assunto().startsWith("Código de acesso")));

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

  @Test
  void newDeviceNeedsTheEmailedCodeAndStaysPendingUntilThen() throws Exception {
    var u = conta("Nina Nova");
    entrar(u, CHROME_LINUX); // primeiro login da conta: sem código
    var pendente = senha(u, FIREFOX_ANDROID);
    assertTrue(VerificacaoAparelhoService.pendente(pendente));

    // Pendente: nada da conta abre; páginas levam ao código, API recebe 401.
    mvc.perform(get("/perfil").session(pendente)).andExpect(redirectedUrl("/verificar-acesso"));
    mvc.perform(get("/api/account/security").session(pendente)).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/account/security/sessions/end-others").session(pendente).with(csrf())).andExpect(status().isUnauthorized());
    mvc.perform(get("/verificar-acesso").session(pendente).header("User-Agent", FIREFOX_ANDROID))
        .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Firefox no Android")));
    String codigo = ultimoCodigo(u);

    String errado = codigo.equals("000000") ? "111111" : "000000";
    mvc.perform(post("/verificar-acesso").session(pendente).with(csrf()).param("codigo", errado))
        .andExpect(redirectedUrl("/verificar-acesso")).andExpect(flash().attribute("erro", "Código incorreto. Restam 4 tentativas."));
    assertEquals(ContaEvento.Tipo.CODIGO_ERRADO, eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(u.getId()).get(0).tipo);
    assertTrue(VerificacaoAparelhoService.pendente(pendente));

    String antes = pendente.getId();
    var resposta = mvc.perform(post("/verificar-acesso").session(pendente).with(csrf()).header("User-Agent", FIREFOX_ANDROID)
        .param("codigo", codigo)).andExpect(redirectedUrl("/")).andReturn().getResponse();
    assertNotEquals(antes, pendente.getId());
    assertFalse(VerificacaoAparelhoService.pendente(pendente));
    guardarAparelho(u, FIREFOX_ANDROID, resposta);
    var ultimo = eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(u.getId()).get(0);
    assertEquals(ContaEvento.Tipo.LOGIN_NOVO_APARELHO, ultimo.tipo);
    assertEquals(64, ultimo.aparelhoHash.length());
    var p = painel(pendente);
    assertTrue(p.get("sessoes").get(0).get("atual").asBoolean());

    // O mesmo aparelho, já confirmado, entra direto; o código usado não vale de novo.
    assertFalse(VerificacaoAparelhoService.pendente(senha(u, FIREFOX_ANDROID)));
  }

  @Test
  void staffOnANewDeviceGetsTheAlertInsteadOfTheCode() throws Exception {
    var u = conta("Otto Operação");
    u.setRole(Usuario.Role.OPERACAO);
    usuarios.saveAndFlush(u);
    senha(u, CHROME_LINUX);
    var outra = senha(u, FIREFOX_ANDROID);
    assertFalse(VerificacaoAparelhoService.pendente(outra));
    emailsPara(u.getEmail(), "Novo acesso à sua conta", 1);
  }

  @Test
  void emailChangeIsConfirmedAtTheNewAddressAndEndsTheSessions() throws Exception {
    var u = conta("Eva Email");
    String antigo = u.getEmail();
    var sessao = entrar(u, CHROME_LINUX);
    var outra = conta("Ocupado");
    String novo = "novo-" + UUID.randomUUID() + "@example.test";

    mvc.perform(post("/api/account/security/email-change").session(sessao).with(csrf()).contentType("application/json")
        .content("{\"novoEmail\":\"" + novo + "\",\"senhaAtual\":\"errada\"}")).andExpect(status().isBadRequest());
    mvc.perform(post("/api/account/security/email-change").session(sessao).with(csrf()).contentType("application/json")
        .content("{\"novoEmail\":\"" + outra.getEmail() + "\",\"senhaAtual\":\"" + SENHA + "\"}"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Este e-mail já está em uso em outra conta."));
    mvc.perform(post("/api/account/security/email-change").session(sessao).with(csrf()).contentType("application/json")
        .content("{\"novoEmail\":\"" + novo.toUpperCase() + "\",\"senhaAtual\":\"" + SENHA + "\"}")).andExpect(status().isAccepted());
    assertEquals(antigo, usuarios.findById(u.getId()).orElseThrow().getEmail()); // ainda não mudou

    var link = emailsPara(novo, "Confirme seu novo e-mail", 1).get(0).texto();
    emailsPara(antigo, "Pediram a troca do e-mail da sua conta", 1);
    var m = java.util.regex.Pattern.compile("#token=([A-Za-z0-9_-]+)").matcher(link);
    assertTrue(m.find(), link);
    String token = m.group(1);

    mvc.perform(post("/api/auth/email/change/confirm").with(csrf()).contentType("application/json").content("{\"token\":\"" + token + "\"}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(novo));
    var trocado = usuarios.findById(u.getId()).orElseThrow();
    assertEquals(novo, trocado.getEmail());
    assertNotNull(trocado.getEmailConfirmadoEm());
    assertTrue(registro.getSessionInformation(sessao.getId()).isExpired());
    emailsPara(antigo, "O e-mail da sua conta foi alterado", 1);
    assertEquals(ContaEvento.Tipo.EMAIL_ALTERADO, eventos.findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(u.getId()).get(0).tipo);

    // Uso único; e a conta entra com o e-mail novo (o aparelho continua reconhecido).
    mvc.perform(post("/api/auth/email/change/confirm").with(csrf()).contentType("application/json").content("{\"token\":\"" + token + "\"}"))
        .andExpect(status().isBadRequest());
    u.setEmail(novo);
    assertFalse(VerificacaoAparelhoService.pendente(senha(u, CHROME_LINUX)));
  }
}
