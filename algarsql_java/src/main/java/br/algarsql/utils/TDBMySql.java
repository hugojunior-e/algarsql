package br.algarsql.utils;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import br.algarsql.to.DBRecord;

public class TDBMySql extends DATABASE {
    public static final String C_MYSQL_LISTSESSIONS = """
        SELECT * 
          FROM INFORMATION_SCHEMA.PROCESSLIST
         WHERE USER IS NOT NULL
           AND COMMAND <> 'Daemon'    
           AND (CASE WHEN COMMAND = 'Sleep' THEN 'ACTIVE' ELSE 'INACTIVE' END) LIKE '<STATUS>'
    """;
    
    public static final String C_MYSQL_TREE = """
                  SELECT *
                  FROM (
                      SELECT
                          TABLE_SCHEMA AS OWNER,
                          TABLE_NAME AS OBJECT_NAME,
                          'TABLE' AS OBJECT_TYPE
                      FROM information_schema.TABLES

                      UNION ALL

                      SELECT
                          ROUTINE_SCHEMA AS OWNER,
                          ROUTINE_NAME AS OBJECT_NAME,
                          ROUTINE_TYPE AS OBJECT_TYPE
                      FROM information_schema.ROUTINES

                      UNION ALL

                      SELECT
                          TRIGGER_SCHEMA AS OWNER,
                          TRIGGER_NAME AS OBJECT_NAME,
                          'TRIGGER' AS OBJECT_TYPE
                      FROM information_schema.TRIGGERS

                      UNION ALL

                      SELECT
                          EVENT_SCHEMA AS OWNER,
                          EVENT_NAME AS OBJECT_NAME,
                          'EVENT' AS OBJECT_TYPE
                      FROM information_schema.EVENTS
                  ) AS xxx
                  WHERE UPPER(OBJECT_NAME) LIKE UPPER('<1>')
                  ORDER BY OWNER, OBJECT_TYPE, OBJECT_NAME
            """;

    public static final String C_MYSQL_ALL_TAB_COLUMNS = """
            SELECT
                COLUMN_NAME AS N,
                TABLE_SCHEMA AS O,
                LPAD(
                    ROW_NUMBER() OVER (ORDER BY TABLE_SCHEMA, ORDINAL_POSITION),
                    10,
                    '0'
                ) AS I
            FROM INFORMATION_SCHEMA.COLUMNS
            WHERE upper(TABLE_NAME) = UPPER('%s')
            ORDER BY TABLE_SCHEMA, ORDINAL_POSITION
            """;

    public static final String C_MYSQL_TABLE_DESCRIBE_COLS = """
            SELECT
                COLUMN_NAME,
                ORDINAL_POSITION,
                COLUMN_DEFAULT,
                IS_NULLABLE,
                DATA_TYPE,
                CHARACTER_MAXIMUM_LENGTH,
                NUMERIC_PRECISION,
                NUMERIC_SCALE,
                COLUMN_KEY,
                EXTRA,
                COLUMN_COMMENT
            FROM INFORMATION_SCHEMA.COLUMNS
            WHERE upper(TABLE_SCHEMA) like upper('%s')
              AND upper(TABLE_NAME) = upper('%s')
            ORDER BY ORDINAL_POSITION
            """;

    public static final String C_MYSQL_TABLE_DESCRIBE_INDEXES = """
            SELECT
                INDEX_NAME,
                INDEX_TYPE,
                NON_UNIQUE,
                SEQ_IN_INDEX,
                COLUMN_NAME,
                COLLATION,
                CARDINALITY,
                NULLABLE,
                INDEX_COMMENT
            FROM INFORMATION_SCHEMA.STATISTICS
            WHERE upper(TABLE_SCHEMA) like upper('%s')
              AND upper(TABLE_NAME) = upper('%s')
            ORDER BY INDEX_NAME, SEQ_IN_INDEX
            """;

    public static final String C_MYSQL_TABLE_DESCRIBE_TRIGGERS = """
            SELECT
                TRIGGER_NAME,
                EVENT_MANIPULATION,
                EVENT_OBJECT_TABLE,
                ACTION_TIMING,
                ACTION_STATEMENT
            FROM INFORMATION_SCHEMA.TRIGGERS
            WHERE upper(TRIGGER_SCHEMA) like upper('%s')
              AND upper(EVENT_OBJECT_TABLE) = 'upper(%s')
            ORDER BY TRIGGER_NAME
            """;

    public static final String C_MYSQL_TABLE_DESCRIBE_PROP = """
            SELECT
                TABLE_SCHEMA AS OWNER,
                TABLE_NAME,
                TABLE_TYPE,
                ENGINE,
                TABLE_ROWS,
                AVG_ROW_LENGTH,
                DATA_LENGTH,
                MAX_DATA_LENGTH,
                INDEX_LENGTH,
                DATA_FREE,
                AUTO_INCREMENT,
                CREATE_TIME,
                UPDATE_TIME,
                CHECK_TIME,
                TABLE_COLLATION,
                CREATE_OPTIONS,
                TABLE_COMMENT
            FROM INFORMATION_SCHEMA.TABLES
            WHERE upper(TABLE_SCHEMA) like upper('%s')
              AND upper(TABLE_NAME) = upper('%s')
            """;


    @Override
    protected void pingConnection() {

    }

    @Override
    public void afterConnect() throws Exception {
        getDBConnection().setAutoCommit(false);
        //getDBConnection().createStatement().execute("SET SESSION program_name = 'ALGAR SQL'");
    }

    @Override
    public void executeStatementBySecurity(String p_sql, boolean logger, List<DBRecord> p_bind_values) throws Exception{
        throw new UnsupportedOperationException("Unimplemented method 'executeStatement'");
    }

    @Override
    public String extractDDL(String owner, String type, String name) {
        if (owner == null || owner.isBlank()
                || type == null || type.isBlank()
                || name == null || name.isBlank()) {
            return "Erro: owner, type e name são obrigatórios.";
        }

        String objectType = type.trim().toUpperCase(Locale.ROOT);

        // Evita inserir comandos arbitrários no SQL.
        if (!Set.of("TABLE", "VIEW", "PROCEDURE", "FUNCTION",
                "TRIGGER", "EVENT").contains(objectType)) {
            return "Erro: tipo de objeto MySQL não suportado: " + type;
        }

        String sql = "SHOW CREATE " + objectType + " `"
                + owner.replace("`", "``") + "`.`"
                + name.replace("`", "``") + "`";

        try (PreparedStatement ps = getDBConnection().prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {

            if (!rs.next()) {
                return null;
            }

            ResultSetMetaData md = rs.getMetaData();

            for (int i = 1; i <= md.getColumnCount(); i++) {
                String column = md.getColumnLabel(i);

                if (column != null
                        && column.toUpperCase(Locale.ROOT).contains("CREATE")) {
                    return rs.getString(i);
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

        String sql = String.format(C_MYSQL_TABLE_DESCRIBE_COLS, owner, name);
        executeSelect(sql, false, FETCH_ALL);
        ret.append("<h3>Table Columns</h3>");
        ret.append(Utils.htmlTable(col_names, col_data));

        sql = String.format(C_MYSQL_TABLE_DESCRIBE_INDEXES, owner, name);
        executeSelect(sql, false, FETCH_ALL);
        ret.append("<h3>Table Indexes</h3>");
        ret.append(Utils.htmlTable(col_names, col_data));

        sql = String.format(C_MYSQL_TABLE_DESCRIBE_TRIGGERS, owner, name);
        executeSelect(sql, false, FETCH_ALL);
        ret.append("<h3>Table Triggers</h3>");
        ret.append(Utils.htmlTable(col_names, col_data));

        sql = String.format(C_MYSQL_TABLE_DESCRIBE_PROP, owner, name);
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
        return value
                .replace("\\", "\\\\")
                .replace("'", "''");
    }

    @Override
    public void treeObjects() {
        global_tree_str = "";
        global_tree_tables.clear();
        global_tree_users.clear();

        StringBuilder treeBuilder = new StringBuilder();
        Set<String> users = new TreeSet<>();

        this.executeSelect(C_MYSQL_TREE.replace("<1>", "%"), false, FETCH_ALL);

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

            if ("TABLE".equals(objectType) || "VIEW".equals(objectType)) {
                global_tree_tables.add(objectName.toUpperCase());
                users.add(owner);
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
            String sql = "EXPLAIN " + p_sql;

            try (PreparedStatement ps = getDBConnection().prepareStatement(sql);
                    ResultSet rs = ps.executeQuery()) {

                ResultSetMetaData meta = rs.getMetaData();
                int columns = meta.getColumnCount();

                while (rs.next()) {
                    for (int i = 1; i <= columns; i++) {
                        if (i > 1) {
                            ret.append(" | ");
                        }

                        ret.append(meta.getColumnLabel(i))
                                .append(": ")
                                .append(rs.getString(i));
                    }

                    ret.append("\n");
                }
            }

        } catch (Exception e) {
            ret.append(e.toString());
        }

        return ret.toString().trim();
    }

    // =========================================================================
    // allErrors
    // =========================================================================

    @Override
    public void allErrors(String object_owner, String object_name) {
        this.prepareVars("", false, null);
    }

    // =========================================================================
    // findObject
    // =========================================================================

    @Override
    public void findObject(String object_name, String code_text) {
        String sql = C_MYSQL_TREE.replaceAll("<1>", object_name);
        this.executeSelect(sql, false, FETCH_ALL);
    }

    // =========================================================================
    // filterTableColumns
    // =========================================================================

    @Override
    public void filterTableColumns(String type_object, String type_filter) {
        this.prepareVars("", false, null);
        String sql = String.format(C_MYSQL_ALL_TAB_COLUMNS, type_filter);
        this.executeSelect(sql, false, FETCH_ALL);        
    }

    // =========================================================================
    // selectBySecurity
    // =========================================================================

    @Override
    public ResultSet executeSelectBySecurity(String sql) throws Exception {
        throw new UnsupportedOperationException("Unimplemented method 'selectBySecurity'");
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
        this.executeSelect(C_MYSQL_LISTSESSIONS.replaceAll("<STATUS>", status), false, FETCH_ALL);
    }    

}
