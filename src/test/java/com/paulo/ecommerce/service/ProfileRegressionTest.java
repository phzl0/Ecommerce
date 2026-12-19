package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.paulo.ecommerce.config.RateLimitConfig;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class ProfileRegressionTest {
  private static final String ORIGINAL = "a-long-original-password";
  private static final String NOVA = "another-long-password-1";

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
  private UsuarioRepository repo;
  private SessionRegistry sessions;
  private UsuarioService service;
  private Usuario user;

  @BeforeEach
  void setUp() {
    repo = mock(UsuarioRepository.class);
    sessions = new SessionRegistryImpl();
    user = new Usuario();
    user.setId(1L);
    user.setEmail("cliente@example.test");
    user.setSenha(encoder.encode(ORIGINAL));
    when(repo.findById(1L)).thenReturn(Optional.of(user));
    when(repo.save(user)).thenReturn(user);
    service =
        new UsuarioService(repo, encoder, mock(EmailService.class), sessions, new RateLimitConfig());
  }

  @Test
  void changingNamePreservesPasswordHash() {
    String hash = user.getSenha();
    service.atualizarPerfil(1L, "Novo nome", null, null, null);
    assertEquals(hash, user.getSenha());
    assertEquals("Novo nome", user.getNome());
  }

  @Test
  void changingPasswordRequiresCurrentPassword() {
    var semSenhaAtual =
        assertThrows(
            IllegalArgumentException.class,
            () -> service.atualizarPerfil(1L, "Nome", NOVA, null, null));
    assertEquals("Senha atual incorreta.", semSenhaAtual.getMessage());
    assertThrows(
        IllegalArgumentException.class,
        () -> service.atualizarPerfil(1L, "Nome", NOVA, "wrong-current-password", null));
    assertTrue(encoder.matches(ORIGINAL, user.getSenha()));
    verify(repo, never()).save(any());

    service.atualizarPerfil(1L, "Nome", NOVA, ORIGINAL, null);
    assertTrue(encoder.matches(NOVA, user.getSenha()));
  }

  @Test
  void repeatedWrongCurrentPasswordIsBlocked() {
    for (int i = 0; i < 5; i++) {
      assertThrows(
          IllegalArgumentException.class,
          () -> service.atualizarPerfil(1L, "Nome", NOVA, "wrong-current-password", null));
    }
    var bloqueio =
        assertThrows(
            IllegalArgumentException.class,
            () -> service.atualizarPerfil(1L, "Nome", NOVA, ORIGINAL, null));
    assertTrue(bloqueio.getMessage().startsWith("Muitas tentativas"));
    assertTrue(encoder.matches(ORIGINAL, user.getSenha()));
  }

  @Test
  void passwordChangeExpiresOtherSessionsOnly() {
    UserDetails principal = User.withUsername(user.getEmail()).password("x").roles("CLIENTE").build();
    sessions.registerNewSession("atual", principal);
    sessions.registerNewSession("outro-dispositivo", principal);
    UserDetails outroUsuario = User.withUsername("outra@example.test").password("x").roles("CLIENTE").build();
    sessions.registerNewSession("outra-conta", outroUsuario);

    service.atualizarPerfil(1L, "Nome", NOVA, ORIGINAL, "atual");

    assertFalse(sessions.getSessionInformation("atual").isExpired());
    assertTrue(sessions.getSessionInformation("outro-dispositivo").isExpired());
    assertFalse(sessions.getSessionInformation("outra-conta").isExpired());
  }

  @Test
  void nameOnlyUpdateKeepsOtherSessions() {
    UserDetails principal = User.withUsername(user.getEmail()).password("x").roles("CLIENTE").build();
    sessions.registerNewSession("outro-dispositivo", principal);
    service.atualizarPerfil(1L, "Nome", null, null, "atual");
    assertFalse(sessions.getSessionInformation("outro-dispositivo").isExpired());
  }

  @org.junit.jupiter.api.Test
  void passwordNeedsLettersNumbersAndASpecialCharacter() {
    for (String fraca : new String[] {"abcdefgh", "abc12345", "abc!@#$%", "12345!@#", "ab1!", "senha 123"})
      assertEquals(UsuarioService.REGRA_SENHA,
          org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
              () -> UsuarioService.validarSenha(fraca)).getMessage(), fraca);
    UsuarioService.validarSenha("abc123!x");
    UsuarioService.validarSenha("Ção-forte-2026");
    org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
        () -> UsuarioService.validarSenha("a1!" + "x".repeat(70)));
  }
}
