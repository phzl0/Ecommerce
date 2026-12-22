package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Curva de XP e novos valores das missões (decidido em 21/12/2026).
 *
 * <ul>
 *   <li>{@code passe_temporadas.xp_niveis}: XP de cada nível, crescente; vazio = todo nível pede xp_por_nivel.
 *   <li>Temporadas ainda não encerradas passam a pedir 600.000 XP para 30 níveis (20.000 de média), com a
 *       curva gerada aqui (cópia da fórmula de {@code CurvaXp.gerar} na data desta migração); o nível
 *       guardado de cada conta é recalculado.
 *   <li>Missões dessas temporadas: grátis somam ~10 mil por dia, 40 mil por semana e 150 mil no mês; as quatro
 *       Premium antigas saem (desativadas) e a loja cria as cinco novas na subida.
 *   <li>{@code passe_missoes_template.lendaria}: só visual.
 * </ul>
 */
public class V58__Curva_xp_e_missoes extends BaseJavaMigration {
  private static final Object[][] XP_MISSOES = {
      {"daily-checkin", 2000}, {"daily-view-products", 2000}, {"daily-add-cart", 1500},
      {"daily-view-five", 3000}, {"daily-favorite", 1500},
      {"weekly-approved-order", 12000}, {"weekly-review", 9000}, {"weekly-view-ten", 7000},
      {"weekly-checkin-three", 7000}, {"weekly-streak-three", 5000},
      {"monthly-approved-orders", 40000}, {"monthly-checkin-ten", 25000}, {"monthly-view-twenty", 20000},
      {"monthly-reviews-two", 25000}, {"monthly-streak-seven", 25000}, {"special-profile", 10000},
      {"special-email", 5000}};
  private static final String[] PREMIUM_ANTIGAS = {"premium-checkin", "premium-explorar", "premium-planejar", "premium-vitrine"};

  @Override
  public void migrate(Context context) throws Exception {
    var c = context.getConnection();
    try (var s = c.createStatement()) {
      s.execute("alter table passe_temporadas add column xp_niveis varchar(1000)");
      s.execute("alter table passe_missoes_template add column lendaria boolean default false not null");
    }
    var temporadas = new java.util.ArrayList<long[]>();
    try (var q = c.prepareStatement("select id, total_niveis from passe_temporadas where fim_em >= current_date");
        var r = q.executeQuery()) {
      while (r.next()) temporadas.add(new long[] {r.getLong(1), r.getInt(2)});
    }
    for (long[] t : temporadas) {
      int niveis = (int) Math.max(1, Math.min(100, t[1]));
      int[] curva = curva(niveis, niveis * 20_000);
      StringBuilder texto = new StringBuilder();
      for (int v : curva) texto.append(texto.length() == 0 ? "" : ",").append(v);
      try (var u = c.prepareStatement("update passe_temporadas set xp_niveis = ?, xp_por_nivel = 20000 where id = ?")) {
        u.setString(1, texto.toString());
        u.setLong(2, t[0]);
        u.executeUpdate();
      }
      recalcularNiveis(c, t[0], curva);
      for (Object[] m : XP_MISSOES) {
        try (var u = c.prepareStatement("update passe_missoes_template set xp_recompensa = ? where temporada_id = ? and codigo = ?")) {
          u.setInt(1, (Integer) m[1]);
          u.setLong(2, t[0]);
          u.setString(3, (String) m[0]);
          u.executeUpdate();
        }
      }
      for (String codigo : PREMIUM_ANTIGAS) {
        try (var u = c.prepareStatement("update passe_missoes_template set ativa = false where temporada_id = ? and codigo = ?")) {
          u.setLong(1, t[0]);
          u.setString(2, codigo);
          u.executeUpdate();
        }
      }
    }
  }

  private static void recalcularNiveis(java.sql.Connection c, long temporada, int[] curva) throws Exception {
    var contas = new java.util.ArrayList<long[]>();
    try (var q = c.prepareStatement("select id, xp_total from passe_progresso_usuarios where temporada_id = ?")) {
      q.setLong(1, temporada);
      try (var r = q.executeQuery()) {
        while (r.next()) contas.add(new long[] {r.getLong(1), r.getInt(2)});
      }
    }
    for (long[] conta : contas) {
      int nivel = 0;
      long soma = 0;
      for (int v : curva) {
        soma += v;
        if (conta[1] >= soma) nivel++;
        else break;
      }
      try (var u = c.prepareStatement("update passe_progresso_usuarios set nivel_atual = ? where id = ?")) {
        u.setInt(1, Math.max(1, nivel));
        u.setLong(2, conta[0]);
        u.executeUpdate();
      }
    }
  }

  /** Cópia congelada de CurvaXp.gerar (5.000 no nível 1, expoente 1,2, centenas, sobra no último). */
  private static int[] curva(int niveis, int total) {
    int base = Math.min(5_000, total / niveis);
    double soma = 0;
    for (int k = 0; k < niveis; k++) soma += Math.pow(k, 1.2);
    double fator = soma == 0 ? 0 : (total - (double) base * niveis) / soma;
    int[] xp = new int[niveis];
    long somados = 0;
    for (int k = 0; k < niveis; k++) {
      xp[k] = Math.max(1, (int) Math.round((base + fator * Math.pow(k, 1.2)) / 100.0) * 100);
      somados += xp[k];
    }
    xp[niveis - 1] = (int) Math.max(1, xp[niveis - 1] + (total - somados));
    return xp;
  }
}
