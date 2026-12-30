package br.algarsql.utils;

import java.sql.Blob;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import br.algarsql.to.DBRecord;
import oracle.jdbc.OracleConnection;
import oracle.jdbc.OracleTypes;

public class TDBOracle extends DATABASE {

    public static final String C_ORACLE_PROCEDURE_TEST = "DECLARE\n%s\nBEGIN\n  %s\n  (\n%s\n  );\n%s\nEND;";

    public static final String C_ORACLE_SELECT = "{ call user_exec.pc_exec_dml.pr_exec_select(?, ?) }";

    public static final String C_ORACLE_EXEC = "{ call user_exec.pc_exec_dml.pr_exec_dml(?, ?, ?) }";

    public static final String C_ORACLE_BIND_PREPARE = "{ call user_exec.pc_exec_dml.pr_bind_prepare(?,?,?) }";

    public static final String C_ORACLE_BIND_EXECUTE = "{ call user_exec.pc_exec_dml.pr_bind_execute(?,?) }";

    public static final String C_ORACLE_BIND_VAR = "{ call user_exec.pc_exec_dml.pr_bind_var(p_var => ?, p_tip => ?, %s => ?) }";

    public static final String C_ORACLE_ALL_TABLES_COLUMNS = """
              SELECT TABLE_NAME N, OWNER O,
                     lpad( row_number() over(order by OWNER, TABLE_NAME) , 10,'0') I
                FROM ALL_TABLES
               WHERE OWNER = upper('%s')
               ORDER BY 1
            """;

    public static final String C_ORACLE_TABLE_DESCRIBE_PROP = "SELECT * FROM ALL_TABLES WHERE OWNER like '%s' and TABLE_NAME = upper('%s') ORDER BY OWNER";

    public static final String C_ORACLE_TABLE_DESCRIBE_COLS = """
            SELECT t.column_name,
                   t.data_type,
                   t.data_length,
                   t.nullable,
                   t.table_name,
                   t.owner,
                   c.comments AS column_description
              FROM all_tab_columns t
              LEFT JOIN all_col_comments c
                     ON ( c.owner = t.owner
                      AND c.table_name = t.table_name
                      AND c.column_name = t.column_name )
             WHERE t.owner like '%s'
               and t.table_name = UPPER('%s')
             ORDER BY t.owner, t.column_id
            """;

    public static final String C_ORACLE_TABLE_DESCRIBE_INDEXES = """
            select decode(aa.UNIQUENESS,'UNIQUE','UNIQUE','NORMAL') INDEX_TYPE,
                   vw.*,
                   aa.status
              from (
                      SELECT index_name,
                             table_owner,
                             LISTAGG(column_name, ', ') WITHIN GROUP (ORDER BY column_position) INDEX_COLUMNS
                        FROM all_ind_columns t
                       WHERE table_owner like '%s'
                         and table_name = UPPER('%s')
                       GROUP BY index_name, table_owner
                   ) vw, ALL_INDEXES aa
               where aa.OWNER = vw.table_owner
                 and aa.INDEX_NAME = vw.INDEX_NAME     
             order by 1
            """;

    public static final String C_ORACLE_TABLE_DESCRIBE_TIGGERS = """
            SELECT OWNER,
               trigger_name,
                   trigger_type,
                   triggering_event,
                   status
              FROM all_triggers
             WHERE table_owner like '%s'
               and table_name = UPPER('%s') 
            ORDER BY table_owner, trigger_name
    """;            
    public static final String C_ORACLE_ALL_ERRORS = """
            SELECT ATTRIBUTE, LINE, TEXT
              FROM ALL_ERRORS
             WHERE OWNER = upper('%s')
               AND NAME = upper('%s')
             ORDER BY SEQUENCE
            """;

    public static final String C_ORACLE_START = """
            begin
              DBMS_APPLICATION_INFO.SET_CLIENT_INFO('ALGAR SQL');
            end;
            """;

    public static final String C_ORACLE_DBMS = """
                declare
                    l_data_qtd NUMBER := 32000;
                    p_ret      varchar2(32000) := '';
                    lines      DBMS_OUTPUT.CHARARR;
                BEGIN
                    DBMS_OUTPUT.get_lines(lines, l_data_qtd);
                    if lines.FIRST is not null then
                        FOR x IN lines.FIRST .. lines.LAST
                        LOOP
                        p_ret := p_ret || lines(x) || chr(10);
                        END LOOP;
                    end if;

                    :retorno := p_ret;
                END;
            """;

    public static final String C_ORACLE_TREE = """
            WITH 
            OBJS AS
            (
                SELECT T.OWNER, 
                       CASE
                           WHEN M.MVIEW_NAME IS NOT NULL THEN 'MATERIALIZED VIEW'
                           ELSE T.OBJECT_TYPE
                       END AS OBJECT_TYPE, 
                       T.OBJECT_NAME 
                 FROM ALL_OBJECTS T 
                LEFT JOIN ALL_MVIEWS M ON ( M.OWNER = T.OWNER  AND M.MVIEW_NAME = T.OBJECT_NAME )
                 WHERE T.OBJECT_TYPE IN ('PROCEDURE', 'FUNCTION', 'PACKAGE', 'TABLE', 'VIEW', 'MATERIALIZED VIEW')
                
                UNION ALL
                
                SELECT OWNER, 
                       'TRIGGER' OBJECT_TYPE, 
                       TRIGGER_NAME 
                       OBJECT_NAME 
                FROM ALL_TRIGGERS
            ) 
            SELECT * FROM OBJS
             where OWNER not in ( 'SYSTEM', 'SYS',
                        'ORDDATA', 'FLOWS_FILES', 'APEX_030200', 'APEX_040200', 'APEX_PUBLIC_USER', 'OLAPSYS', 'QUEST', 'OUTLN', 'RMAN', 'XDB', 'C##CLOUD$SERVICE', 'ANONYMOUS',
                        'APPQOSSYS', 'AUDSYS', 'CTXSYS', 'DBSFWUSER', 'DBSNMP', 'DIP', 'DMSYS', 'DVF', 'DVSYS', 'DUMMY', 'EXFSYS', 'GGSYS', 'GSMADMIN_INTERNAL', 'GSMCATUSER', 'GSMUSER', 'LBACSYS',
                        'MDDATA', 'MDSYS', 'MGMT_VIEW', 'OJVMSYS', 'OLAPSYS', 'ORACLE_OCM', 'ORDDATA', 'ORDPLUGINS', 'ORDSYS', 'OUTLN', 'REMOTE_SCHEDULER_AGENT', 'SI_INFORMTN_SCHEMA', 'SCOTT',
                        'SYS$UMF', 'SYSBACKUP', 'SYSDG', 'SYSKM', 'SYSMAN', 'SYSRAC', 'TSMSYS', 'WMSYS', 'XDB', 'XS$NULL', 'OWBSYSOWBSYS_AUDIT', 'SPATIAL_WFS_ADMIN_USR', 'SPATIAL_CSW_ADMIN_USR',
                        'OWBSYS', 'OWBSYS_AUDIT', 'SPATIAL_WFS_ADMIN_USR', 'SPATIAL_CSW_ADMIN_USR')
            order by 1,2,3
            """;

    public static final String C_ORACLE_FIND_OBJECT = """
            SELECT * FROM
            (
               SELECT T.owner,
                      T.object_name,
                       CASE
                           WHEN M.MVIEW_NAME IS NOT NULL THEN 'MATERIALIZED VIEW'
                           ELSE T.OBJECT_TYPE
                       END AS OBJECT_TYPE,
                      'by name' method
                 FROM ALL_OBJECTS T
                LEFT JOIN ALL_MVIEWS M ON ( M.OWNER = T.OWNER  AND M.MVIEW_NAME = T.OBJECT_NAME ) 
                WHERE 1=<3>
                  AND OBJECT_NAME LIKE upper('<1>')
                  AND OBJECT_TYPE NOT IN ('SYNONYM')
                order by owner,object_type,object_name
            )
            union
            SELECT * FROM
            (
               SELECT T.owner,
                      T.PACKAGE_NAME,
                      'PACKAGE' AS OBJECT_TYPE,
                      OBJECT_NAME || ' into package' method
                 FROM all_arguments T
                WHERE 1=<3>
                  AND OBJECT_NAME LIKE upper('<1>')
                  AND PACKAGE_NAME IS NOT NULL
                order by owner,object_name
            )                
            union
            select * from
            (
               SELECT s.owner, 
                      s.name, 
                      s.type, 
                      'into source' method 
                 FROM all_source s
                WHERE 2=<3>
                  AND s.name LIKE upper('<1>')
                  AND upper(s.text) LIKE upper('%<2>%')
                group by s.owner, s.name, s.type
            )
                UNION 
            select * from (
                SELECT OWNER, 
                       TRIGGER_NAME name,
                       'TRIGGER' type, 
                       'by trigger' method 
                FROM ALL_TRIGGERS            
            )    
             """;

    public static final String C_ORACLE_ALL_TAB_COLUMNS = """
              SELECT COLUMN_NAME N, OWNER O,
                     lpad( row_number() over(order by OWNER, COLUMN_ID) , 10,'0') I
                FROM ALL_TAB_COLUMNS
               WHERE TABLE_NAME = upper('%s')
               ORDER BY OWNER, COLUMN_ID
            """;

    public static final String C_ORACLE_SESSIONS_ORA = """
                SELECT  --+ PARALLEL
                        x.username || '(' || count(1) over (partition by x.username order by 1) || ')' username,
                        x.STATUS || '(' || count(1) over (partition by x.username, x.status order by 1) || ')' status,
                        x.sid,
                        x.serial#,
                        x.logon_time,
                        x.osuser,
                        x.machine,
                        x.program,
                        x.sql_id,
                        x.client_info,

                        CASE
                            WHEN x.blocking_session IS NOT NULL THEN 'BLOCKED BY SID ' || x.blocking_session || '.' || blocking_instance
                        END AS lock_status,

                        sql_fulltext

                  FROM  sys.v_$sqlarea sqlarea,
                        sys.v_$session x
                 WHERE  x.sql_hash_value = sqlarea.hash_value(+)
                   AND  x.sql_address = sqlarea.address(+)
                   AND  x.username IS NOT NULL
                   AND x.status LIKE '<WHERE>'
                ORDER BY x.username, x.status, X.LOGON_TIME    
            """;

    public static final String C_ORACLE_SESSIONS_ALGAR = """
                SELECT  USERNAME || '(' || count(1) over (partition by username order by 1) || ')' username,
                        STATUS|| '(' || count(1) over (partition by username, status order by 1) || ')' status,
                        SID,
                        SERIAL#,
                        LOGON_TIME,
                        OSUSER,
                        MACHINE,
                        PROGRAM,
                        SQL_ID,
                        CLIENT_INFO,
                        lock_status,
                        SQL_FULLTEXT
                FROM <TABELA>
               WHERE STATUS LIKE '<WHERE>'
            ORDER BY USERNAME, STATUS, LOGON_TIME
            """;

    public static final String C_ORACLE_PROCEDURE_ARGS = """
                  select argument_name,
                         position,
                         data_type,
                         in_out,
                         owner,
                         defaulted,
                         default_value,
                         owner || '.' || (case when package_name is not null then package_name || '.' end) || object_name full_name
                    from all_arguments
                   where owner like '%s'
                     and nvl(package_name,'-') like '%s'
                     and object_name  = '%s'
                     and argument_name is not null
                    order by position
            """;

    public static final String C_ORACLE_DML = """
            begin
              :ddl := user_exec.PC_EXEC_DML.f_get_ddl( '<1>', '<2>', '<3>')
                        ||
                      case when '<1>'  = 'PACKAGE' then
                            '<end_package_spec>' || user_exec.PC_EXEC_DML.f_get_ddl( 'PACKAGE BODY', '<2>', '<3>')
                      end;
            end;
            """;

    public static final String C_ORACLE_DML_DIRECT = """
            declare
              v_type  varchar2(100) := '<1>';
              v_owner varchar2(100) := '<2>';
              v_name  varchar2(100) := '<3>';
              v_ret   clob;
              v_tipo  varchar2(32000);
            begin
              dbms_lob.createtemporary(v_ret, true);

              if v_type not in ('TABLE', 'VIEW', 'MATERIALIZED VIEW') then
                dbms_lob.append(v_ret, 'CREATE OR REPLACE ');
                for cx in (select case when line = 1 and upper(text) not like '%' || upper(owner) || '.%' then
                                         REGEXP_REPLACE(text,name, owner || '.' || name, 1, 0, 'i')
                                       else
                                         text
                                  end text,
                                  line,
                                  type
                             from all_source
                            where name = v_name
                              and type like REPLACE( trim(replace(v_type,'BODY','')) , 'PACKAGE', 'PACKAGE%' )
                              and owner = v_owner
                            order by type, line)
                loop
                  if (cx.line = 1 and cx.type = 'PACKAGE BODY') then
                    dbms_lob.append(v_ret, '<end_package_spec>CREATE OR REPLACE ');
                  end if;
                  dbms_lob.append(v_ret, cx.text);
                end loop;
              end if;

              if v_type = 'TABLE' then
                dbms_lob.append(v_ret, 'CREATE TABLE ' || v_owner || '.' || v_name || '(' || chr(10));
                for cx in (
                            SELECT '  '
                                   || RPAD(COLUMN_NAME,40,' ')
                                   || DATA_TYPE
                                   || (
                                        CASE WHEN DATA_TYPE NOT IN ('DATE','CLOB','BLOB') THEN
                                        '(' || DATA_LENGTH || nvl2(data_precision, ',' || data_precision, '') || ')'
                                        END
                                      )
                                   || ' '
                                   || (CASE WHEN NULLABLE = 'N' THEN 'NOT NULL' END)   text,
                                   DATA_DEFAULT,
                                   case when COLUMN_ID = (max(COLUMN_ID) over()) then '' else ',' end fim
                              FROM ALL_TAB_COLUMNS
                             WHERE OWNER = v_owner
                               AND TABLE_NAME = v_name
                            ORDER BY COLUMN_ID
                          )
                loop
                  v_tipo := CX.DATA_DEFAULT;
                  if v_tipo is not null then
                    v_tipo := ' DEFAULT ' || trim(v_tipo);
                  end if;

                  dbms_lob.append(v_ret, cx.text || v_tipo || cx.fim || chr(10));
                end loop;
                dbms_lob.append(v_ret, ');' || chr(10));

                FOR cx IN (SELECT index_name,
                                  RTRIM(XMLAGG(XMLELEMENT(e, column_name || ',') ORDER BY column_position).EXTRACT('//text()'), ',') campos
                             FROM all_ind_columns t
                            WHERE table_name = v_name
                              AND table_owner = v_owner
                            GROUP BY index_name)
                LOOP
                  SELECT UNIQUENESS
                    INTO v_tipo
                    FROM ALL_INDEXES
                   WHERE OWNER = v_owner
                     AND INDEX_NAME = CX.INDEX_NAME;

                  dbms_lob.append(v_ret,'CREATE ' || (CASE WHEN v_tipo = 'UNIQUE' THEN v_tIpo END) || ' INDEX ' || v_owner || '.' || cx.index_name || ' ON ' || v_owner || '.' || v_name || '(' || cx.campos || ');' || CHR(10));
                END LOOP;

              end if;

              if v_type like '%VIEW%' then
                SELECT A INTO V_TIPO FROM
                (
                        SELECT TEXT A FROM ALL_VIEWS WHERE OWNER = v_owner AND VIEW_NAME = v_name
                        UNION ALL
                        SELECT QUERY A FROM ALL_MVIEWS WHERE OWNER = v_owner AND MVIEW_NAME = v_name
                );

                dbms_lob.append(v_ret, 'CREATE OR REPLACE ' || v_type || ' ' || v_owner || '.' || v_name || ' AS ' || chr(10));
                dbms_lob.append(v_ret, V_TIPO);
              end if;
              :ddl := v_ret;
            end;
            """;

         
    private String v_sql_session;

    // =========================================================================
    // pingConnection
    // =========================================================================

    @Override
    protected void pingConnection() {
        if ( !getDbInExecution() ) {
            try {
                Statement st = getDBConnection().createStatement();
                ResultSet rs = st.executeQuery("SELECT * FROM DUAL");
                rs.next();
                rs.close();
                st.close();
            } catch (Exception e) {
            }
        }
    }

    // =========================================================================
    // CONNECT
    // =========================================================================

    @Override
    public void afterConnect() throws Exception {
        getDBConnection().createStatement().execute(C_ORACLE_START);
        getDBConnection().setAutoCommit(false);

        v_sql_session = C_ORACLE_SESSIONS_ORA;

        java.sql.Statement st = getDBConnection().createStatement();
        java.sql.ResultSet rs = st.executeQuery("SELECT OWNER || '.' || VIEW_NAME FROM ALL_VIEWS WHERE VIEW_NAME = 'VW_SESSIONS' ORDER BY OWNER");
        if ( rs.next() ) {
            v_sql_session = C_ORACLE_SESSIONS_ALGAR.replace("<TABELA>", rs.getString(1));
        }
        rs.close();

        if ( !this.getDbDirect() ) {
            boolean tem_role = true;
            rs = st.executeQuery("SELECT COUNT(1) FROM SESSION_ROLES WHERE ROLE like '%EXEC%'");
            if ( rs.next() ) {
                tem_role = rs.getInt(1) > 0;
            }
            rs.close();
            if ( !tem_role ) {
                this.disconnect();
                throw new Exception("User does not have the USER_EXEC role");
            }
        }

        
        st.close();
    }

    // =========================================================================
    // afterExecuteStatement
    // =========================================================================

    @Override
    public void afterExecuteStatement() throws Exception {
        try (CallableStatement cs = getDBConnection().prepareCall(C_ORACLE_DBMS)) {
            cs.registerOutParameter(1, OracleTypes.VARCHAR);
            cs.execute();
            setDbmsOutput( cs.getString(1) );
        }
    }

    // =========================================================================
    // executeStatement
    // =========================================================================

    @Override
    public void executeStatementBySecurity(String p_sql, boolean logger, List<DBRecord> p_bind_values)  throws Exception {
        if (p_bind_values != null && p_bind_values.size() > 0) {
            CallableStatement cs1 = getDBConnection().prepareCall(C_ORACLE_BIND_PREPARE);
            cs1.setString(1, p_sql);
            cs1.registerOutParameter(2, OracleTypes.INTEGER);
            cs1.registerOutParameter(3, OracleTypes.VARCHAR);
            cs1.executeUpdate();
            status_code = cs1.getInt(2);
            status_msg = cs1.getString(3);
            cs1.close();

            if (status_code != STATUS_CODE_SUCC) {
                return;
            }

            for ( DBRecord rec : p_bind_values ) {
                String var_name = "p_str";
                int var_idx = 1;
                String fn = rec.getFieldName();
                Object fv = rec.getFieldValue();

                if (fv instanceof java.sql.Clob) {
                    var_name = "p_clob";
                    var_idx = 3;
                } else if (fv instanceof java.sql.Blob) {
                    var_name = "p_blob";
                    var_idx = 4;
                } else if (fv instanceof java.sql.Timestamp) {
                    var_name = "p_date";
                    var_idx = 2;
                }
                cs1 = getDBConnection().prepareCall(String.format(C_ORACLE_BIND_VAR, var_name));
                cs1.setString(1, fn);
                cs1.setInt(2, var_idx);
                cs1.setObject(3, fv);
                cs1.execute();
                cs1.close();

            }

            cs1 = getDBConnection().prepareCall(C_ORACLE_BIND_EXECUTE);
            cs1.registerOutParameter(1, OracleTypes.INTEGER);
            cs1.registerOutParameter(2, OracleTypes.VARCHAR);
            cs1.execute();
            status_code = cs1.getInt(1);
            status_msg = cs1.getString(2);
            cs1.close();

        } else {
            CallableStatement cs1 = getDBConnection().prepareCall(C_ORACLE_EXEC);
            cs1.registerOutParameter(2, OracleTypes.INTEGER);
            cs1.registerOutParameter(3, OracleTypes.VARCHAR);

            Clob b =  (Clob) this.createBinaryObject(p_sql, false);

            cs1.setClob(1, b );
            cs1.execute();

            status_code = cs1.getInt(2);
            status_msg = cs1.getString(3);
            cs1.close();
        }
    }

    // =========================================================================
    // extractDDL
    // =========================================================================

    @Override
    public String extractDDL(String owner, String type, String name) {
        this.prepareVars("", false, null);
        String ret = "";
        try {
            this.setDbInExecution(true);
            String sql = C_ORACLE_DML;
            if ( this.getDbDirect()  ) {
                sql = C_ORACLE_DML_DIRECT;
            }

            CallableStatement ps1 = getDBConnection().prepareCall(sql.replaceAll("<1>", type).replaceAll("<2>", owner).replaceAll("<3>", name));
            ps1.registerOutParameter(1, java.sql.Types.CLOB);
            ps1.execute();
            status_code = STATUS_CODE_SUCC;
            status_msg = "Sucess";
            ret = ps1.getString(1);
            ps1.close();
        } catch (Exception e) {
            status_code = STATUS_CODE_ERR;
            status_msg = e.getMessage();
        } finally {
            this.setDbInExecution(false);
        }
        return ret;
    }

    // =========================================================================
    // PROCEDURE
    // =========================================================================

    @Override
    public String createProcedureTest(String object_owner, String package_name, String object_name) {
        try {
            String v_name = object_name.trim().toUpperCase();
            String v_owner = object_owner.trim().toUpperCase();
            String v_package = package_name.trim().toUpperCase();
            String v_name_full = "";

            String sql = String.format(C_ORACLE_PROCEDURE_ARGS, v_owner, v_package, v_name);
            this.executeSelect(sql, false, FETCH_ALL);
            this.setDbInExecution(true);

            List<String> decls = new ArrayList<>();
            List<String> params = new ArrayList<>();
            List<String> prints = new ArrayList<>();

            for ( Map<String, Object> info : this.col_data ) {
                String arg_name = info.get("ARGUMENT_NAME").toString();
                String defaulted = info.get("DEFAULTED").toString();
                String default_value = info.get("DEFAULT_VALUE").toString();
                String data_type = info.get("DATA_TYPE").toString();
                String in_out = info.get("IN_OUT").toString();

                v_name_full = info.get("FULL_NAME").toString();

                String v = "v_" + arg_name.toLowerCase();
                String t;

                if ( defaulted.equals("Y") ) {
                    if ( default_value == null || default_value.trim().length() == 0 ) {
                        default_value = "null";
                    } else {
                        default_value = "'" + default_value + "'";
                    }
                } else {
                    if ( data_type.contains("CHAR") ) {
                       default_value = "'TESTE'";
                    } else if ( data_type.contains("NUMBER") ) {
                        default_value = "0";
                    } else if ( data_type.contains("DATE") ) {
                        default_value = "SYSDATE";
                    }
                }

                if ( data_type.contains("CHAR") ) {
                    t = data_type + "(1000) := " + default_value + ";";
                } else if ("NUMBER".equals(data_type)) {
                    t = "NUMBER := " + default_value + ";";
                } else if ("DATE".equals(data_type)) {
                    t = "DATE := " + default_value + ";";
                } else {
                    t = data_type + ";";
                }

                if ( defaulted.equals("Y") ) {
                    t = t + " -- OPTIONAL PARAMETER";
                }

                decls.add(String.format("%-40s %s", v, t));
                params.add( String.format("    %-40s", arg_name)  + " => " + v );

                if (in_out != null && in_out.contains("OUT")) {
                    prints.add("  DBMS_OUTPUT.PUT_LINE('" + arg_name + "=' || " + v + ");");
                }
            }

            String decl_block = String.join("\n", decls);
            String param_block = String.join(",\n", params);
            String print_block = String.join("\n", prints);
            return String.format(C_ORACLE_PROCEDURE_TEST, decl_block, v_name_full, param_block, print_block);

        } catch (Exception e) {
            return e.getMessage();
        } finally {
            this.setDbInExecution(false);
        }
    }

    // =========================================================================
    // describeObject
    // =========================================================================

    @Override
    public String describeTable(String object_owner, String object_name) {
        String ret = "";

        String sql = String.format(C_ORACLE_TABLE_DESCRIBE_COLS, object_owner.trim().toUpperCase(), object_name.trim().toUpperCase());
        this.executeSelect(sql, false, FETCH_ALL);
        ret += "<h3>Table Columns</h3>";
        ret += Utils.htmlTable(this.col_names, this.col_data);

        sql = String.format(C_ORACLE_TABLE_DESCRIBE_INDEXES, object_owner.trim().toUpperCase(), object_name.trim().toUpperCase());
        this.executeSelect(sql, false, FETCH_ALL);
        ret += "<h3>Table Indexes</h3>";
        ret += Utils.htmlTable(this.col_names, this.col_data);


        sql = String.format(C_ORACLE_TABLE_DESCRIBE_TIGGERS, object_owner.trim().toUpperCase(), object_name.trim().toUpperCase());
        this.executeSelect(sql, false, FETCH_ALL);
        ret += "<h3>Table Triggers</h3>";
        ret += Utils.htmlTable(this.col_names, this.col_data);


        sql = String.format(C_ORACLE_TABLE_DESCRIBE_PROP, object_owner.trim().toUpperCase(), object_name.trim().toUpperCase());
        this.executeSelect(sql, false, FETCH_ALL);

        List<Map<String, Object>> col_prop = new ArrayList<>();
        for (Map<String, Object> linha : this.col_data) {
            for (Map.Entry<String, Object> entry : linha.entrySet()) {
                Map<String, Object> reg = new HashMap<>();
                reg.put("Property", entry.getKey());
                reg.put("Value", entry.getValue());
                col_prop.add(reg);
            }
        }

        ret += "<h3>Table Properties</h3>";
        ret += Utils.htmlTable(List.of("Property", "Value"), col_prop);

        return ret;
    }

    @Override
    public void treeObjects() {
        StringBuilder sb = new StringBuilder(64 * 1024);

        global_tree_str = "";
        global_tree_tables = new ArrayList<>();
        TreeSet<String> users = new TreeSet<>();

        this.executeSelect(C_ORACLE_TREE, false, FETCH_ALL);

        for ( Map<String, Object> info : this.col_data ) {
            String owner = info.get("OWNER").toString();
            String type = info.get("OBJECT_TYPE").toString();
            String name = info.get("OBJECT_NAME").toString();

            sb.append(owner).append('|').append(type).append('|').append(name).append('\n');

            if ("TABLE".equals(type) || "VIEW".equals(type)) {
                global_tree_tables.add(name);
                users.add(owner);
            }
        }

        global_tree_str = sb.toString();
        global_tree_users = new ArrayList<>(users);
    }

    // =========================================================================
    // executeExplain
    // =========================================================================

    @Override
    public String executeExplain(String p_sql) {
        String ret = "";

        try {
            this.executeStatement("DELETE FROM PLAN_TABLE", false, null);
            this.executeStatement("EXPLAIN PLAN FOR\n" + p_sql, false, null);

            String sql = "SELECT PLAN_TABLE_OUTPUT FROM TABLE(DBMS_XPLAN.DISPLAY())";

            this.executeSelect(sql, false, FETCH_ALL);
            for (Map<String, Object> info : this.col_data) {
                ret = ret + info.get("PLAN_TABLE_OUTPUT") + "\n";
            }

        } catch (Exception e) {
            ret = e.toString();
        }

        return ret.trim();
    }

    // =========================================================================
    // allErrors
    // =========================================================================

    @Override
    public void allErrors(String object_owner, String object_name) {
        this.executeSelect(String.format(C_ORACLE_ALL_ERRORS, object_owner, object_name), false, FETCH_ALL);
    }

    // =========================================================================
    // findObject
    // =========================================================================

    @Override
    public void findObject(String object_name, String code_text) {
        String sql = C_ORACLE_FIND_OBJECT
                .replaceAll("<1>", object_name)
                .replaceAll("<2>", code_text)
                .replaceAll("<3>", code_text.length() < 3 ? "1" : "2");

        this.executeSelect(sql, false, FETCH_ALL);
    }

    // =========================================================================
    // filterTableColumns
    // =========================================================================

    @Override
    public void filterTableColumns(String type_object, String type_filter) {
        this.prepareVars("", false, null);
        String sql = String.format(C_ORACLE_ALL_TABLES_COLUMNS, type_filter);

        if (type_object.contains("TABLE")) {
            sql = String.format(C_ORACLE_ALL_TAB_COLUMNS, type_filter);
        }
        this.executeSelect(sql, false, FETCH_ALL);
    }

    // =========================================================================
    // executeSelectBySecurity
    // =========================================================================

    @Override
    public ResultSet executeSelectBySecurity(String sql) throws Exception {
        CallableStatement cs = getDBConnection().prepareCall(C_ORACLE_SELECT);
        cs.setString(1, sql);
        cs.registerOutParameter(2, OracleTypes.CURSOR);
        cs.execute();
        return (ResultSet) cs.getObject(2);
    }

    // =========================================================================
    // createBinaryObject
    // =========================================================================

    @Override
    public Object createBinaryObject(Object data, boolean is_blob) throws Exception {
        OracleConnection oc = getDBConnection().unwrap(OracleConnection.class);

        if (is_blob) {
            Blob blob = oc.createBlob();
            byte[] bytes = java.util.Base64.getDecoder().decode(data.toString());

            blob.setBytes(1, bytes );
            return blob;
        }
        Clob clob = oc.createClob();
        clob.setString(1, data.toString());
        return clob;
    }

    // =========================================================================
    // stopExecution
    // =========================================================================

    @Override
    public void stopExecution() {
        try {
            OracleConnection oc = getDBConnection().unwrap(OracleConnection.class);
            oc.cancel();
            this.status_stop_count++;
            if (this.status_stop_count > 3) {
                oc.abort();
            }
        } catch (Exception ignored) {
            ignored.printStackTrace();
        }
    }

    // =========================================================================
    // enableDbmsOutput
    // =========================================================================

    @Override
    public void enableDbmsOutput(boolean status) throws Exception {
        String SQL = "BEGIN " + ( status ? "DBMS_OUTPUT.ENABLE(NULL);" : "DBMS_OUTPUT.DISABLE;" ) + " END;";
        this.executeStatement(SQL, false, null);
    }    

    // =========================================================================
    // listSessions
    // =========================================================================    
    
    @Override
    public void listSessions(String status) throws Exception {
        String sql = v_sql_session.replaceAll("<WHERE>", status);
        this.executeSelect(sql, false, DATABASE.FETCH_ALL);
        
    }    

}
