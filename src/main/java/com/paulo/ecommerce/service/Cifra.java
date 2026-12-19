package com.paulo.ecommerce.service;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Criptografia dos dados sensíveis guardados no banco (CPF, códigos e arquivos digitais vendidos).
 *
 * <p>AES-256-GCM com nonce aleatório de 96 bits: cifra e autentica, então um valor adulterado no banco
 * não é aceito. O contexto (ex.: "cpf") entra como dado associado: um valor copiado de uma coluna para
 * outra também não abre. Para busca e unicidade usa-se {@link #indice}, um HMAC-SHA256 com chave
 * própria (o mesmo valor dá sempre o mesmo índice, mas o índice não revela o valor sem a chave).
 *
 * <p>A chave mestra vem de {@code APP_CRIPTO_CHAVE} (32 bytes em Base64). Dela saem duas chaves
 * separadas, uma para cifrar e outra para os índices. Sem a variável: em produção a loja não sobe;
 * no ambiente local é criada uma chave no diretório de arquivos, só para desenvolvimento.
 * Valores antigos, gravados antes da criptografia, não têm o prefixo e são lidos como estão até a
 * {@code CriptografiaLegado} cifrá-los.
 */
@Component
public class Cifra {
  private static final Logger log = LoggerFactory.getLogger(Cifra.class);
  static final String PREFIXO = "v1:";
  private static final byte[] PREFIXO_BYTES = "LCv1".getBytes(StandardCharsets.US_ASCII);
  private static final int NONCE = 12, TAG_BITS = 128;
  private static final SecureRandom RANDOM = new SecureRandom();

  private final SecretKeySpec cifrar;
  private final SecretKeySpec indexar;

  public Cifra(@Value("${app.cripto.chave:}") String chave, @Value("${app.storage-dir:./storage}") String pasta,
      Environment ambiente) {
    byte[] mestra = chave == null || chave.isBlank() ? chaveLocal(ambiente, Path.of(pasta)) : decodificar(chave);
    cifrar = new SecretKeySpec(derivar(mestra, "level-cifra-v1"), "AES");
    indexar = new SecretKeySpec(derivar(mestra, "level-indice-v1"), "HmacSHA256");
    Arrays.fill(mestra, (byte) 0);
  }

  /** Texto cifrado com prefixo de versão; null continua null. */
  public String cifrar(String contexto, String valor) {
    if (valor == null) return null;
    return PREFIXO + Base64.getEncoder().encodeToString(cifrarBytes(contexto, valor.getBytes(StandardCharsets.UTF_8)));
  }

  public String decifrar(String contexto, String valor) {
    if (valor == null || !valor.startsWith(PREFIXO)) return valor;
    return new String(decifrarBytes(contexto, Base64.getDecoder().decode(valor.substring(PREFIXO.length()))),
        StandardCharsets.UTF_8);
  }

  public static boolean cifrado(String valor) {
    return valor != null && valor.startsWith(PREFIXO);
  }

  /** Arquivo cifrado: marcador "LCv1" seguido de nonce, conteúdo e etiqueta de autenticação. */
  public byte[] cifrarArquivo(String contexto, byte[] dados) {
    if (dados == null) return null;
    byte[] corpo = cifrarBytes(contexto, dados);
    return ByteBuffer.allocate(PREFIXO_BYTES.length + corpo.length).put(PREFIXO_BYTES).put(corpo).array();
  }

  public byte[] decifrarArquivo(String contexto, byte[] dados) {
    if (!cifrado(dados)) return dados;
    return decifrarBytes(contexto, Arrays.copyOfRange(dados, PREFIXO_BYTES.length, dados.length));
  }

  public static boolean cifrado(byte[] dados) {
    return dados != null && dados.length > PREFIXO_BYTES.length + NONCE
        && Arrays.equals(dados, 0, PREFIXO_BYTES.length, PREFIXO_BYTES, 0, PREFIXO_BYTES.length);
  }

  /** Índice determinístico (hex, 64 caracteres) para procurar e garantir unicidade sem guardar o valor. */
  public String indice(String contexto, String valor) {
    if (valor == null) return null;
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(indexar);
      mac.update((contexto + "\0").getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(mac.doFinal(valor.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException erro) {
      throw new IllegalStateException(erro);
    }
  }

  private byte[] cifrarBytes(String contexto, byte[] dados) {
    try {
      byte[] nonce = new byte[NONCE];
      RANDOM.nextBytes(nonce);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.ENCRYPT_MODE, cifrar, new GCMParameterSpec(TAG_BITS, nonce));
      c.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
      byte[] cifrado = c.doFinal(dados);
      return ByteBuffer.allocate(NONCE + cifrado.length).put(nonce).put(cifrado).array();
    } catch (GeneralSecurityException erro) {
      throw new IllegalStateException("Falha ao cifrar.", erro);
    }
  }

  private byte[] decifrarBytes(String contexto, byte[] dados) {
    try {
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.DECRYPT_MODE, cifrar, new GCMParameterSpec(TAG_BITS, dados, 0, NONCE));
      c.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
      return c.doFinal(dados, NONCE, dados.length - NONCE);
    } catch (GeneralSecurityException erro) {
      // Chave errada ou dado adulterado: nunca devolver lixo.
      throw new IllegalStateException("Não foi possível abrir um dado cifrado (chave diferente ou dado alterado).");
    }
  }

  private static byte[] derivar(byte[] mestra, String finalidade) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(mestra, "HmacSHA256"));
      return mac.doFinal(finalidade.getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException erro) {
      throw new IllegalStateException(erro);
    }
  }

  private static byte[] decodificar(String chave) {
    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(chave.strip());
    } catch (IllegalArgumentException erro) {
      throw new IllegalStateException("APP_CRIPTO_CHAVE precisa estar em Base64.");
    }
    if (bytes.length != 32) throw new IllegalStateException("APP_CRIPTO_CHAVE precisa ter 32 bytes (Base64 de 44 caracteres).");
    return bytes;
  }

  /** Só fora de produção: chave criada uma vez e guardada no diretório de arquivos do app. */
  private static byte[] chaveLocal(Environment ambiente, Path pasta) {
    if (ambiente.acceptsProfiles(Profiles.of("prod")))
      throw new IllegalStateException("Defina APP_CRIPTO_CHAVE (32 bytes em Base64) antes de subir em produção.");
    Path arquivo = pasta.resolve("chaves").resolve("cripto-local.key");
    try {
      if (Files.exists(arquivo)) return decodificar(Files.readString(arquivo));
      Files.createDirectories(arquivo.getParent());
      byte[] nova = new byte[32];
      RANDOM.nextBytes(nova);
      Files.writeString(arquivo, Base64.getEncoder().encodeToString(nova));
      try {
        Files.setPosixFilePermissions(arquivo, PosixFilePermissions.fromString("rw-------"));
      } catch (UnsupportedOperationException semPosix) {
        // Windows: segue sem ajustar a permissão.
      }
      log.warn("APP_CRIPTO_CHAVE ausente: criada uma chave local de desenvolvimento em {}.", arquivo);
      return nova;
    } catch (IOException erro) {
      throw new IllegalStateException("Não foi possível ler ou criar a chave local de criptografia.", erro);
    }
  }
}
