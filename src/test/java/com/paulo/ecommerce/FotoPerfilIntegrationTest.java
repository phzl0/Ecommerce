package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.ProductImageStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/** Etapa D4: foto de perfil recortada em quadrado, vista só pelo dono e apagada ao trocar ou remover. */
@SpringBootTest @AutoConfigureMockMvc
class FotoPerfilIntegrationTest {
  @Autowired UsuarioRepository usuarios;
  @Autowired ProductImageStorage imagens;
  @Autowired MockMvc mvc;

  private Usuario usuario() {
    var u = new Usuario(); u.setNome("Fábio Foto"); u.setEmail("foto-" + UUID.randomUUID() + "@example.test"); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private static MockMultipartFile png(int largura, int altura) throws Exception {
    var img = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
    var saida = new ByteArrayOutputStream();
    ImageIO.write(img, "png", saida);
    return new MockMultipartFile("foto", "foto.png", "image/png", saida.toByteArray());
  }

  @Test
  void photoIsCroppedSquareOnlyTheOwnerSeesItAndOldFilesAreDeleted() throws Exception {
    var ana = usuario();
    var bia = usuario();
    var dono = user(ana.getEmail()).roles("CLIENTE");

    mvc.perform(get("/api/account/avatar").with(dono)).andExpect(status().isNotFound());
    mvc.perform(multipart("/api/account/avatar").file(png(800, 400)).with(dono).with(csrf()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.fotoPerfil").isNotEmpty());
    String primeira = usuarios.findById(ana.getId()).orElseThrow().getFotoPerfil();
    assertTrue(primeira.endsWith(".jpg"));

    var bytes = mvc.perform(get("/api/account/avatar").with(dono)).andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("private")))
        .andReturn().getResponse().getContentAsByteArray();
    var foto = ImageIO.read(new ByteArrayInputStream(bytes));
    assertEquals(256, foto.getWidth());
    assertEquals(256, foto.getHeight());
    mvc.perform(get("/api/auth/me").with(dono)).andExpect(jsonPath("$.fotoPerfil").value(primeira.substring(0, 8)));

    // Outra conta só alcança a própria foto (que não existe); sem login, nada.
    mvc.perform(get("/api/account/avatar").with(user(bia.getEmail()).roles("CLIENTE"))).andExpect(status().isNotFound());
    mvc.perform(get("/api/account/avatar")).andExpect(status().is4xxClientError());

    // Arquivo que não é imagem é recusado.
    mvc.perform(multipart("/api/account/avatar").file(new MockMultipartFile("foto", "x.png", "image/png", "nada".getBytes()))
        .with(dono).with(csrf())).andExpect(status().isBadRequest());

    // PNG com cabeçalho certo e dados corrompidos: recusado com mensagem, não erro 500.
    var bom = png(10, 10).getBytes();
    bom[bom.length - 20] ^= 0x55;
    mvc.perform(multipart("/api/account/avatar").file(new MockMultipartFile("foto", "c.png", "image/png", bom)).with(dono).with(csrf()))
        .andExpect(status().isBadRequest());

    // Trocar apaga o arquivo antigo; remover apaga o atual.
    mvc.perform(multipart("/api/account/avatar").file(png(100, 300)).with(dono).with(csrf())).andExpect(status().isOk());
    String segunda = usuarios.findById(ana.getId()).orElseThrow().getFotoPerfil();
    assertFalse(Files.exists(imagens.caminho("perfis", primeira)));
    assertTrue(Files.exists(imagens.caminho("perfis", segunda)));
    var pequena = ImageIO.read(new ByteArrayInputStream(mvc.perform(get("/api/account/avatar").with(dono)).andReturn().getResponse().getContentAsByteArray()));
    assertEquals(100, pequena.getWidth()); // menor que 256: não aumenta
    assertEquals(100, pequena.getHeight());

    mvc.perform(delete("/api/account/avatar").with(dono).with(csrf())).andExpect(status().isNoContent());
    assertNull(usuarios.findById(ana.getId()).orElseThrow().getFotoPerfil());
    assertFalse(Files.exists(imagens.caminho("perfis", segunda)));
    mvc.perform(get("/api/account/avatar").with(dono)).andExpect(status().isNotFound());
  }
}
