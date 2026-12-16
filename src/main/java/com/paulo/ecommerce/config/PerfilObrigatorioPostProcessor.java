package com.paulo.ecommerce.config;

import java.util.Arrays;
import java.util.Set;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Impede que a aplicação suba sem perfil explícito. Antes, a falta de SPRING_PROFILES_ACTIVE
 * caía no perfil {@code local} (dados demonstrativos, simulação de pagamento, cookie sem Secure).
 * Agora é preciso escolher: {@code local} para desenvolvimento, {@code prod} para servidor.
 */
public class PerfilObrigatorioPostProcessor implements EnvironmentPostProcessor {
  static final Set<String> PERFIS_VALIDOS = Set.of("local", "prod", "test");

  @Override
  public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
    validar(environment.getActiveProfiles());
  }

  static void validar(String[] ativos) {
    if (ativos.length == 0)
      throw new IllegalStateException(
          "Nenhum perfil ativo. Defina SPRING_PROFILES_ACTIVE=local (desenvolvimento) "
              + "ou SPRING_PROFILES_ACTIVE=prod (servidor).");
    var desconhecidos =
        Arrays.stream(ativos).filter(perfil -> !PERFIS_VALIDOS.contains(perfil)).toList();
    if (!desconhecidos.isEmpty())
      throw new IllegalStateException(
          "Perfil desconhecido " + desconhecidos + ". Use SPRING_PROFILES_ACTIVE=local ou prod.");
  }
}
