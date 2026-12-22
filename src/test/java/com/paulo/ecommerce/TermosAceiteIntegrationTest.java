package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Aceite versionado dos termos de uso e da política de privacidade. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TermosAceiteIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired com.paulo.ecommerce.service.PasseService passes;

  @Test
  void legalPagesArePublicAndShowCurrentVersion() throws Exception {
    mvc.perform(get("/termos"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Termos de uso")))
        .andExpect(content().string(Matchers.containsString("Versão <span>teste-1</span>")))
        .andExpect(content().string(Matchers.containsString("18 anos ou mais")))
        .andExpect(content().string(Matchers.not(Matchers.containsString("Rascunho em revisão"))));
    mvc.perform(get("/privacidade"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Encarregado pelo tratamento")));
  }

  @Test
  void programRulesArePublicAndUseCurrentSettings() throws Exception {
    mvc.perform(get("/regulamento"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Regulamento do programa de recompensas")))
        .andExpect(content().string(Matchers.containsString("Lei 5.768/1971")))
        .andExpect(content().string(Matchers.containsString("primeiro pede <span>5.000</span> XP")))
        .andExpect(content().string(Matchers.containsString("completar o passe pede\n            <span>600.000</span> XP")))
        .andExpect(content().string(Matchers.containsString("<span>5.000</span> XP\n            por real pago")))
        .andExpect(content().string(Matchers.containsString("Coroa do Campeão")))
        .andExpect(content().string(Matchers.containsString("R$ <span>10,00</span>")));
    mvc.perform(get("/termos")).andExpect(content().string(Matchers.containsString("href=\"/regulamento\"")));
    mvc.perform(get("/sitemap.xml")).andExpect(content().string(Matchers.containsString("/regulamento")));
  }

  @Test
  void signupRequiresTermsAcceptanceAndRecordsVersion() throws Exception {
    String sem = "{\"nome\":\"Sem aceite\",\"email\":\"sem-aceite@example.test\",\"senha\":\"uma-senha-bem-longa-1\","
        + "\"cpf\":\"" + TestCpf.novo() + "\",\"maioridade\":true,\"aceiteTermos\":false}";
    mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(sem))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(Matchers.containsString("Termos de uso")));
    assertTrue(usuarios.findByEmail("sem-aceite@example.test").isEmpty());

    String com = sem.replace("sem-aceite@", "com-aceite@").replace("\"aceiteTermos\":false", "\"aceiteTermos\":true");
    mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(com))
        .andExpect(status().isCreated());
    var criado = usuarios.findByEmail("com-aceite@example.test").orElseThrow();
    assertEquals("teste-1", criado.getTermosVersao());
    assertNotNull(criado.getTermosAceitosEm());
  }

  @Test
  void newTermsVersionRequiresReacceptanceBeforeBuyingWithoutAskingCpfAgain() throws Exception {
    var u = new Usuario();
    u.setNome("Cliente versão antiga");
    u.setEmail("versao-antiga@example.test");
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    String cpf = u.getCpf();
    u.aceitarTermos("versao-anterior");
    usuarios.saveAndFlush(u);
    var cliente = user(u.getEmail()).roles("CLIENTE");

    mvc.perform(get("/api/auth/me").with(cliente))
        .andExpect(jsonPath("$.cadastroCompleto").value(false))
        .andExpect(jsonPath("$.cpfPendente").value(false))
        .andExpect(jsonPath("$.termosPendentes").value(true))
        .andExpect(jsonPath("$.emailAtendimento").doesNotExist());  // marcador [A PREENCHER] não vai ao rodapé
    assertThrows(com.paulo.ecommerce.exception.CadastroIncompletoException.class,
        () -> passes.criarPedidoPremium(u.getEmail()));

    mvc.perform(put("/api/account/cadastro").with(cliente).with(csrf()).contentType("application/json")
            .content("{\"maioridade\":true,\"aceiteTermos\":false}"))
        .andExpect(status().isBadRequest());
    mvc.perform(put("/api/account/cadastro").with(cliente).with(csrf()).contentType("application/json")
            .content("{\"maioridade\":true,\"aceiteTermos\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cadastroCompleto").value(true));
    var atualizado = usuarios.findByEmail(u.getEmail()).orElseThrow();
    assertEquals("teste-1", atualizado.getTermosVersao());
    assertEquals(cpf, atualizado.getCpf());
  }
}
