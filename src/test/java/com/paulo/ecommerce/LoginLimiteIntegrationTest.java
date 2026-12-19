package com.paulo.ecommerce;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.config.RateLimitConfig;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** P1.5: o limite de login vale por conta, não só por IP. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginLimiteIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired PasswordEncoder encoder;
  @Autowired RateLimitConfig limite;

  private ResultActions login(String ip, String email, String senha) throws Exception {
    return mvc.perform(post("/auth/login").with(csrf())
        .with(r -> { r.setRemoteAddr(ip); return r; })
        .param("email", email).param("senha", senha));
  }

  @Test
  void wrongPasswordsFromManyIpsLockTheAccountButNotOthers() throws Exception {
    var u = new Usuario();
    u.setNome("Cliente limite");
    u.setEmail("limite-login@example.test");
    u.setSenha(encoder.encode("senha-certa-123!"));
    TestCpf.titular(u);
    usuarios.saveAndFlush(u);
    try {
      // Cada tentativa vem de um IP diferente: o limite por IP nunca dispara.
      for (int i = 0; i < RateLimitConfig.MAX_TENTATIVAS_CONTA; i++)
        login("10.0.0." + i, "Limite-Login@example.test", "errada-" + i)
            .andExpect(redirectedUrl("/login?erro=true"));

      login("10.0.1.1", "limite-login@example.test", "senha-certa-123!")
          .andExpect(status().isSeeOther())
          .andExpect(header().string("Location", "/login?tentativas=true"));
      // Outra conta, mesmo IP: segue normal.
      login("10.0.1.1", "outra-conta@example.test", "qualquer-1!")
          .andExpect(redirectedUrl("/login?erro=true"));
    } finally {
      limite.resetarConta("limite-login@example.test");
      limite.resetarConta("outra-conta@example.test");
      for (int i = 0; i < RateLimitConfig.MAX_TENTATIVAS_CONTA; i++) limite.resetar("10.0.0." + i);
      limite.resetar("10.0.1.1");
    }
  }

  @Test
  void successfulLoginClearsTheAccountCounter() throws Exception {
    var u = new Usuario();
    u.setNome("Cliente limite 2");
    u.setEmail("limite-login-2@example.test");
    u.setSenha(encoder.encode("senha-certa-123!"));
    TestCpf.titular(u);
    usuarios.saveAndFlush(u);
    try {
      for (int i = 0; i < RateLimitConfig.MAX_TENTATIVAS_CONTA - 1; i++)
        login("10.0.2." + i, u.getEmail(), "errada-" + i);
      login("10.0.3.1", u.getEmail(), "senha-certa-123!").andExpect(redirectedUrl("/"));
      login("10.0.3.2", u.getEmail(), "errada-de-novo").andExpect(redirectedUrl("/login?erro=true"));
    } finally {
      limite.resetarConta(u.getEmail());
      for (int i = 0; i < RateLimitConfig.MAX_TENTATIVAS_CONTA; i++) limite.resetar("10.0.2." + i);
      limite.resetar("10.0.3.1");
      limite.resetar("10.0.3.2");
    }
  }
}
