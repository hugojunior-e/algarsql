package br.algarsql.utils;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import br.algarsql.to.DBRecord;

public class TDBPosgreSql extends DATABASE {
  public static final String C_POSTGRESQL_LISTSESSIONS = """
        SELECT * 
          FROM PG_STAT_ACTIVITY 
         WHERE USENAME IS NOT NULL
           and (CASE WHEN STATE = 'idle' THEN 'INACTIVE' ELSE 'ACTIVE' END) LIKE '<STATUS>'
        ORDER BY USENAME
  """;
  public static final String C_POSTGRESQL_TREE = """
        WITH xxx AS
        (
            SELECT table_schema AS "OWNER",
                  table_name    AS "OBJECT_NAME",
                  replace(table_type,'BASE TABLE','TABLE')   AS "OBJECT_TYPE"
            FROM information_schema.tables
            WHERE table_type  IN('BASE TABLE','VIEW' )

            UNION ALL

            SELECT routine_schema AS "OWNER",
                  routine_name    AS "OBJECT_NAME",
                  routine_type    AS "OBJECT_TYPE"
            FROM information_schema.routines

            UNION ALL

            SELECT trigger_schema AS "OWNER",
                  trigger_name    AS "OBJECT_NAME",
                  'TRIGGER'       AS "OBJECT_TYPE"
            FROM information_schema.triggers
        )
        SELECT *
        FROM xxx
        WHERE UPPER("OBJECT_NAME") LIKE UPPER('<1>')
        ORDER BY "OWNER", "OBJECT_TYPE", "OBJECT_NAME"
      """; 

  public static final String C_POSTGRESQL_TABLE_DESCRIBE_COLS = """
        SELECT
            ordinal_position,
            column_name,
            data_type,
            is_nullable,
            column_default,
            character_maximum_length,
            numeric_precision,
            numeric_scale,
            udt_name
        FROM information_schema.columns
        WHERE upper(table_schema) like upper( '%s' )
          AND upper(table_name) = upper( '%s' )
        ORDER BY ordinal_position
      """;

  public static final String C_POSTGRESQL_TABLE_DESCRIBE_INDEXES = """
        SELECT
            indexname AS index_name,
            indexdef AS index_definition
        FROM pg_indexes
        WHERE upper(schemaname) like upper('%s')
          AND upper(tablename) = upper('%s')
        ORDER BY indexname
      """;

  public static final String C_POSTGRESQL_TABLE_DESCRIBE_TRIGGERS = """
        SELECT
            trigger_name,
            event_manipulation,
            action_timing,
            action_statement
        FROM information_schema.triggers
        WHERE upper( trigger_schema ) like upper('%s')
          AND upper( event_object_table ) = upper('%s')
        ORDER BY trigger_name
      """;

  public static final String C_POSTGRESQL_TABLE_DESCRIBE_PROP = """
        SELECT
            n.nspname AS owner,
            c.relname AS table_name,
            c.relkind AS relation_type,
            pg_catalog.pg_get_userbyid(c.relowner) AS owner_name,
            pg_catalog.pg_size_pretty(pg_catalog.pg_relation_size(c.oid)) AS table_size,
            pg_catalog.pg_size_pretty(pg_catalog.pg_total_relation_size(c.oid)) AS total_size,
            c.reltuples AS estimated_rows,
            obj_description(c.oid, 'pg_class') AS table_comment
        FROM pg_catalog.pg_class c
        JOIN pg_catalog.pg_namespace n
          ON n.oid = c.relnamespace
        WHERE upper(n.nspname) like upper( '%s' )
          AND upper(c.relname) = upper('%s')
          AND c.relkind IN ('r', 'p')
      """;




    @Override
    protected void pingConnection() {
       
    }

    @Override
    public void afterConnect() throws Exception {
        getDBConnection().setAutoCommit(true);
        getDBConnection().createStatement().execute("SET application_name = 'ALGAR SQL'");
    }

    @Override
    public void executeStatementBySecurity(String p_sql, boolean logger, List<DBRecord> p_bind_values) throws Exception{
        throw new UnsupportedOperationException("Unimplemented method 'executeStatement'");
    }


    @Override
    public String extractDDL(String owner, String type, String name) {

        String sql;
        String tipo = type.toUpperCase();

        switch (tipo) {

            case "VIEW":
            case "MATERIALIZED VIEW":
                sql = """
                    SELECT
                        'CREATE ' ||
                        CASE WHEN c.relkind = 'm'
                            THEN 'MATERIALIZED VIEW '
                            ELSE 'OR REPLACE VIEW '
                        END ||
                        quote_ident(n.nspname) || '.' ||
                        quote_ident(c.relname) ||
                        ' AS ' || pg_get_viewdef(c.oid, true)
                    FROM pg_class c
                    JOIN pg_namespace n
                    ON n.oid = c.relnamespace
                    WHERE n.nspname = ?
                    AND c.relname = ?
                    AND c.relkind = ?
                    """;
                break;

            case "FUNCTION":
                sql = """
                    SELECT pg_get_functiondef(p.oid)
                    FROM pg_proc p
                    JOIN pg_namespace n
                    ON n.oid = p.pronamespace
                    WHERE n.nspname = ?
                    AND p.proname = ?
                    AND p.proisagg = false
                    AND p.proiswindow = false
                    ORDER BY p.oid
                    LIMIT 1
                    """;
                break;

            case "BASE TABLE":
            case "TABLE":
                sql = """
                    SELECT
                        'CREATE TABLE ' ||
                        quote_ident(n.nspname) || '.' ||
                        quote_ident(c.relname) || E' (\\n' ||
                        string_agg(
                            '    ' || quote_ident(a.attname) || ' ' ||
                            pg_catalog.format_type(
                                a.atttypid, a.atttypmod
                            ) ||
                            CASE WHEN a.attnotnull
                                THEN ' NOT NULL'
                                ELSE ''
                            END,
                            E',\\n'
                            ORDER BY a.attnum
                        ) ||
                        E'\\n);'
                    FROM pg_class c
                    JOIN pg_namespace n
                    ON n.oid = c.relnamespace
                    JOIN pg_attribute a
                    ON a.attrelid = c.oid
                    WHERE n.nspname = ?
                    AND c.relname = ?
                    AND c.relkind = 'r'
                    AND a.attnum > 0
                    AND NOT a.attisdropped
                    GROUP BY n.nspname, c.relname
                    """;
                break;

            default:
                return "Tipo de objeto não suportado: " + type;
        }

        try (PreparedStatement ps1 = getDBConnection().prepareStatement(sql)) {

            ps1.setString(1, owner);
            ps1.setString(2, name);

            if (tipo.equals("VIEW")) {
                ps1.setString(3, "v");
            } else if (tipo.equals("MATERIALIZED VIEW")) {
                ps1.setString(3, "m");
            }

            try (ResultSet rs2 = ps1.executeQuery()) {
                if (rs2.next()) {
                    return rs2.getString(1);
                }
            }

            return null;

        } catch (SQLException e) {
            return e.toString();
        }
    }

    @Override
    public String createProcedureTest(String object_owner, String package_name, String object_name) {
        return "Unimplemented method 'PROCEDURE'";
    }



    @Override
    public String describeTable(String object_owner, String object_name) {
        if (object_owner == null || object_owner.isBlank()
                || object_name == null || object_name.isBlank()) {
            return "Erro: owner e name são obrigatórios.";
        }

        String owner = sqlLiteral(object_owner.trim());
        String name = sqlLiteral(object_name.trim());
        StringBuilder ret = new StringBuilder();

        String sql = String.format(C_POSTGRESQL_TABLE_DESCRIBE_COLS, owner, name);
        executeSelect(sql, false, FETCH_ALL);
        ret.append("<h3>Table Columns</h3>");
        ret.append(Utils.htmlTable(col_names, col_data));

        sql = String.format(C_POSTGRESQL_TABLE_DESCRIBE_INDEXES, owner, name);
        executeSelect(sql, false, FETCH_ALL);
        ret.append("<h3>Table Indexes</h3>");
        ret.append(Utils.htmlTable(col_names, col_data));

        sql = String.format(C_POSTGRESQL_TABLE_DESCRIBE_TRIGGERS, owner, name);
        executeSelect(sql, false, FETCH_ALL);
        ret.append("<h3>Table Triggers</h3>");
        ret.append(Utils.htmlTable(col_names, col_data));

        sql = String.format(C_POSTGRESQL_TABLE_DESCRIBE_PROP, owner, name);
        executeSelect(sql, false, FETCH_ALL);

        List<Map<String, Object>> colProp = new ArrayList<>();
        for (Map<String, Object> row : col_data) {
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                Map<String, Object> property = new HashMap<>();
                property.put("Property", entry.getKey());
                property.put("Value", entry.getValue());
                colProp.add(property);
            }
        }

        ret.append("<h3>Table Properties</h3>");
        ret.append(Utils.htmlTable(List.of("Property", "Value"), colProp));

        return ret.toString();
    }

    private String sqlLiteral(String value) {
        return value.replace("'", "''");
    }


    @Override
    public void treeObjects() {
        global_tree_str = "";
        global_tree_tables.clear();
        global_tree_users.clear();

        StringBuilder treeBuilder = new StringBuilder();
        Set<String> users = new TreeSet<>();

        this.executeSelect(C_POSTGRESQL_TREE.replace("<1>", "%"),false, FETCH_ALL);

        for ( Map<String, Object> info : this.col_data ) {
            String owner = info.get("OWNER").toString();
            String objectType = info.get("OBJECT_TYPE").toString();
            String objectName = info.get("OBJECT_NAME").toString();                

            treeBuilder.append(owner)
                    .append('|')
                    .append(objectType)
                    .append('|')
                    .append(objectName)
                    .append('\n');

            if ("TABLE".equals(objectType)
                    || "VIEW".equals(objectType)) {
                global_tree_tables.add(objectName.toUpperCase());

                if (owner != null) {
                    users.add(owner);
                }
            }
        }

        global_tree_str = treeBuilder.toString();
        global_tree_users = new ArrayList<>(users);
    }


    // =========================================================================
    // executeExplain
    // =========================================================================


    @Override
    public String executeExplain(String p_sql) {
        StringBuilder ret = new StringBuilder();
        try {
            String sql = "EXPLAIN " + p_sql.trim();

            try (PreparedStatement ps = getDBConnection().prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {

                ResultSetMetaData md = rs.getMetaData();
                int columns = md.getColumnCount();

                while (rs.next()) {
                    for (int i = 1; i <= columns; i++) {
                        if (i > 1) {
                            ret.append(" | ");
                        }
                        ret.append(md.getColumnLabel(i))
                        .append(": ")
                        .append(rs.getString(i));
                    }
                    ret.append('\n');
                }
            }

        } catch (SQLException e) {
            return e.toString();
        }
        return ret.toString().trim();
    }


    // =========================================================================
    // allErrors
    // =========================================================================

    @Override
    public void allErrors(String object_owner, String object_name) {
        this.prepareVars("",false, null);
    }


    // =========================================================================
    // findObject
    // =========================================================================

    @Override
    public void findObject(String object_name, String code_text) {
        String sql = C_POSTGRESQL_TREE.replaceAll("<1>", object_name);
        this.executeSelect(sql, false, FETCH_ALL);        
    }

    // =========================================================================
    // filterTableColumns
    // =========================================================================    
    
    @Override
    public void filterTableColumns(String type_object, String type_filter) {
        this.prepareVars("",false, null);
    }

    // =========================================================================
    // selectBySecurity
    // =========================================================================   

    @Override
    public ResultSet executeSelectBySecurity(String sql) throws Exception {
        throw new UnsupportedOperationException("Unimplemented method 'executeSelectBySecurity'");
    }

    // =========================================================================
    // createBinaryObject
    // =========================================================================

    @Override
    public Object createBinaryObject(Object data, boolean is_blob) throws Exception {
        throw new UnsupportedOperationException("Unimplemented method 'createBinaryObject'");
    }

    // =========================================================================
    // stopExecution
    // =========================================================================

    @Override
    public void stopExecution() {
        try {
            getPreparedStatement().cancel();                    
        } catch(Exception ex) {
            ex.printStackTrace();
        }
    }
        
    // =========================================================================
    // afterExecuteStatement
    // =========================================================================

    @Override
    public void afterExecuteStatement() throws Exception {
        
    }    

    // =========================================================================
    // enableDbmsOutput
    // =========================================================================

    @Override
    public void enableDbmsOutput(boolean status) throws Exception {
    }    

    // =========================================================================
    // listSessions
    // =========================================================================    
    @Override
    public void listSessions(String status) throws Exception {
        this.executeSelect(C_POSTGRESQL_LISTSESSIONS.replaceAll("<STATUS>", status), false, FETCH_ALL);
    }    

}
