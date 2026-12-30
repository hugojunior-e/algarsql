package br.algarsql.utils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

public class ParallelProcess extends Thread {
    private static final int WDM_EXPORT_TO_FILE  = 0;
    private static final int WDM_CSV_COMPLETER   = 1;
    private static final int WDM_CSV_TO_SQL    = 2;
    private static final int WDM_IMPORT_FROM_DB  = 4;


    private DATABASE db;
    private String sql;
    private int file_type;
    private String file_name;
    private String table_name;
    private int i_block;
    private boolean first_line_titles;
    private String csv_data;

    // ==========================================================================================
    //
    // ==========================================================================================

    public static ParallelProcess createInstanceExportToFile(DATABASE db, String sql, int file_type, String table_name) {
        ParallelProcess p = new ParallelProcess();
        db.status_msg = "In Progress...";
        p.i_block = WDM_EXPORT_TO_FILE;
        p.db = db;
        p.sql = sql;
        p.file_type = file_type;
        p.table_name = table_name;
        db.status_code_parallel = 1;
        String logg = String.format("[%d] [%s]",file_type, table_name);
        Utils.configSave(db.getDbName(), "/* EXPORTER_1 " + logg + " */" + sql, "SQL_HISTORY", db.username);
        return p;
    }

    public static ParallelProcess createInstanceCsvCompleter(DATABASE db, String sql, boolean first_line_titles,   String csv_data, String file_name) {
        ParallelProcess p = new ParallelProcess();
        db.status_msg = "In Progress...";
        p.i_block = WDM_CSV_COMPLETER;
        p.db = db;
        p.sql = sql;
        p.first_line_titles = first_line_titles;
        p.csv_data = csv_data;
        p.file_name = file_name;
        db.status_code_parallel = 1;
        Utils.configSave(db.getDbName(), "/* EXPORTER_2 */" + sql, "SQL_HISTORY", db.username);
        return p;
    }

    public static ParallelProcess createInstanceImportFromDb(DATABASE db, String sql) {
        ParallelProcess p = new ParallelProcess();
        db.status_msg = "In Progress...";
        p.i_block = WDM_IMPORT_FROM_DB;
        p.db = db;
        p.sql = sql;
        db.status_code_parallel = 1;
        Utils.configSave(db.getDbName(), "/* EXPORTER_3 */" + sql, "SQL_HISTORY", db.username);
        return p;
    }    


    public static ParallelProcess createInstanceCsvToSql(DATABASE db, String csv_data, boolean firstLineTitles) {
        ParallelProcess p = new ParallelProcess();
        db.status_msg = "In Progress...";
        p.i_block = WDM_CSV_TO_SQL;
        p.db = db;
        p.csv_data = csv_data;
        p.first_line_titles = firstLineTitles;
        db.status_code_parallel = 1;
        Utils.configSave(db.getDbName(), "/* EXPORTER_4 */", "SQL_HISTORY", db.username);
        return p;
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    private String toSQLiteType(String jdbcType) {
        if ( jdbcType.contains("INT") || jdbcType.contains("NUMBER") )
            return "INTEGER";

        if ( jdbcType.contains("LOB")  || jdbcType.contains("BINARY") )
            return "BLOB";

        if ( jdbcType.contains("FLOAT")  || jdbcType.contains("REAL")  || jdbcType.contains("DOUBLE")   || jdbcType.contains("NUMERI")  || jdbcType.contains("DECIM") )
            return "REAL";

        return "TEXT";
    }


    // ==========================================================================================
    //
    // ==========================================================================================

    private void exportToFile() {
        String[] l_filenames = new String[] {"exported_to_insert.sql", "exported.csv", "exported.xlsx", "database.db"};
        db.status_msg = "Exporting data....";

        try {
            db.executeSelect(sql, false, DATABASE.FETCH_NONE);
            db.status_msg = "Exporting data ( preparing )....";

            ResultSet rs = db.getResultSet();

            if (db.status_code != DATABASE.STATUS_CODE_SUCC ) {
                return;
            }
            String file_path = Utils.generateFileName(db.username +  "-[]-" + l_filenames[file_type], true);
            int qtd = 0;

            // --
            // -- INSERT SCRIPT
            // --

            if (file_type == 0) {
                String s_insert_title = " INSERT INTO " + table_name + " ("  + String.join(", ", db.col_names) + ") VALUES (%s)";
                FileWriter fw = new FileWriter(file_path);
                while ( rs.next() ) {
                    List<String> values = new ArrayList<>();
                    for ( String colName : db.col_names ) {
                        Object v = rs.getObject(colName);
                        if ( v == null ) {
                            values.add("null");
                        }
                        else {
                            String s = "'" + v.toString().replace("'", "''") + "'";

                            if (v instanceof java.util.Date || v instanceof java.sql.Date || v instanceof java.sql.Timestamp) {
                                s = "to_date('" + db.sdf.format(v).replaceAll("/", "-") + "','DD-MM-YYYY HH24:MI:SS')";
                            }                        
                            values.add(s);
                        }
                    }
                    String s_insert = String.format(s_insert_title, String.join(", ", values));
                    fw.write(s_insert + ";\n");
                    qtd++;
                    db.status_msg = "Exporting data.... " + qtd + " records exported.";
                }
                fw.close();
                rs.close();
            }

            // --
            // -- CSV SCRIPT
            // --

            if (file_type == 1) {
                FileWriter fw = new FileWriter(file_path);
                for (String colName : db.col_names) {
                    fw.write(colName + ";");
                }
                fw.write("\n");

                while ( rs.next() ) {
                    List<String> values = new ArrayList<>();
                    for ( String colName : db.col_names ) {
                        values.add("\"" + Utils.nvl(rs.getObject(colName),"") + "\"");
                    }
                    String s_insert = String.join(";", values);
                    fw.write(s_insert + ";\n");
                    qtd++;
                    db.status_msg = "Exporting data.... " + qtd + " records exported.";
                }
                fw.close();
                rs.close();
            }

            // --
            // -- EXCEL SCRIPT
            // --

            if (file_type == 2) {
                SXSSFWorkbook workbook = new SXSSFWorkbook(100);
                workbook.setCompressTempFiles(true); // comprime os arquivos temporários
                Sheet sheet = workbook.createSheet("Dados");
                int rowNum = 0;
                Row header = sheet.createRow(rowNum++);
                for (int i = 0; i < db.col_names.size(); i++) {
                    header.createCell(i).setCellValue( db.col_names.get(i) );
                }
                qtd = 0;
                while ( rs.next() ) {
                    Row row = sheet.createRow(rowNum++);
                    for (int i = 0; i < rs.getMetaData().getColumnCount(); i++) {
                        String value = rs.getString(i+1);
                        row.createCell(i).setCellValue(value == null ? "" : value);
                    }
                    qtd++;
                    db.status_msg = "Exporting data.... " + qtd + " records exported.";
                    if (qtd % 1000 == 0) {
                        ((org.apache.poi.xssf.streaming.SXSSFSheet) sheet).flushRows(100);
                    }
                }
                try (FileOutputStream fos = new FileOutputStream(file_path)) {
                    workbook.write(fos);
                }
                workbook.dispose();
                workbook.close();
                rs.close();
            }

            // --
            // -- SQLITE SCRIPT
            // --

            if (file_type == 3) {
                Class.forName("org.sqlite.JDBC");
                file_path = Utils.generateFileName( db.username.toLowerCase() + "_" + l_filenames[file_type], true);

                Connection sqlite = DriverManager.getConnection("jdbc:sqlite:" + file_path);
                Statement st = sqlite.createStatement();
                st.executeUpdate("DROP TABLE IF EXISTS dados");

                // CRIA A TABELA
                StringBuilder create = new StringBuilder();
                create.append("CREATE TABLE dados(");

                for (int i = 1; i <= db.col_names.size(); i++) {
                    if (i > 1)
                        create.append(",");
                    create.append("\"")
                    .append( db.col_names.get(i-1) )
                    .append("\" ")
                    .append( toSQLiteType( db.col_types.get(i-1).toString() ) );
                }
                create.append(")");
                st.executeUpdate(create.toString());

                // INSERT
                StringBuilder insert = new StringBuilder();
                insert.append("INSERT INTO dados VALUES(");
                for (int i = 1; i <= db.col_names.size(); i++) {
                    if (i > 1)
                        insert.append(",");
                    insert.append("?");
                }
                insert.append(")");
                PreparedStatement ps = sqlite.prepareStatement(insert.toString());
                sqlite.setAutoCommit(false);

                // EXPORTA DOS DADOS
                while ( rs.next() ) {
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                        Object value = rs.getObject(i);

                        if ( value == null ) {
                            value = "";
                            
                        } else if ( db.col_types.get(i-1).toUpperCase().contains("LOB")) {
                            if (value instanceof Clob) {
                                Clob clob = (Clob) value;
                                value = clob.getSubString(1, (int) clob.length());
                            } else if (value instanceof Blob) {
                                Blob blob = (Blob) value;
                                value = new String(blob.getBytes(1, (int) blob.length()));
                            }
                        } else if (value instanceof java.sql.Timestamp || value instanceof java.sql.Date || value instanceof java.util.Date) {
                            value = db.sdf.format(value); 
                        } else {
                            value = value.toString();
                        }
                        ps.setString(i, value.toString());
                    }
                    ps.addBatch();
                    qtd++;
                    db.status_msg = "Exporting data.... " + qtd + " records exported.";
                }
                ps.executeBatch();
                sqlite.commit();
                ps.close();
                st.close();
                sqlite.close();
                rs.close();
            }

            if (file_type == 3) {
                db.status_msg = "Data exported successfully!";
            } else {
                String ffp = new File(file_path).getName();
                db.status_msg = "<a style=\"cursor: pointer;\" onclick=\"js_download('" + ffp  + "')\"> download file </a>";
            }
        } catch (Exception e) {
            db.status_msg = "ERROR: Exporting data...." + e.getMessage();
        }
    }


    // ==========================================================================================
    //
    // ==========================================================================================

    private void csvCompleter() {
        String[] lines = csv_data.split("\n");
        String f_saved_download = db.username.toLowerCase() + "-[]-" + file_name + ".completed";
        String fsaved = Utils.generateFileName(f_saved_download, true);
        boolean isSelect = this.sql.toUpperCase().trim().startsWith("SELECT");
        int qtd_records = 0;

        try (FileWriter fw = new FileWriter(fsaved)) {
            for (int i = 0; i < lines.length; i++) {

                if (i == 0 && first_line_titles) {
                    continue;
                }

                String line = lines[i].trim();

                String[] records = line.split(";");
                String sql_aux = sql;

                for (int reg = 0; reg < records.length; reg++) {
                    sql_aux = sql_aux.replace("<" + reg + ">", records[reg].trim());
                }

                if ( isSelect ) {
                    db.executeSelect(sql_aux, false, 1);
                    if ( db.status_code != DATABASE.STATUS_CODE_SUCC ) {
                        db.status_msg = "ERROR: Executing SQL for line " + (i + 1) + ": " + db.status_msg;
                        return;
                    }
                    
                    for ( Map<String, Object> info : db.col_data ) {
                        for (int idx = 0; idx < info.size(); idx++) {
                            String value = info.get( db.col_names.get(idx) ).toString();
                            line += ";" + value;
                        }
                        fw.write(line + "\n");
                    }
                } else {
                    db.executeStatement(sql_aux, false, null);
                    if ( db.status_code != DATABASE.STATUS_CODE_SUCC ) {
                        throw new Exception(db.status_msg);
                    }
                }
                qtd_records++;

                db.status_msg = "Process Record " + qtd_records + "....";
            }

            String ffp = new File(fsaved).getName();
            if ( isSelect ) {
                db.status_msg = "<a style=\"cursor: pointer;\" onclick=\"js_download('" + ffp + "')\"> download file </a>";
            } else {
                db.status_msg = "SUCCESS - Imported Records - " + qtd_records;
            }
        } catch (Exception e) {
            db.status_msg = "ERROR: Exporting data...." + e.getMessage();
        }
    }


    // ==========================================================================================
    //
    // ==========================================================================================

    public void inputFromDatabase() {
        try{
            String sqlInsert = this.sql;
            List<String> tags = new ArrayList<>();
            Pattern p = Pattern.compile("<([^>]+)>");
            Matcher m = p.matcher(sqlInsert);
            while (m.find()) {
                tags.add(m.group(1));
            }        
            String sqlPreparada = sqlInsert.replaceAll("<[^>]+>", "?");
            String db_file = Utils.generateFileName(db.username.toLowerCase() + "_database.db", true);
            Connection conn2 = DriverManager.getConnection("jdbc:sqlite:" + db_file);
            Statement st2 = conn2.createStatement();
            ResultSet rs2 = st2.executeQuery("SELECT * FROM dados");

            java.sql.PreparedStatement ps = db.getDBConnection().prepareStatement(sqlPreparada);
            int batchSize = 1000;
            int count = 0;
            while (rs2.next()) {
                int idx = 1;
                for ( String n: tags ) {
                    ps.setObject(idx, rs2.getObject(n));
                    idx++;
                }
                ps.addBatch();
                count++;
                if (count % batchSize == 0) {
                    ps.executeBatch();
                    ps.clearBatch();
                    ps = db.getDBConnection().prepareStatement(sqlPreparada);
                }
                db.status_msg = "Imported " + count + " records.";
            }
            ps.executeBatch();
            ps.close();
            
            rs2.close();
            st2.close();
            conn2.close();        
            db.status_msg = "Data imported successfully!";
        } catch (Exception e) {
            db.status_msg = "ERROR: Importing data...." + e.getMessage();
        }
    }

    // ==========================================================================================
    //
    // ==========================================================================================

    private void csvToSql() {
        try {
            if ( db.getDBConnection().getMetaData().getDatabaseProductName().equalsIgnoreCase("oracle") == false ) {
                db.status_msg = "ERROR: Not Oracle Database Detected...";
                return;
            }

            String[] lines = this.csv_data.split("\n");
            String SQL = "INSERT INTO SYS.PLAN_TABLE$( ID, REMARKS ) VALUES ( ?, ? )";
            db.executeStatement("DELETE FROM SYS.PLAN_TABLE$", false, null);
            java.sql.PreparedStatement ps = db.getDBConnection().prepareStatement(SQL);
            String cols = "";
            
            for ( int i=0; i < lines.length; i++ ) {
                if (i == 0) {
                    String[] rrow = lines[i].split(";");
                    int qtd = rrow.length;
                    for ( int j=1; j <= qtd; j++) {
                        String colName = this.first_line_titles ? rrow[j-1] : ("col" + j);

                        colName = java.text.Normalizer
                                    .normalize(colName, java.text.Normalizer.Form.NFD)
                                    .trim()
                                    .replaceAll("\\p{M}", "")
                                    .replaceAll("[^a-zA-Z0-9_-]", " ")
                                    .replaceAll(" ", "_")
                                    .toLowerCase();

                        cols += ",\n       REGEXP_SUBSTR(REMARKS, '([^;]*)(;|$)', 1, " + j + ", NULL, 1) AS f_" + colName;
                    }
                    if ( this.first_line_titles ) {
                        continue;
                    }
                }
                ps.setInt(1, i );
                ps.setString(2, lines[i] );
                ps.addBatch();
                db.status_msg = "Importing record.... " + i;
            }
            ps.executeBatch();
            ps.close();

            db.status_msg = "SQL DATA:\nSELECT * FROM (\nSELECT ID" + cols + "\n  FROM SYS.PLAN_TABLE$\n) " ;
        } catch (Exception e) {
            db.status_msg = "ERROR: Importing data...." + e.getMessage();
        }        
    }    

    // ==========================================================================================
    //
    // ==========================================================================================    

    @Override
    public void run() {
        if (i_block == WDM_EXPORT_TO_FILE) {
            exportToFile();
        } else if (i_block == WDM_CSV_COMPLETER) {
            csvCompleter();
        } else if (i_block == WDM_IMPORT_FROM_DB) {
            inputFromDatabase();
        } else if (i_block == WDM_CSV_TO_SQL) {
            csvToSql();
        }
        db.status_code_parallel = 0;
    }
}
