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
        var image = reduzir(reader.read(0));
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
