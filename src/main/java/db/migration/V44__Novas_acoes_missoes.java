package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Missões novas (favoritar, completar o perfil, confirmar o e-mail e sequência de dias). As regras antigas
 * de passe_eventos.acao e passe_missoes_template.acao_tipo não têm nome fixo (PostgreSQL e H2 dão nomes
 * diferentes), então são achadas pelo texto, como na V42.
 */
public class V44__Novas_acoes_missoes extends BaseJavaMigration {
  private static final String ACOES = "'CHECKIN','VIEW_PRODUCT','ADD_TO_CART','PURCHASE_APPROVED','SPEND_APPROVED_CENTS',"
      + "'REVIEW_SUBMITTED','FAVORITE_ADDED','PROFILE_COMPLETED','EMAIL_CONFIRMED','STREAK_DAYS'";

  @Override
  public void migrate(Context context) throws Exception {
    trocar(context, "passe_eventos", "acao", "ck_passe_eventos_acao");
    trocar(context, "passe_missoes_template", "acao_tipo", "ck_passe_missoes_template_acao");
  }

  private void trocar(Context context, String tabela, String coluna, String nova) throws Exception {
    var connection = context.getConnection();
    var regras = new java.util.ArrayList<String>();
    try (var query = connection.prepareStatement("""
        select tc.constraint_name from information_schema.table_constraints tc
        join information_schema.check_constraints cc
          on cc.constraint_name = tc.constraint_name and cc.constraint_schema = tc.constraint_schema
        where lower(tc.table_name) = ? and tc.constraint_type = 'CHECK'
          and tc.table_schema = current_schema() and upper(cc.check_clause) like '%REVIEW_SUBMITTED%'
        """)) {
      query.setString(1, tabela);
      try (var rows = query.executeQuery()) {
        while (rows.next()) regras.add(rows.getString(1));
      }
    }
    try (var sql = connection.createStatement()) {
      for (String nome : regras) {
        sql.execute("alter table " + tabela + " drop constraint \"" + nome.replace("\"", "\"\"") + "\"");
      }
      sql.execute("alter table " + tabela + " add constraint " + nova + " check (" + coluna + " in (" + ACOES + "))");
    }
  }
}
