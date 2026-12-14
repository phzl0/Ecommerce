package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class ProfileRegressionTest {
  @Test
  void changingNamePreservesPasswordHash() {
    var repo = mock(UsuarioRepository.class);
    var encoder = new BCryptPasswordEncoder(4);
    var user = new Usuario();
    user.setId(1L);
    user.setSenha(encoder.encode("a-long-original-password"));
    String hash = user.getSenha();
    when(repo.findById(1L)).thenReturn(Optional.of(user));
    when(repo.save(user)).thenReturn(user);
    var service = new UsuarioService(repo, encoder, mock(EmailService.class));
    service.atualizarPerfil(1L, "Novo nome", null);
    assertEquals(hash, user.getSenha());
    assertTrue(encoder.matches("a-long-original-password", user.getSenha()));
    service.atualizarPerfil(1L, "Novo nome", "another-long-password-1");
    assertTrue(encoder.matches("another-long-password-1", user.getSenha()));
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
