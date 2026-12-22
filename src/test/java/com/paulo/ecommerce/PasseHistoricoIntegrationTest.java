package com.paulo.ecommerce;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** Histórico completo de XP: só da própria conta, com período de até 90 dias. */
@SpringBootTest @AutoConfigureMockMvc
class PasseHistoricoIntegrationTest {
  @Autowired UsuarioRepository usuarios;
  @Autowired MockMvc mvc;

  @Test
  void historyNeedsLoginAndAValidPeriod() throws Exception {
    var u = new Usuario(); u.setNome("Hugo Histórico"); u.setEmail("hist-" + UUID.randomUUID() + "@example.test"); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); usuarios.saveAndFlush(u);
    var dono = user(u.getEmail()).roles("CLIENTE");
    var hoje = LocalDate.now();

    mvc.perform(get("/api/pass/history").param("de", hoje.toString()).param("ate", hoje.toString())).andExpect(status().is4xxClientError());
    mvc.perform(get("/api/pass/history").with(dono).param("de", hoje.minusDays(7).toString()).param("ate", hoje.toString()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.itens").isArray()).andExpect(jsonPath("$.hoje").value(hoje.toString()));
    // Atalhos: "últimos N dias" resolvidos no fuso da loja.
    mvc.perform(get("/api/pass/history").with(dono).param("dias", "7"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.ate").value(hoje.toString()))
        .andExpect(jsonPath("$.de").value(hoje.minusDays(6).toString()));
    mvc.perform(get("/api/pass/history").with(dono).param("dias", "91")).andExpect(status().isBadRequest());
    mvc.perform(get("/api/pass/history").with(dono).param("de", hoje.toString()).param("ate", hoje.minusDays(1).toString()))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/pass/history").with(dono).param("de", hoje.minusDays(200).toString()).param("ate", hoje.toString()))
        .andExpect(status().isBadRequest());
  }
}
