package br.algarsql.to;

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

    public String toString() {
        return Utils.nvl( fieldName ) + " = " + Utils.nvl( fieldValue );
    }
    
}
