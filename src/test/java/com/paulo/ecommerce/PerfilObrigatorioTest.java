package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.config.PerfilObrigatorioPostProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/** P0.3: sem perfil explícito a aplicação não sobe (antes caía em "local" sem aviso). */
class PerfilObrigatorioTest {
  private final PerfilObrigatorioPostProcessor guarda = new PerfilObrigatorioPostProcessor();

  private void aplicar(String... perfis) {
    var ambiente = new MockEnvironment();
    ambiente.setActiveProfiles(perfis);
    guarda.postProcessEnvironment(ambiente, new SpringApplication());
  }

  @Test
  void startupWithoutProfileFailsWithInstructions() {
    var erro = assertThrows(IllegalStateException.class, this::aplicar);
    assertTrue(erro.getMessage().contains("SPRING_PROFILES_ACTIVE=local"));
  }

  @Test
  void misspelledProfileFails() {
    assertThrows(IllegalStateException.class, () -> aplicar("prd"));
    assertThrows(IllegalStateException.class, () -> aplicar("prod", "lcoal"));
  }

  @Test
  void explicitProfilesAreAccepted() {
    assertDoesNotThrow(() -> aplicar("local"));
    assertDoesNotThrow(() -> aplicar("prod"));
    assertDoesNotThrow(() -> aplicar("test"));
  }

  @Test
  void guardIsRegisteredForBoot() throws Exception {
    var fabricas = new String(
        getClass().getResourceAsStream("/META-INF/spring.factories").readAllBytes(),
        java.nio.charset.StandardCharsets.UTF_8);
    assertTrue(fabricas.contains(PerfilObrigatorioPostProcessor.class.getName()));
  }
}
