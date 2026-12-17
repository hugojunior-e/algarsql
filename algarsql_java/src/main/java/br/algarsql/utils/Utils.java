package br.algarsql.utils;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import org.springframework.web.util.HtmlUtils;
import oracle.dbtools.app.Format.Breaks;
import oracle.dbtools.app.Format.BreaksX2;
import oracle.dbtools.app.Format.FlowControl;
import oracle.dbtools.app.Format.InlineComments;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import oracle.dbtools.app.Format;
import oracle.dbtools.app.Format.Case;
import oracle.dbtools.app.Format.Space;

public class Utils {

    public static String formatCode(String code) {
        try {
            Format format = new Format();
            format.options.put("singleLineComments", InlineComments.CommentsUnchanged);
            format.options.put("kwCase", Case.UPPER);
            format.options.put("idCase", Case.NoCaseChange);
            format.options.put("adjustCaseOnly", false);
            format.options.put("formatThreshold", 1);
            format.options.put("alignTabColAliases", false);
            format.options.put("alignTypeDecl", true);
            format.options.put("alignNamedArgs", true);
            format.options.put("alignEquality", true);
            format.options.put("alignAssignments", true);
            format.options.put("alignRight", true);
            format.options.put("identSpaces", 2);
            format.options.put("useTab", false);
            format.options.put("breaksComma", Breaks.After);
            format.options.put("breaksProcArgs", false);
            format.options.put("breaksConcat", false); // Breaks.Before
            format.options.put("breaksAroundLogicalConjunctions", Breaks.Before);
            format.options.put("breaksAfterSelect", false);
            format.options.put("commasPerLine", 0);
            format.options.put("breakOnSubqueries", false);
            format.options.put("breakAnsiiJoin", false);
            format.options.put("breakParenCondition", false);
            format.options.put("maxCharLineSize", 180);
            format.options.put("forceLinebreaksBeforeComment", false);
            format.options.put("extraLinesAfterSignificantStatements", BreaksX2.Keep);
            format.options.put("flowControl", FlowControl.IndentedActions);
            format.options.put("spaceAroundOperators", true);
            format.options.put("spaceAfterCommas", true);
            format.options.put("spaceAroundBrackets", Space.Default);
            return format.format(code);
        } catch (Exception e) {
            return code;
        }
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static String getMyDBUser(String alias, String username) {
        String myuser = "-";
        try {
            Connection conn = DriverManager.getConnection("jdbc:oracle:thin:@" + Constants.FARMPRD_DSN,
                    Constants.FARMPRD_USR, Constants.FARMPRD_PWD);
            Statement st = conn.createStatement();
            ResultSet rs = st.executeQuery(Constants.C_CHANGE_PASSWORD_GET_USER_FOUND
                    .replaceAll("<1>", username)
                    .replaceAll("<2>", alias));

            if (rs.next()) {
                myuser = rs.getString(2);
            }
            rs.close();
            conn.close();
            return myuser;
        } catch (Exception exx) {
            return "ERROR:" + exx.getMessage();
        }
    }

    public static String changePassword(String db_tns, String db_user, String db_password) {
        try {
            Connection conn = DriverManager.getConnection("jdbc:oracle:thin:@" + db_tns,
                    Constants.FARMPRD_USR, Constants.FARMPRD_PWD);
            Statement st = conn.createStatement();
            st.execute(Constants.C_ORACLE_CHANGE_PASSWORD.replaceAll("<1>", db_user).replaceAll("<2>", db_password));
            conn.close();
            return "Success Change Password for user " + db_user;
        } catch (Exception e) {
            return "Error Change Password for user " + db_user + ": " + e.getMessage();
        }
    }

    public static String killMySessionsOracle(String alias, String username) {
        String ret = "";
        try (Connection conn = DriverManager.getConnection("jdbc:oracle:thin:@" + alias,
                Constants.FARMPRD_USR, Constants.FARMPRD_PWD)) {
            List<String> sessions_l = new ArrayList<>();

            Statement st = conn.createStatement();
            ResultSet rs = st.executeQuery(Constants.C_ORACLE_KILL_SESSIONS.replaceAll("<1>", username));
            while (rs.next()) {
                sessions_l.add(rs.getString("k"));
            }
            rs.close();

            for (String sid : sessions_l) {
                ret += "\n" + sid;
                try {
                    st.execute(sid);
                    ret += "\nsucess";
                } catch (Exception exx) {
                    ret += "\\nerror: " + exx.getMessage();;
                }
            }

            try {
                ret += "\n\n\nUnlocking User:";
                st.execute( Constants.C_ORACLE_UNLOCK_USER.replaceAll("<1>", username) );
                ret += "\nsucess";
            } catch (Exception exx) {
                ret += "\nerror: " + exx.getMessage();
            }            
        } catch (Exception e) {
            ret += "ERROR: Database error: " + e.getMessage();
        }
        return ret;
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static String generateFileName(String filename, boolean temp) {

        String data = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());

        String workspace = Paths.get(Constants.WORKDIR, "workspace").toString();
        String tempDir = Paths.get(Constants.WORKDIR, "workspace", "temp").toString();
        String finalName = filename.replace("[]", data);
        new File(workspace).mkdirs();
        new File(tempDir).mkdirs();

        return Paths.get(temp ? tempDir : workspace, finalName).toString();
    }
    // ==========================================================================================
    //
    // ==========================================================================================

    public static Object configValue(String tag, String[] params, String username) {

        if (params == null) {
            params = new String[] { "%", "%" };
        }

        String fileConfig = generateFileName(username.toLowerCase() + ".db", false);
        if (!new File(fileConfig).exists()) {
            return "";
        }
        Connection conn;

        try {
            conn = DriverManager.getConnection("jdbc:sqlite:" + fileConfig);
            Statement st = conn.createStatement();

            if ("SQL_HISTORY".equals(tag)) {
                ResultSet rs = st.executeQuery("select * from sql_history where info like '" + params[0]
                        + "' and dbname like '" + params[1] + "' order by 1 desc");
                List<Map<String, String>> rows = new ArrayList<>();
                while (rs.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    row.put("dt", rs.getString("dt"));
                    row.put("dbname", rs.getString("dbname"));
                    row.put("info", rs.getString("info"));
                    rows.add(row);
                }
                return rows;
            }

            if ("SQL_WORKDATA_LOAD".equals(tag)) {
                HashMap<String, Object> ret = new HashMap<>();

                String db_file = generateFileName(username.toLowerCase() + "_database.db", true);

                if (!new File(db_file).exists()) {
                    ret.put("data", new ArrayList<>());
                    ret.put("columns", new ArrayList<>());
                    ret.put("columns_types", new ArrayList<>());
                    return ret;
                }

                Connection conn2 = DriverManager.getConnection("jdbc:sqlite:" + db_file);
                Statement st2 = conn2.createStatement();
                ResultSet rs2 = st2.executeQuery("SELECT * FROM dados LIMIT 10");
                ResultSetMetaData md = rs2.getMetaData();
                int columnCount = md.getColumnCount();
                List<Map<String, String>> rows = new ArrayList<>();
                List<String> columnNames = new ArrayList<>();
                List<String> columnTypes = new ArrayList<>();
                int flag = 0;
                while (rs2.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    for (int i = 1; i <= columnCount; i++) {
                        String columnName = md.getColumnLabel(i);
                        String value = rs2.getString(i);
                        row.put(columnName, value);
                        if (flag == 0) {
                            columnNames.add(columnName);
                            columnTypes.add(md.getColumnTypeName(i));
                        }
                    }
                    flag = 1;
                    rows.add(row);
                }

                rs2.close();
                st2.close();
                conn2.close();
                ret.put("data", rows);
                ret.put("columns", columnNames);
                ret.put("columns_types", columnTypes);
                return ret;
            }

            if ("SQL_TEMPLATES".equals(tag)) {
                ResultSet rs = st
                        .executeQuery("select * from sql_templates where node like '" + params[0] + "' order by node");
                List<Map<String, Object>> rows = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("node", rs.getString("node"));
                    row.put("info", rs.getString("info"));
                    rows.add(row);
                }
                if (rows.size() == 0) {
                    st.execute("insert into sql_templates(node, info) values ('root|empty_file.sql','-')");
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("node", "root|empty_file.sql");
                    row.put("info", "-");
                    rows.add(row);
                }
                return rows;
            }

            String ret = "";
            ResultSet rs = st.executeQuery("select info from config where node = '" + tag + "'");
            if (rs.next()) {
                ret = rs.getString("info");
            }
            conn.close();

            return ret;
        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static void configSave(String tagName, Object tagValue, String tipo, String username) {

        String fileConfig = generateFileName(username.toLowerCase() + ".db", false);

        try {
            Connection conn = DriverManager.getConnection("jdbc:sqlite:" + fileConfig);
            Statement st = conn.createStatement();

            st.execute("CREATE TABLE if not exists config (node text, info text)");
            st.execute(
                    "CREATE TABLE if not exists sql_history (dt datetime DEFAULT (datetime('now', 'localtime')), dbname text, info text)");
            st.execute("CREATE TABLE if not exists sql_templates(node text unique, info text)");

            // -------------------------------------------------------------
            // CONFIG
            // -------------------------------------------------------------

            if ("CONFIG".equals(tipo)) {
                st.execute("delete from config where node = '" + tagName + "'");
                PreparedStatement ps = conn.prepareStatement("insert into config (node,info) values (?,?)");
                ps.setString(1, tagName);
                ps.setString(2, String.valueOf(tagValue));
                ps.execute();
            }

            // -------------------------------------------------------------
            // SQL_HISTORY
            // -------------------------------------------------------------

            if ("SQL_HISTORY".equals(tipo)) {
                PreparedStatement ps = conn.prepareStatement("insert into sql_history ( dbname,info ) values ( ?,? )");
                ps.setString(1, tagName);
                ps.setString(2, String.valueOf(tagValue));
                ps.execute();
            }

            // -------------------------------------------------------------
            // SQL_TEMPLATES
            // -------------------------------------------------------------

            if ("SQL_TEMPLATES.SAVE".equals(tipo)) {
                PreparedStatement ps = conn.prepareStatement("update sql_templates set info = ? where node = ?");
                ps.setString(1, tagValue.toString());
                ps.setString(2, tagName);
                ps.execute();
            }

            if ("SQL_TEMPLATES.DEL".equals(tipo)) {
                PreparedStatement ps = conn.prepareStatement("delete from sql_templates  where node like ?");
                ps.setString(1, tagName);
                ps.execute();
            }

            if ("SQL_TEMPLATES.RENAME".equals(tipo)) {
                String newTagName = tagValue.toString();
                PreparedStatement ps = conn
                        .prepareStatement("update sql_templates set node = replace(node, ?, ?) where node like ?");
                ps.setString(1, tagName.replace("|%", ""));
                ps.setString(2, newTagName);
                ps.setString(3, tagName);
                ps.execute();
            }
            if ("SQL_TEMPLATES.NEW".equals(tipo)) {
                PreparedStatement ps = conn.prepareStatement("insert into sql_templates(node,info) values (?,?)");
                ps.setString(1, tagName);
                ps.setString(2, tagValue.toString());
                ps.execute();
            }
            conn.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static SQLCodeType tipoSQL(String sql) {
        SQLCodeType ret = new SQLCodeType();
        String x = sql.toUpperCase() + "\n";
        x = x.replaceAll("--.*", "");
        x = x.replaceAll("/\\*.*?\\*/", "");
        if (x.trim().startsWith("CREATE")) {
            Pattern pattern = Pattern.compile("""
                    CREATE\\s+
                    (?:OR\\s+REPLACE\\s+)?
                    (?:EDITIONABLE\\s+|NONEDITIONABLE\\s+)?

                    (PACKAGE\\s+BODY|PACKAGE|FUNCTION|PROCEDURE|SEQUENCE|VIEW)
                    \\s+

                    (?:
                        "?(?<schema>[^\\s".]+)"?\\.
                    )?

                    "?(?<objeto>[^\\s"(]+)"?
                    """, Pattern.CASE_INSENSITIVE | Pattern.DOTALL | Pattern.COMMENTS);

            Matcher match = pattern.matcher(sql);

            if (match.find()) {
                ret.object_type = match.group(1).toUpperCase();
                ret.object_name = match.group("objeto");
                ret.object_owner = match.group("schema");
            }

            ret.sql_type = SQLCodeType.COMPILE;
        }

        else if (x.trim().startsWith("SELECT") || x.trim().startsWith("WITH")) {
            ret.sql_type = SQLCodeType.SELECT;

        } else if (x.trim().startsWith("BEGIN") || x.trim().startsWith("DECLARE")) {
            ret.sql_type = SQLCodeType.PLSQL_BLOCK;
        } else {
            ret.sql_type = SQLCodeType.DML;
        }

        return ret;
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static String htmlTable(List<String> headers, List<Map<String, Object>> rows) {

        StringBuilder html = new StringBuilder();

        html.append("<table>");
        html.append("<tr>");

        // HEADER
        for (String h : headers) {
            html.append("<th>").append(HtmlUtils.htmlEscape(String.valueOf(h))).append("</th>");
        }
        html.append("</tr>");

        // ROWS
        for (Map<String, Object> row : rows) {
            html.append("<tr>");
            for (String h : headers) {
                Object value = row.get(h);
                html.append("<td>")
                        .append((value == null ? "" : String.valueOf(value))) // HtmlUtils.htmlEscape
                        .append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</table>");
        return html.toString();
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static String compactSQL(String sql) {
        if (sql == null) {
            return null;
        }

        sql = sql.trim();

        if (sql.endsWith(";")) {
            sql = sql.substring(0, sql.length() - 1);
        }

        return sql;
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    public static String nvl(Object value, String defaultValue) {
        return value != null ? value.toString() : defaultValue;
    }

    public static String nvl(Object value) {
        return nvl(value, "");
    }


    public static String executePython(AtomicReference<Process> processRef, String code, String u) {
        Path arquivo = null;

        try {

            String fileblocked = Paths.get(Constants.WORKDIR, "blocked.py").toString();

            List<String> listNotAutorized = Files.readAllLines(
                Path.of( fileblocked  ),
                StandardCharsets.UTF_8
            );

            for (String x: listNotAutorized ) {
                if ( code.contains(x) ) {
                    return "Unauthorized Feature..[" + x + "]";
                }
            }


            String tnsNames  = Files.readString(Path.of( Constants.WORKDIR + "/tnsnames.ora"));
            String userNames = Utils.configValue("tnsSaved", null, u).toString();

            arquivo = Files.createTempFile("python_", ".py");
            Files.writeString(arquivo, code, StandardCharsets.UTF_8);
            ProcessBuilder pb = new ProcessBuilder( Constants.PY_BINARY, arquivo.toAbsolutePath().toString() );
            Map<String, String> env = pb.environment();


            for ( String x : tnsNames.split("\n") ) {
                if (x.trim().length() > 0) {
                    String[] dados = x.split("\\|");
                    env.put("DB_TNS_" + dados[0].trim(), dados[1].trim());
                }
            }

            for ( String x: userNames.split("\n") ) {
                if ( x.contains("|") ) {
                    String[] dados = x.split("\\|");
                    env.put("DB_PWD_" + dados[0] + "@" + dados[2], dados[1]);
                }
            }

            pb.redirectErrorStream(true);
            Process process = pb.start();
            processRef.set(process);
            StringBuilder output = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        process.getInputStream(),
                        StandardCharsets.UTF_8))) {

                String linha;

                while ((linha = reader.readLine()) != null) {
                    output.append(linha).append("\n");
                }
            }
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                output.append("\nPython finalizado com código: ").append(exitCode);
            }
            return output.toString();
        } catch (Exception e) {
            return "Erro ao executar Python: " + e.getMessage();

        } finally {
            if (arquivo != null) {
                try {
                    Files.deleteIfExists(arquivo);
                } catch (IOException ignored) {
                }
            }
        }
}

}
