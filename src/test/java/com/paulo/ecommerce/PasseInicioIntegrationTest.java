package com.paulo.ecommerce;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** Passe da página inicial: VIP atual da própria conta e a venda do Premium fechada sem pagamento nem simulação. */
@SpringBootTest @AutoConfigureMockMvc
class PasseInicioIntegrationTest {
  @Autowired UsuarioRepository usuarios;
  @Autowired MockMvc mvc;

  private Usuario usuario() {
    var u = new Usuario(); u.setNome("Paula Passe"); u.setEmail("inicio-" + UUID.randomUUID() + "@example.test"); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  @Test
  void vipSummaryBelongsToTheLoggedInAccount() throws Exception {
    var u = usuario();
    mvc.perform(get("/api/account/vip/resumo")).andExpect(status().is4xxClientError());
    mvc.perform(get("/api/account/vip/resumo").with(user(u.getEmail()).roles("CLIENTE")))
        .andExpect(status().isOk()).andExpect(jsonPath("$.numero").value(0));
  }

  @Test
  void premiumSaleIsClosedWithoutPaymentsOrLocalSimulation() throws Exception {
    var u = usuario();
    mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.compraPremium").value(false));
    mvc.perform(post("/api/pass/premium").with(user(u.getEmail()).roles("CLIENTE")).with(csrf()))
        .andExpect(status().is4xxClientError());
  }
}
