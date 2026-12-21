package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Pontuação na casa das dezenas de milhares (decidido em 21/12/2026): todo XP e todo ponto VIP gravado
 * é multiplicado por 100, inclusive o saldo das contas, o histórico, as regras das temporadas, missões,
 * eventos, níveis VIP e a configuração. O equilíbrio do programa não muda, só a escala.
 * A regra antiga de produtos.xp_extra (0 a 10.000) não tem nome fixo e é achada pelo texto, como na V44
 * (o PostgreSQL também lista o NOT NULL como CHECK; esse fica).
 */
public class V56__Pontuacao_x100 extends BaseJavaMigration {
  private static final String[][] COLUNAS = {
      {"passe_temporadas", "xp_por_nivel"},
      {"passe_progresso_usuarios", "xp_total"},
      {"passe_xp_historico", "xp_ganho"},
      {"passe_xp_historico", "xp_estornado"},
      {"passe_missoes_template", "xp_recompensa"},
      {"itens_pedido", "xp_extra_snapshot"},
      {"vip_niveis", "pontos"},
      {"vip_movimentos", "pontos"},
      {"vip_movimentos", "pontos_estornados"},
      {"gamificacao_ajustes", "quantidade"},
      {"fidelidade_config", "pontos_por_real"},
      {"fidelidade_config", "pontos_missao"},
      {"fidelidade_config", "pontos_evento"},
      {"fidelidade_config", "bonus_primeiro_passe"},
      {"fidelidade_config", "bonus_passe_temporada"}};

  @Override
  public void migrate(Context context) throws Exception {
    var connection = context.getConnection();
    var regras = new java.util.ArrayList<String>();
    try (var query = connection.prepareStatement("""
        select tc.constraint_name from information_schema.table_constraints tc
        join information_schema.check_constraints cc
          on cc.constraint_name = tc.constraint_name and cc.constraint_schema = tc.constraint_schema
        where lower(tc.table_name) = 'produtos' and tc.constraint_type = 'CHECK'
          and tc.table_schema = current_schema() and upper(cc.check_clause) like '%XP_EXTRA%'
          and cc.check_clause like '%10000%' and upper(cc.check_clause) not like '%NOT NULL%'
        """)) {
      try (var rows = query.executeQuery()) {
        while (rows.next()) regras.add(rows.getString(1));
      }
    }
    try (var sql = connection.createStatement()) {
      for (String nome : regras)
        sql.execute("alter table produtos drop constraint \"" + nome.replace("\"", "\"\"") + "\"");
      sql.execute("update produtos set xp_extra = xp_extra * 100");
      sql.execute("alter table produtos add constraint ck_produtos_xp_extra check (xp_extra between 0 and 1000000)");
      for (String[] c : COLUNAS)
        sql.execute("update " + c[0] + " set " + c[1] + " = " + c[1] + " * 100");
      // Meta e limite juntos, para a regra "meta entre 1 e o limite" valer o tempo todo.
      sql.execute("update eventos_semanais set limite_xp = limite_xp * 100, meta_xp = meta_xp * 100");
    }
  }
}
