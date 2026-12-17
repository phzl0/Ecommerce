package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** Dados sensíveis cifrados no banco, cabeçalhos de segurança e limites contra abuso. */
@SpringBootTest @AutoConfigureMockMvc
class SegurancaIntegrationTest {
  @Autowired Cifra cifra;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioService contas;
  @Autowired ClienteAdminService clientes;
  @Autowired DigitalCodigoRepository codigos;
  @Autowired DigitalArquivoRepository arquivos;
  @Autowired CriptografiaLegado legado;
  @Autowired EntityManager banco;
  @Autowired TransactionTemplate transacao;
  @Autowired MockMvc mvc;

  @Test void cipherRoundTripsAndRejectsTamperingOrTheWrongColumn() {
    String a = cifra.cifrar("teste", "529.982.247-25"), b = cifra.cifrar("teste", "529.982.247-25");
    assertTrue(a.startsWith("v1:"));
    assertNotEquals(a, b, "Cada gravação usa um nonce novo");
    assertEquals("529.982.247-25", cifra.decifrar("teste", a));
    assertThrows(IllegalStateException.class, () -> cifra.decifrar("outra-coluna", a));
    char[] adulterado = a.toCharArray();
    adulterado[10] = adulterado[10] == 'A' ? 'B' : 'A';
    assertThrows(IllegalStateException.class, () -> cifra.decifrar("teste", new String(adulterado)));
    assertEquals("texto antigo", cifra.decifrar("teste", "texto antigo"), "Valor anterior à criptografia é lido como está");
    assertEquals(cifra.indice("cpf", "1"), cifra.indice("cpf", "1"));
    assertNotEquals(cifra.indice("cpf", "1"), cifra.indice("codigo", "1"));
    byte[] arquivo = cifra.cifrarArquivo("arq", "PDF".getBytes(StandardCharsets.UTF_8));
    assertEquals("PDF", new String(cifra.decifrarArquivo("arq", arquivo), StandardCharsets.UTF_8));
  }

  @Test void productionRefusesToStartWithoutAKeyAndRejectsAShortKey() throws Exception {
    var producao = new MockEnvironment(); producao.setActiveProfiles("prod");
    var pasta = Files.createTempDirectory("cifra").toString();
    var erro = assertThrows(IllegalStateException.class, () -> new Cifra("", pasta, producao));
    assertTrue(erro.getMessage().contains("APP_CRIPTO_CHAVE"));
    assertThrows(IllegalStateException.class, () -> new Cifra("Y3VydGE=", pasta, new MockEnvironment()));
    // Local: cria a chave uma vez e reaproveita na próxima subida.
    var local = new MockEnvironment(); local.setActiveProfiles("local");
    String guardado = new Cifra("", pasta, local).cifrar("x", "segredo");
    assertEquals("segredo", new Cifra("", pasta, local).decifrar("x", guardado));
  }

  @Test void cpfIsStoredEncryptedButStillUniqueAndSearchable() {
    var u = TestCpf.titular(novo("cifra"));
    String cpf = u.getCpf();
    usuarios.saveAndFlush(u);
    Object[] linha = (Object[]) transacao.execute(t -> banco.createNativeQuery("select cpf, cpf_indice from usuarios where id = :id")
        .setParameter("id", u.getId()).getSingleResult());
    assertTrue(((String) linha[0]).startsWith("v1:"));
    assertFalse(((String) linha[0]).contains(cpf));
    assertEquals(64, ((String) linha[1]).length());
    assertEquals(cpf, usuarios.findById(u.getId()).orElseThrow().getCpf());
    // Mesmo CPF em outra conta continua barrado, e o admin acha o cliente pelo número.
    var outro = novo("cifra-dup");
    outro.setSenha("Segura#2026");
    var erro = assertThrows(IllegalArgumentException.class, () -> contas.cadastrar(outro, cpf, true, true));
    assertTrue(erro.getMessage().contains("CPF"));
    var achados = clientes.buscar(cpf.substring(0, 3) + "." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-" + cpf.substring(9), false, 0);
    assertEquals(1, achados.getTotalElements());
    assertEquals(u.getId(), achados.getContent().get(0).cliente().getId());
  }

  @Test void digitalCodesAndFilesAreEncryptedAndOldRowsAreEncryptedOnStartup() {
    var c = new DigitalCodigo(); c.produtoId = 1L; c.valor = "ABCD-EFGH-" + UUID.randomUUID(); c.hash = cifra.indice(Cifrados.CODIGO_DIGITAL, c.valor);
    codigos.saveAndFlush(c);
    String gravado = (String) transacao.execute(t -> banco.createNativeQuery("select valor from digital_codigos where id = :id")
        .setParameter("id", c.id).getSingleResult());
    assertTrue(gravado.startsWith("v1:") && !gravado.contains("ABCD"));
    assertEquals(c.valor, codigos.findById(c.id).orElseThrow().valor);

    var a = new DigitalArquivo(); a.produtoId = 1L; a.nome = "manual.pdf"; a.dados = "conteúdo secreto".getBytes(StandardCharsets.UTF_8);
    arquivos.saveAndFlush(a);
    byte[] bruto = (byte[]) transacao.execute(t -> banco.createNativeQuery("select dados from digital_arquivos where id = :id")
        .setParameter("id", a.id).getSingleResult());
    assertTrue(Cifra.cifrado(bruto));
    assertEquals("conteúdo secreto", new String(arquivos.findById(a.id).orElseThrow().dados, StandardCharsets.UTF_8));

    // Linhas gravadas antes da criptografia (texto aberto) são cifradas pela rotina de subida.
    var antigo = usuarios.saveAndFlush(novo("legado"));
    String cpfAntigo = TestCpf.novo();
    transacao.executeWithoutResult(t -> {
      banco.createNativeQuery("update usuarios set cpf = :cpf, cpf_indice = null where id = :id")
          .setParameter("cpf", cpfAntigo).setParameter("id", antigo.getId()).executeUpdate();
      banco.createNativeQuery("update digital_codigos set valor = 'CODIGO-ANTIGO-1', hash = 'sha-antigo' where id = :id")
          .setParameter("id", c.id).executeUpdate();
      banco.createNativeQuery("update digital_arquivos set dados = :d where id = :id")
          .setParameter("d", "aberto".getBytes(StandardCharsets.UTF_8)).setParameter("id", a.id).executeUpdate();
    });
    legado.run(null);
    Object[] depois = (Object[]) transacao.execute(t -> banco.createNativeQuery("select cpf, cpf_indice from usuarios where id = :id")
        .setParameter("id", antigo.getId()).getSingleResult());
    assertTrue(((String) depois[0]).startsWith("v1:"));
    assertEquals(cifra.indice(Cifrados.CPF, cpfAntigo), depois[1]);
    assertEquals(cpfAntigo, usuarios.findById(antigo.getId()).orElseThrow().getCpf());
    var codigo = codigos.findById(c.id).orElseThrow();
    assertEquals("CODIGO-ANTIGO-1", codigo.valor);
    assertEquals(cifra.indice(Cifrados.CODIGO_DIGITAL, "CODIGO-ANTIGO-1"), codigo.hash);
    assertEquals("aberto", new String(arquivos.findById(a.id).orElseThrow().dados, StandardCharsets.UTF_8));
  }

  @Test void pagesSendStrictSecurityHeaders() throws Exception {
    var resposta = mvc.perform(get("/login")).andReturn().getResponse();
    String csp = resposta.getHeader("Content-Security-Policy");
    for (String regra : new String[] {"script-src 'self'", "object-src 'none'", "base-uri 'self'", "frame-ancestors 'self'", "connect-src 'self'"})
      assertTrue(csp.contains(regra), "Falta " + regra + " em " + csp);
    assertFalse(csp.contains("unsafe-eval"));
    assertTrue(resposta.getHeader("Permissions-Policy").contains("camera=()"));
    assertEquals("same-origin", resposta.getHeader("Cross-Origin-Opener-Policy"));
    assertEquals("nosniff", resposta.getHeader("X-Content-Type-Options"));
    var csrf = mvc.perform(get("/api/auth/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    if (csrf != null) assertEquals("Lax", csrf.getAttribute("SameSite"));
  }

  @Test void cepLookupAndSignupAreRateLimitedPerConnection() throws Exception {
    int ultimo = 0;
    for (int i = 0; i <= 60; i++)
      ultimo = mvc.perform(get("/api/cep/1").with(r -> { r.setRemoteAddr("203.0.113.7"); return r; })).andReturn().getResponse().getStatus();
    assertEquals(429, ultimo);

    String corpo = "{\"nome\":\"Teste\",\"email\":\"lim-%s@example.test\",\"senha\":\"Segura#2026\",\"cpf\":\"000.000.000-00\",\"maioridade\":true,\"aceiteTermos\":true}";
    String mensagem = "";
    for (int i = 0; i <= 30; i++)
      mensagem = mvc.perform(post("/api/auth/register").with(csrf()).with(r -> { r.setRemoteAddr("203.0.113.8"); return r; })
          .contentType(MediaType.APPLICATION_JSON).content(corpo.formatted(i))).andReturn().getResponse().getContentAsString();
    assertTrue(mensagem.contains("Muitos cadastros"), mensagem);
  }

  private Usuario novo(String prefixo) {
    var u = new Usuario(); u.setNome("Pessoa Teste"); u.setEmail(prefixo + "-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test"); u.setRole(Usuario.Role.CLIENTE);
    return u;
  }
}
