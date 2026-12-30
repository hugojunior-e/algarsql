package br.algarsql.controller;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import br.algarsql.utils.Constants;
import br.algarsql.utils.DATABASE;
import br.algarsql.utils.ParallelProcess;
import br.algarsql.utils.SQLCodeType;
import br.algarsql.utils.Utils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.Part;

@RestController
public class DBController {

    // ==========================================================================================
    //
    // ==========================================================================================

    @SuppressWarnings({  "unchecked" })
    private DATABASE getCloneSession(HttpSession session, DATABASE db) {
        if ( session.getAttribute("dbc") == null ) {
            session.setAttribute("dbc", new HashMap<String, DATABASE>());
        }        
        
        HashMap<String, DATABASE> dbc = (HashMap<String, DATABASE>) session.getAttribute("dbc");
        DATABASE db_clone = dbc.get(db.getDbName());
        if ( db_clone == null ) {
            db_clone = DATABASE.cloneConnection(db);
            db_clone.connectDatabase();  
            dbc.put( db.getDbName(), db_clone ) ;
        }
        return db_clone;
    }

    @SuppressWarnings({  "unchecked" })
    private void removeClone(HttpSession session, DATABASE db) {
        if ( session.getAttribute("dbc") != null ) {
            HashMap<String, DATABASE> dbc = (HashMap<String, DATABASE>) session.getAttribute("dbc");
            DATABASE db_clone = dbc.get(db.getDbName());

            if ( db_clone != null ) {
                db_clone.disconnect();
                dbc.remove(db.getDbName());
            }
        }
    }



    @SuppressWarnings("unchecked")
    @RequestMapping(value = "/db_execute", method = {RequestMethod.GET, RequestMethod.POST})
    public Map<String, Object> dbExecute(HttpServletRequest request, HttpServletResponse response, HttpSession session) {
        Map<String, Object> ret = new HashMap<>();
        DATABASE db = null;
        DATABASE db_clone = null;
        String action = request.getParameter("action");
        String xTabId = request.getHeader("X-Tab-ID");
        String describe = "";
        String username = "";
        String explain = "";
        String ddl = "";
        String test_procedure_s = "";
        SQLCodeType sql_tipo = new SQLCodeType();

        try {
            Object o      = session.getAttribute("username");
            Object mproc  = session.getAttribute(xTabId + ".py");


            if (o == null) {
                response.setStatus(401);
                ret.put("redirect", Constants.PAGE_LOGIN);
                return ret;
            }
            
            username = o.toString();

            if ( action.equals("execute_py.start")) {
                AtomicReference<Process> p = new AtomicReference<>();
                String codigo  = request.getParameter("sql").toString();
                Utils.configSave("PYTHON", codigo, "SQL_HISTORY", username);

                session.setAttribute(xTabId + ".py", p);
                String code = Utils.executePython(p, codigo, username);
                session.removeAttribute(xTabId + ".py");

                ret.put("result", code);
                return ret;
            }

            if (action.equals("stop") &&  mproc != null ) {
                AtomicReference<Process> p = (AtomicReference<Process>) mproc;
                p.get().destroy();
                session.removeAttribute(xTabId + ".py");
            }


            if (action.equals("connect")) {
                db = DATABASE.createConnection(
                        request.getParameter("usr").toString(),
                        request.getParameter("pwd").toString(),
                        request.getParameter("tns").toString(),
                        request.getParameter("direct").toString().equals("1"),
                        request.getParameter("dbname").toString()
                );
                db.username = username;
                db.connectDatabase();

                session.setAttribute(xTabId, db);
                ret.put("status_msg", db.status_msg);
                ret.put("status_code", db.status_code);
                return ret;
            }

            if (action.equals("db_get_my_user")) {
                String msg = Utils.getMyDBUser(request.getParameter("alias").toString() , o.toString());
                ret.put("status_msg", msg);
                return ret;
            }

            if (action.equals("db_change_password")) {
                String msg = Utils.changePassword(request.getParameter("tns").toString(),
                        request.getParameter("username").toString(),
                        request.getParameter("password").toString());
                ret.put("status_code", 0);
                ret.put("status_msg", msg);
                return ret;
            }

            if ( action.equals("db_kill_sessions")) {
                String u = request.getParameter("username").toString();
                String a = request.getParameter("tns").toString();
                String r = Utils.killMySessionsOracle(a, u);
                ret.put("status_msg", r);
                return ret;
            }
                        

            db = (DATABASE) session.getAttribute(xTabId);

            ret.put("status_code", 0);
            ret.put("status_msg", "Sucesso");

            if (db == null) {
                ret.put("status_code", 1);
                ret.put("status_msg", "No Connections Found");
                return ret;
            }
            
            //-----------------------------------------------------------------
            // BLOCOS USANDO O CLONE DO DATABASE
            //-----------------------------------------------------------------

            if (action.equals("tree_view_data")) {
                db_clone = getCloneSession(session, db);
                db_clone.treeObjects();
            }            


            if (action.equals("findobj")) {
                db_clone = getCloneSession(session, db);
                String on = request.getParameter("object_name").toString();
                String ct = request.getParameter("code_text").toString();
                db_clone.findObject(on, ct);
            }

            if (action.equals("describe")) {
                db_clone = getCloneSession(session, db);
                String object_owner = request.getParameter("object_owner").toString();
                String object_name  = request.getParameter("object_name").toString();
                describe = db_clone.describeTable(object_owner, object_name);
            }

            if (action.equals("test_procedure")) {
                db_clone = getCloneSession(session, db);
                String owner        = request.getParameter("owner").toString();
                String package_name = request.getParameter("package_name").toString();
                String object_name  = request.getParameter("object_name").toString();
                test_procedure_s =  db_clone.createProcedureTest(owner, package_name, object_name);
            }


            if (action.equals("ddl")) {
                db_clone = getCloneSession(session, db);
                String[] x = request.getParameter("object_name").toString().split("\\.\\.\\.");
                ddl = db_clone.extractDDL(x[0], x[1], x[2]);
            }

            if (action.equals("explain")) {
                db_clone = getCloneSession(session, db);
                String sql = Utils.compactSQL(request.getParameter("sql").toString());
                explain = db_clone.executeExplain(sql);
            }

            if (action.equals("view_sessions")) {
                String status = request.getParameter("status").toString();
                db_clone = getCloneSession(session, db);
                db_clone.listSessions(status);
            }

            if (action.equals("tab_columns")) {
                db_clone = getCloneSession(session, db);
                String type_object = request.getParameter("type_object").toString();
                String type_filter = request.getParameter("type_filter").toString();
                db_clone.filterTableColumns(type_object, type_filter);
                sql_tipo.sql_type = SQLCodeType.NONE;
            }            


            if (action.equals("check_status_db")) { 
                DATABASE db_log = (db_clone == null) ? db : db_clone;    
                ret.put("is_running", db_log.getDbInExecution());
                return ret;                
            }


            //-----------------------------------------------------------------
            // 
            //-----------------------------------------------------------------

            if ( action.equals("stop") && db != null ) {
                db.stopExecution();
            }

            if ( db.getDbInExecution() && db_clone == null ) {
                ret.put("status_code", 1);
                ret.put("status_msg", "Wait finish Process in Execution...");
                return ret;
            }


            if (action.equals("logoff")) {
                db.disconnect();
                removeClone(session, db);
                session.removeAttribute(xTabId);
            }

            if (action.equals("commit")) {
                db.commit();
            }

            if (action.equals("rollback")) {
                db.rollback();
            }

            if (action.equals("execute")) {
                String sql  = request.getParameter("sql").toString();
                boolean dbms_output_status = request.getParameter("dbms_output_status").toString().equals("1");

                db.enableDbmsOutput(dbms_output_status);

                sql_tipo = Utils.tipoSQL(sql);

                if (sql_tipo.sql_type == SQLCodeType.SELECT) {
                    sql = Utils.compactSQL(sql);
                    db.executeSelect(sql, true, 50);
                }
                if (sql_tipo.sql_type == SQLCodeType.DML) {
                    sql = Utils.compactSQL(sql);
                    db.executeStatement(sql, true, null);
                }
                if (sql_tipo.sql_type == SQLCodeType.PLSQL_BLOCK) {
                    db.executeStatement(sql, true, null);
                }
                if (sql_tipo.sql_type == SQLCodeType.COMPILE) {
                    db.setDbInCompiler(true);
                    db.executeStatement(sql, false, null);
                    if (db.status_code == 0) {
                        db.allErrors(sql_tipo.object_owner, sql_tipo.object_name);
                        sql_tipo.sql_type = SQLCodeType.SELECT;
                    }
                }
            }


            if (action.equals("save_row_grid")) {
                sql_tipo.sql_type = SQLCodeType.NONE;
                String itens = request.getParameter("itens").toString();
                String rowid = request.getParameter("rowid").toString();
                String sql = Utils.compactSQL(request.getParameter("sql").toString());
                db.executeUpdateFromPrimaryKey(rowid, sql, itens);
            }


            if (action.equals("export_to_file")) {
                String sql = Utils.compactSQL(request.getParameter("sql").toString());
                int file_type = Integer.parseInt(request.getParameter("type").toString());
                String table_name = request.getParameter("table_name").toString();
                ParallelProcess.createInstanceExportToFile(db, sql, file_type, table_name).start();
                ret.put("status_code", 0);
                ret.put("status_msg", "Export started successfully");
                return ret;
            }

            if (action.equals("csv_to_sql")) {
                Part filePart = request.getPart("file_data");
                String file_data = new String( filePart.getInputStream().readAllBytes(), StandardCharsets.UTF_8 );                
                String firstLineTitles = request.getParameter("firstLineTitles").toString();
                ParallelProcess.createInstanceCsvToSql( db, file_data, firstLineTitles.equalsIgnoreCase("true") ).start();
                ret.put("status_code", 0);
                ret.put("status_msg", "Export started successfully");
                return ret;
            }


            if (action.equals("fetch")) {
                db.fetchData(500);
            }


            if (action.equals("workdata_import")) {
                String sql = Utils.compactSQL(request.getParameter("sql").toString());
                ParallelProcess.createInstanceImportFromDb(db, sql).start();
                ret.put("status_code", 0);
                ret.put("status_msg", "Import started successfully");
                return ret;
            }

            if (action.equals("csv_completer")) {
                String sql = Utils.compactSQL(request.getParameter("sql").toString());
                boolean first_line_titles = request.getParameter("first_line_titles").toString().equals("true");
                Part filePart = request.getPart("file_data");
                String csv_data = new String( filePart.getInputStream().readAllBytes(), StandardCharsets.UTF_8 );   
                String file_name = request.getParameter("file_name").toString();
                ParallelProcess.createInstanceCsvCompleter(db, sql, first_line_titles, csv_data, file_name).start();
                ret.put("status_code", 0);
                ret.put("status_msg", "Export started successfully");
                return ret;
            }

        } catch (Exception e) {
            ret.put("status_code", -1);
            ret.put("status_msg", e.getMessage());
            return ret;
        }

        // ---------------------------------------------------------
        // RETURN
        // ---------------------------------------------------------
        DATABASE db_log = (db_clone == null) ? db : db_clone;

        ret.put("ddl", ddl);
        ret.put("status_msg", db_log.status_msg);
        ret.put("status_code", db_log.status_code);
        ret.put("data", db_log.col_data);
        ret.put("columns", db_log.col_names.toArray());
        ret.put("columns_types", db_log.col_types.toArray());
        ret.put("tree", db_log.global_tree_str);
        ret.put("object_tables", db_log.global_tree_tables.toArray());
        ret.put("object_users", db_log.global_tree_users.toArray());           
        ret.put("describe", describe);
        ret.put("explain", explain);
        ret.put("dbms", db_log.getDbmsOutput());
        ret.put("test_procedure", test_procedure_s);
        ret.put("sql_type", sql_tipo.sql_type);
        ret.put("for_update_table", db_log.col_for_update_table + "." + db_log.col_for_update_rowid);
     
        return ret;
    }
}
