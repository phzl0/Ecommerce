package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Funções da equipe no admin (Operação, Atendimento e Catálogo, além do dono). A regra antiga de
 * usuarios.role não tem nome fixo (o PostgreSQL e o H2 dão nomes diferentes), então é achada pelo texto.
 */
public class V42__Papeis_equipe extends BaseJavaMigration {
  @Override
  public void migrate(Context context) throws Exception {
    var connection = context.getConnection();
    var regras = new java.util.ArrayList<String>();
    try (var query = connection.createStatement();
         var rows = query.executeQuery("""
             select tc.constraint_name from information_schema.table_constraints tc
             join information_schema.check_constraints cc
               on cc.constraint_name = tc.constraint_name and cc.constraint_schema = tc.constraint_schema
             where lower(tc.table_name) = 'usuarios' and tc.constraint_type = 'CHECK'
               and tc.table_schema = current_schema() and upper(cc.check_clause) like '%CLIENTE%'
             """)) {
      while (rows.next()) regras.add(rows.getString(1));
    }
    try (var sql = connection.createStatement()) {
      for (String nome : regras) {
        sql.execute("alter table usuarios drop constraint \"" + nome.replace("\"", "\"\"") + "\"");
      }
      sql.execute("""
          alter table usuarios add constraint ck_usuarios_role
            check (role in ('ADMIN','CLIENTE','OPERACAO','ATENDIMENTO','CATALOGO'))
          """);
    }
  }
}
