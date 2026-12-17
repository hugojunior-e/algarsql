package br.algarsql.to;

import java.sql.Clob;

import br.algarsql.utils.Utils;

public class DBRecord {
    String fieldName;
    Object fieldValue;

    public String getFieldName() {
        return fieldName;
    }

    public Object getFieldValue() {
        return fieldValue;
    }

    public DBRecord(String fieldName, Object fieldValue) {
        this.fieldName = fieldName;
        this.fieldValue = fieldValue;
    }

    @Override
    public String toString() {
        Object value = fieldValue;

        if (value instanceof Clob) {
            try {
                Clob clob = (Clob) value;
                value = clob.getSubString(1, (int) clob.length());
            } catch (Exception e) {
                value = "[ERRO AO LER CLOB: " + e.getMessage() + "]";
            }
        }

        return Utils.nvl(fieldName) + " = " + Utils.nvl(value);
    }
    
}
