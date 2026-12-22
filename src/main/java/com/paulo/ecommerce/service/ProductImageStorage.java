package com.paulo.ecommerce.service;

import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductImageStorage {
  @Value("${app.storage-dir:./storage}")
  private String directory;

  @Value("${app.uploads.enabled:true}")
  private boolean enabled;

  public String save(MultipartFile file) throws IOException {
    return "/media/products/" + gravar(file, "products");
  }

  public Path caminho(String pasta, String nome) {
    return Paths.get(directory, pasta).toAbsolutePath().normalize().resolve(nome);
  }

  /** Regrava a imagem (o que descarta metadados como a localização da foto) e devolve o nome do arquivo. */
  public String gravar(MultipartFile file, String pasta) throws IOException {
    if (!enabled)
      throw new IllegalStateException(
          "Uploads desativados neste ambiente. Configure armazenamento persistente.");
    if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024)
      throw new IllegalArgumentException("Envie uma imagem JPG ou PNG de até 5 MB.");
    try (var input = ImageIO.createImageInputStream(file.getInputStream())) {
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw new IllegalArgumentException("Imagem inválida.");
      var reader = readers.next();
      try {
        reader.setInput(input);
        String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
        if (!format.equals("jpeg") && !format.equals("png"))
          throw new IllegalArgumentException("Use JPG ou PNG.");
        if ((long) reader.getWidth(0) * reader.getHeight(0) > 20000000)
          throw new IllegalArgumentException("A resolução da imagem é muito grande.");
        java.awt.image.BufferedImage lida;
        try {
          lida = reader.read(0);
        } catch (javax.imageio.IIOException e) {
          throw new IllegalArgumentException("Imagem inválida ou corrompida. Tente outra foto.");
        }
        var image = reduzir(lida);
        String name = java.util.UUID.randomUUID() + "." + (format.equals("jpeg") ? "jpg" : "png");
        Path root = Paths.get(directory, pasta).toAbsolutePath().normalize();
        Files.createDirectories(root);
        if (!ImageIO.write(image, format, root.resolve(name).toFile()))
          throw new IOException("Não foi possível salvar a imagem.");
        return name;
      } finally {
        reader.dispose();
      }
    }
  }

  /**
   * Foto de perfil (etapa D4): recorta o centro em quadrado e reduz para {@code lado} px. Sempre regravada em JPG
   * (sem transparência nem metadados). Devolve o nome do arquivo.
   */
  public String gravarQuadrado(MultipartFile file, String pasta, int lado) throws IOException {
    String nome = gravar(file, pasta);
    Path arquivo = caminho(pasta, nome);
    try {
      var original = ImageIO.read(arquivo.toFile());
      int menor = Math.min(original.getWidth(), original.getHeight());
      var recorte = original.getSubimage((original.getWidth() - menor) / 2, (original.getHeight() - menor) / 2, menor, menor);
      int destino = Math.min(lado, menor);
      var quadrado = new java.awt.image.BufferedImage(destino, destino, java.awt.image.BufferedImage.TYPE_INT_RGB);
      var g = quadrado.createGraphics();
      try {
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, destino, destino);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(recorte, 0, 0, destino, destino, null);
      } finally {
        g.dispose();
      }
      String jpg = java.util.UUID.randomUUID() + ".jpg";
      if (!ImageIO.write(quadrado, "jpeg", caminho(pasta, jpg).toFile())) throw new IOException("Não foi possível salvar a imagem.");
      return jpg;
    } finally {
      Files.deleteIfExists(arquivo);
    }
  }

  /** Lado maior das fotos guardadas: suficiente para a página do produto em tela de alta densidade. */
  static final int LADO_MAXIMO = 1600;

  /** Foto maior que {@link #LADO_MAXIMO} é reduzida na proporção; menor fica como está. */
  static java.awt.image.BufferedImage reduzir(java.awt.image.BufferedImage original) {
    int largura = original.getWidth(), altura = original.getHeight(), maior = Math.max(largura, altura);
    if (maior <= LADO_MAXIMO) return original;
    double escala = (double) LADO_MAXIMO / maior;
    int novaLargura = Math.max(1, (int) Math.round(largura * escala)), novaAltura = Math.max(1, (int) Math.round(altura * escala));
    int tipo = original.getColorModel().hasAlpha() ? java.awt.image.BufferedImage.TYPE_INT_ARGB : java.awt.image.BufferedImage.TYPE_INT_RGB;
    var reduzida = new java.awt.image.BufferedImage(novaLargura, novaAltura, tipo);
    var g = reduzida.createGraphics();
    try {
      g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(original, 0, 0, novaLargura, novaAltura, null);
    } finally {
      g.dispose();
    }
    return reduzida;
  }
}
