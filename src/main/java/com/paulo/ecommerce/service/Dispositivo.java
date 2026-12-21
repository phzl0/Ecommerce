package com.paulo.ecommerce.service;

/** Rótulo curto do aparelho ("Chrome no Android") e IP cortado, para a segurança da conta. Sem biblioteca externa. */
public final class Dispositivo {
  private Dispositivo() {}

  public static String rotulo(String userAgent) {
    if (userAgent == null || userAgent.isBlank()) return "Aparelho não identificado";
    String ua = userAgent;
    String navegador = ua.contains("Edg/") ? "Edge" : ua.contains("OPR/") || ua.contains("Opera") ? "Opera"
        : ua.contains("SamsungBrowser") ? "Samsung Internet" : ua.contains("Firefox/") || ua.contains("FxiOS") ? "Firefox"
        : ua.contains("Chrome/") || ua.contains("CriOS") ? "Chrome" : ua.contains("Safari/") ? "Safari" : "Navegador";
    String sistema = ua.contains("Android") ? "Android" : ua.contains("iPhone") ? "iPhone" : ua.contains("iPad") ? "iPad"
        : ua.contains("Windows") ? "Windows" : ua.contains("Mac OS X") || ua.contains("Macintosh") ? "Mac"
        : ua.contains("CrOS") ? "Chromebook" : ua.contains("Linux") ? "Linux" : null;
    return sistema == null ? navegador : navegador + " no " + sistema;
  }

  /** Só o começo do IP (dois blocos no IPv4, três no IPv6): basta para reconhecer a rede sem guardar o endereço. */
  public static String ipCortado(String ip) {
    if (ip == null || ip.isBlank()) return null;
    if (ip.startsWith("127.") || ip.equals("::1") || ip.equals("0:0:0:0:0:0:0:1")) return "local"; // o próprio computador
    if (ip.contains(":")) {
      String[] partes = ip.split(":");
      if (partes.length < 3) return "IPv6";
      return partes[0] + ":" + partes[1] + ":" + partes[2] + ":…";
    }
    String[] partes = ip.split("\\.");
    return partes.length == 4 ? partes[0] + "." + partes[1] + ".*.*" : null;
  }
}
