package br.algarsql.utils;

import java.sql.Blob;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.algarsql.to.DBRecord;

public abstract class DATABASE {

    public final static int  FETCH_ALL  = -1;
    public final static int  FETCH_NONE = -2;

    public final static int  STATUS_CODE_SUCC  = 0;
    public final static int  STATUS_CODE_ERR   = 1;


    // =========================================================================
    // VARS
    // =========================================================================
    public int                        status_code = STATUS_CODE_SUCC;
    public int                        status_code_parallel = 0;
    public int                        status_stop_count = 0;
    public String                     status_msg = "OK";

    private Connection                global_con = null;
    private PreparedStatement         global_cur = null;
    private ResultSet                 global_rs = null;

    private String                    db_usuario = null;
    private String                    db_senha = null;
    private String                    db_tns = null;
    private String                    db_name = null;
    private boolean                   db_direct = false;
    private String                    db_dbms = "";
    private boolean                   db_in_execution = false;
    private boolean                   db_is_clone = false;

    private ScheduledExecutorService  timerPing = null;

    public List<String>               col_names = new ArrayList<>();
    public List<String>               col_types = new ArrayList<>();
    public List<Map<String, Object>>  col_data  = new ArrayList<>();
    public String                     col_for_update_rowid = null;
    public String                     col_for_update_table = null;

    public String                     username = "";
    public String                     sql_session = "";
    public SimpleDateFormat           sdf = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss");
    private String                    last_sql = "-";

    public String                     global_tree_str = "";
    public ArrayList<String>          global_tree_tables = new ArrayList<>();
    public ArrayList<String>          global_tree_users = new ArrayList<>();


    public static DATABASE createConnection(
            String p_usuario,
            String p_senha,
            String p_tns,
            boolean p_is_direct,
            String p_db_name) {

        if (p_tns == null || p_tns.isBlank()) {
            throw new IllegalArgumentException("A conexão TNS não pode ser vazia.");
        }

        String tns = p_tns.trim();
        String tnsLower = tns.toLowerCase(java.util.Locale.ROOT);

        DATABASE db;

        if (!tnsLower.startsWith("jdbc:")) {
            db = new TDBOracle();
            tns = "jdbc:oracle:thin:@" + tns;

        } else if (tnsLower.startsWith("jdbc:oracle:")) {
            db = new TDBOracle();

        } else if (tnsLower.startsWith("jdbc:mysql:")) {
            db = new TDBMySql();

        } else if (tnsLower.startsWith("jdbc:postgresql:")) {
            db = new TDBPosgreSql();

        } else {
            throw new IllegalArgumentException(
                "Tipo de conexão JDBC não suportado: " + tns
            );
        }

        db.db_usuario   = p_usuario;
        db.db_senha     = p_senha;
        db.db_tns       = tns;
        db.db_direct    = db instanceof TDBOracle ? p_is_direct : true;
        db.db_name      = p_db_name;
        db.db_is_clone  = false;
        db.timerPing    = null;
             
        return db;
    }    

    public static DATABASE cloneConnection( DATABASE ddb ) {
        DATABASE ddd = createConnection( ddb.db_usuario, ddb.db_senha, ddb.db_tns, ddb.db_direct, ddb.db_name );
        ddd.db_is_clone  = true;
        return ddd;
    }

    public void startPing() {
        timerPing = Executors.newSingleThreadScheduledExecutor();
        timerPing.scheduleAtFixedRate(() -> {
            pingConnection();
        }, 10, 10, TimeUnit.MINUTES);
    }

    public void stopPing() {
        if (timerPing != null) {
            timerPing.shutdownNow();
            timerPing = null;
        }
    }    


    public void connectDatabase() {
        this.status_code  = STATUS_CODE_SUCC;
        this.status_msg   = "OK";

        try {
            global_con = DriverManager.getConnection(this.db_tns,this.db_usuario, this.db_senha);
            if ( !this.db_is_clone ) {
                this.afterConnect();
                startPing();
            }
        } catch (Exception e) {
            this.status_code = STATUS_CODE_ERR;
            this.status_msg = e.getMessage();
        } finally {
            setDbInExecution(false);
        }
    }    


    public void disconnect() {
        try {
            if (global_con != null) {
                global_con.close();
                stopPing();
            }
        } catch (Exception ignored) {
        } finally {
            setDbInExecution(false);
        }
    }    


    // =========================================================================
    // 
    // =========================================================================    

    public Connection getDBConnection() {
        return this.global_con;
    }

    public ResultSet getResultSet() {
        return this.global_rs;
    }

    public PreparedStatement getPreparedStatement() {
        return this.global_cur;
    }

    public void setDbInExecution(boolean f) {
        this.db_in_execution = f;
    }

    public boolean getDbInExecution() {
        return  this.db_in_execution;
    }

    public boolean getDbDirect() {
        return this.db_direct;
    }

    public String getDbName() {
        return this.db_name;
    }

    public void setDbmsOutput(String s) {
        this.db_dbms = s;
    }

    public String getDbmsOutput() {
        return this.db_dbms;
    }

    // =========================================================================
    // prepareVars
    // =========================================================================

    protected void prepareVars(String p_sql, boolean logger, List<DBRecord> p_bind_values) {
        this.db_dbms = "";
        this.col_names.clear();
        this.col_types.clear();
        this.col_data.clear();
        this.status_stop_count = 0;
        if (  logger && ( !this.last_sql.equals(p_sql) || p_bind_values != null ) ) {
            String log_bind_values = "";

            if (p_bind_values != null) {
                log_bind_values = "\nParams Binds Values:";

                for (DBRecord rec : p_bind_values) {
                    log_bind_values +=  "\n" + rec.toString();
                }
            }
            Utils.configSave(this.db_name, p_sql + log_bind_values, "SQL_HISTORY", this.username);
            this.last_sql = p_sql;
        }
        
    }



    // =========================================================================
    // commit
    // =========================================================================

    public void commit() {
        try {
            global_con.commit();
        } catch (Exception e) {
            this.status_code = STATUS_CODE_ERR;
            this.status_msg = e.getMessage();
        } finally {
            setDbInExecution(false);
        }
    }

    // =========================================================================
    // rollback
    // =========================================================================

    public void rollback() {
        try {
            global_con.rollback();
        } catch (Exception e) {
            this.status_code = STATUS_CODE_ERR;
            this.status_msg = e.getMessage();
        } finally {
            setDbInExecution(false);
        }
    }

    // =========================================================================
    // get_line_column
    // =========================================================================

    private int[] get_line_column(String sql, int offset) {
        String[] lines = sql.split("\n");
        int current = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i] + "\n";
            if (current + line.length() >= offset) {
                int column = offset - current;
                return new int[] {i + 1, column};
            }
            current += line.length();
        }
        return new int[] {-1, -1};
    }

    // =========================================================================
    // executeStatement
    // =========================================================================


    public void executeStatement(String p_sql, boolean logger, List<DBRecord> p_bind_values) {
        this.prepareVars(p_sql, logger, p_bind_values);

        try {
            setDbInExecution(true);

            if ( !getDbDirect() ) {
                this.executeStatementBySecurity(p_sql, logger, p_bind_values);
            } else {
                try (PreparedStatement cur1 = global_con.prepareStatement(p_sql)) {
                    if (p_bind_values != null) {
                        int i = 1;
                        for (DBRecord rec : p_bind_values) {
                            cur1.setObject( i++, rec.getFieldValue() );
                        }
                    }
                    int rows = cur1.executeUpdate();
                    status_code = STATUS_CODE_SUCC;
                    status_msg = "SUCESSO - " + rows + " rows";
                }
            }
            this.afterExecuteStatement();
        } catch (Exception e) {
            status_code = STATUS_CODE_ERR;
            status_msg = e.getMessage();
        } finally {
            setDbInExecution(false);
        }
    }



    // =========================================================================
    // executeSelect
    // =========================================================================

    public void executeSelect(String p_sql, boolean logger, Integer fetchSize) {
        this.prepareVars(p_sql, logger, null);
        this.col_for_update_rowid = "";
        this.col_for_update_table = "";

        try {
            setDbInExecution(true);

            if ( global_rs != null && !global_rs.isClosed() ) {
                global_rs.close();
                global_cur.close();
            }

            global_cur = global_con.prepareStatement(p_sql);
            global_cur.setFetchSize(1000);

            if ( getDbDirect() ) {
                global_rs = global_cur.executeQuery();
            } else {
                global_rs = this.executeSelectBySecurity(p_sql);
            }

            ResultSetMetaData md = global_rs.getMetaData();

            for (int i = 1; i <= md.getColumnCount(); i++) {
                this.col_names.add(md.getColumnLabel(i));
                this.col_types.add(md.getColumnTypeName(i));
                if ( md.getColumnName(i).toUpperCase().equals("ROWID") || md.getColumnLabel(i).toUpperCase().equals("ROWID")  ) {
                    this.col_for_update_rowid = md.getColumnName(i);

                    Pattern p = Pattern.compile("\\bfrom\\s+([a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)?)",Pattern.CASE_INSENSITIVE);
                    Matcher m = p.matcher(p_sql);

                    if (m.find()) {
                        this.col_for_update_table = m.group(1);
                    } 
                }
            }

            if (fetchSize != FETCH_NONE) {
                this.fetchData(fetchSize);
            }

            this.status_code = STATUS_CODE_SUCC;
            this.status_msg = "SUCESSO";

        } catch (SQLException e) {
            this.status_code = STATUS_CODE_ERR;
            int[] lc = get_line_column(p_sql, e.getErrorCode());
            this.status_msg = e.getMessage() + "\nError at line " + lc[0] + ", column " + lc[1];
        } catch (Exception e) {
            this.status_code = STATUS_CODE_ERR;
            this.status_msg = e.getMessage();
        } finally {
            setDbInExecution(false);
        }
    }

    // =========================================================================
    // fetchData
    // =========================================================================


    private String returnValueObject( String fn, String ft) {
        try {
            Object fv = global_rs.getObject(fn);

            if (fv == null) {
                return "";
            }

            if (fv instanceof Clob) {
                Clob clob = (Clob) fv;
                return clob.getSubString(1, (int) clob.length());
            }

            if (fv instanceof Blob) {
                Blob blob = (Blob) fv;
                byte[] bytes = blob.getBytes(1, (int) blob.length());
                return java.util.Base64.getEncoder().encodeToString(bytes);  
            }

            if ( ft.contains("TIME") && ft.contains("ZONE") ) {
                fv = global_rs.getTimestamp(fn);
            }
            
            if (fv instanceof java.util.Date) {
                return sdf.format((java.util.Date) fv);
            }

            if (fv instanceof java.time.LocalDateTime) {
                return sdf.format(
                    java.sql.Timestamp.valueOf((java.time.LocalDateTime) fv)
                );
            }

            if (fv instanceof java.time.LocalDate) {
                return sdf.format(
                    java.sql.Date.valueOf((java.time.LocalDate) fv)
                );
            }

            if (fv instanceof java.time.LocalTime) {
                return sdf.format(
                    java.sql.Time.valueOf((java.time.LocalTime) fv)
                );
            }

            if (fv instanceof java.time.OffsetDateTime) {
                return sdf.format(
                    java.util.Date.from(
                        ((java.time.OffsetDateTime) fv).toInstant()
                    )
                );
            }

            if (fv instanceof java.time.ZonedDateTime) {
                return sdf.format(
                    java.util.Date.from(
                        ((java.time.ZonedDateTime) fv).toInstant()
                    )
                );
            }

            if (fv instanceof java.time.Instant) {
                return sdf.format(
                    java.util.Date.from((java.time.Instant) fv)
                );
            }

            if (fv instanceof java.time.OffsetTime) {
                return ((java.time.OffsetTime) fv).toString();
            }

            return fv.toString();
        } catch (Exception e) {
            return e.toString();
        }
       
    }

    public void fetchData(int fetchSize) throws Exception {
        setDbInExecution(true);

        this.col_data.clear();
        if (global_rs == null || global_rs.isClosed()) {
            setDbInExecution(false);
            return;
        }

        ResultSetMetaData md = global_rs.getMetaData();
        int count = 0;
        while ( global_rs.next() ) {
            count++;
            Map<String, Object> novo = new LinkedHashMap<>();

            for (int i = 1; i <= md.getColumnCount(); i++) {
                String value =  returnValueObject( md.getColumnName(i)  , md.getColumnTypeName(i).toUpperCase() );
                novo.put(md.getColumnLabel(i), value);
            }
            this.col_data.add(novo);

            if (count >= fetchSize && fetchSize != FETCH_ALL) {
                setDbInExecution(false);
                return;
            }
        }
        global_rs.close();
        global_cur.close();
        global_rs = null;
        global_cur = null;

        setDbInExecution(false);
    }

    // =========================================================================
    // executeUpdateFromPrimaryKey
    // =========================================================================
        
    public void executeUpdateFromPrimaryKey(String rowid, String sql, String json_items)
            throws Exception {
        ObjectMapper mapper = new ObjectMapper();

        @SuppressWarnings("unchecked")
        Map<String, Object> dados = mapper.readValue(json_items, Map.class);

        List<DBRecord> params = new ArrayList<>();

        String set_clause = "";
        for (Map.Entry<String, Object> entry : dados.entrySet()) {
            String fn = entry.getKey();

            if (!fn.startsWith("@")) {
                String ft = dados.get("@" + fn).toString();
                Object fv = entry.getValue();

                if ( fv == null || fv.toString().isEmpty()) {
                    fv = null;
                }
                else if (ft.contains("DATE")) {
                    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
                    LocalDateTime localDateTime = LocalDateTime.parse(fv.toString(), formatter);
                    fv = java.sql.Timestamp.valueOf(localDateTime);
                } else if (ft.contains("LOB")) {
                    fv = this.createBinaryObject(fv.toString(), ft.contains("BLOB"));
                }
                DBRecord obj = new DBRecord(fn, fv);
                params.add(obj);

                set_clause += fn + " = :" + fn + ", ";
            }
        }
        set_clause = set_clause.substring(0, set_clause.length() - 2);
        String SQL_UPDATE_AUX = "UPDATE " + col_for_update_table + " SET " + set_clause + " WHERE " + col_for_update_rowid + " = '" + rowid + "'";
        this.executeStatement (SQL_UPDATE_AUX, true, params );
    }    


    // =========================================================================
    // executeStatement
    // =========================================================================

    public abstract void executeStatementBySecurity(String p_sql, boolean logger, List<DBRecord> p_bind_values) throws Exception;

    // =========================================================================
    // extractDDL
    // =========================================================================

    public abstract String extractDDL(String owner, String type, String name) ;


    // =========================================================================
    // executeSelectBySecurity
    // =========================================================================

    public abstract ResultSet executeSelectBySecurity(String sql) throws Exception;

    // =========================================================================
    // createProcedureTest
    // =========================================================================

    public abstract String createProcedureTest(String object_owner, String package_name, String object_name);

    // =========================================================================
    // executeExplain
    // =========================================================================

    public abstract String executeExplain(String p_sql); 

    // =========================================================================
    // describeObject
    // =========================================================================

    public abstract String describeTable(String object_owner, String object_name);

    // =========================================================================
    // treeObjects
    // =========================================================================

    public abstract void treeObjects();

    // =========================================================================
    // createBinaryObject
    // =========================================================================

    public abstract Object createBinaryObject(Object data, boolean is_blob) throws Exception;

    // =========================================================================
    // STOP
    // =========================================================================

    public abstract void stopExecution();

    // =========================================================================
    // allErrors
    // =========================================================================

    public abstract void allErrors(String object_owner, String object_name);

    // =========================================================================
    // findObject
    // =========================================================================

    public abstract void findObject(String object_name, String code_text);

    // =========================================================================
    // filterTableColumns
    // =========================================================================

    public abstract void filterTableColumns(String type_object, String type_filter);

    // =========================================================================
    // pingConnection
    // =========================================================================

     protected abstract void pingConnection();
    
    // =========================================================================
    // afterConnect
    // =========================================================================

    public abstract void afterConnect() throws Exception;

    // =========================================================================
    // afterExecuteStatement
    // =========================================================================

    public abstract void afterExecuteStatement() throws Exception;    

    // =========================================================================
    // afterExecuteStatement
    // =========================================================================

    public abstract void enableDbmsOutput(boolean status) throws Exception;    

}
