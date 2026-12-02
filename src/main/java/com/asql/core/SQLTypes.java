package com.asql.core;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;

import static java.sql.Types.*;

public final class SQLTypes {
  public static final int getTypeID(String paramString) {
    if (paramString == null)
      return VARCHAR;
    String str = paramString.trim().toUpperCase();
    switch (str) {
      case "CHAR":
        return CHAR;
      case "VARCHAR":
        return VARCHAR;
      case "LONGVARCHAR":
        return LONGVARCHAR;
      case "BINARY":
        return BINARY;
      case "VARBINARY":
        return VARBINARY;
      case "LONGVARBINARY":
        return LONGVARBINARY;
      case "NUMERIC":
        return NUMERIC;
      case "DECIMAL":
        return DECIMAL;
      case "BIT":
        return BIT;
      case "TINYINT":
        return TINYINT;
      case "SMALLINT":
        return SMALLINT;
      case "INTEGER":
        return INTEGER;
      case "BIGINT":
        return BIGINT;
      case "REAL":
        return REAL;
      case "FLOAT":
        return FLOAT;
      case "DOUBLE":
        return DOUBLE;
      case "DATE":
        return DATE;
      case "TIME":
        return TIME;
      case "TIMESTAMP":
        return TIMESTAMP;
      case "BLOB":
        return BLOB;
      case "CLOB":
        return CLOB;
      case "BOOLEAN":
        return BOOLEAN;
      default:
        return VARCHAR;
    }

  }

  public static final String getTypeName(int paramInt) {
    switch (paramInt) {
      case CHAR:
        return "CHAR";
      case VARCHAR:
        return "VARCHAR";
      case LONGVARCHAR:
        return "LONGVARCHAR";
      case BINARY:
        return "BINARY";
      case VARBINARY:
        return "VARBINARY";
      case LONGVARBINARY:
        return "LONGVARBINARY";
      case NUMERIC:
        return "NUMERIC";
      case DECIMAL:
        return "DECIMAL";
      case BIT:
        return "BIT";
      case TINYINT:
        return "TINYINT";
      case SMALLINT:
        return "SMALLINT";
      case INTEGER:
        return "INTEGER";
      case BIGINT:
        return "BIGINT";
      case REAL:
        return "REAL";
      case FLOAT:
        return "FLOAT";
      case DOUBLE:
        return "DOUBLE";
      case DATE:
        return "DATE";
      case TIME:
        return "TIME";
      case TIMESTAMP:
        return "TIMESTAMP";
      case BLOB:
        return "BLOB";
      case CLOB:
        return "CLOB";
      case BOOLEAN:
        return "BOOLEAN";
    }
    return "VARCHAR";
  }

  public static final Class getTypeClass(int paramInt) {
    switch (paramInt) {
      case LONGVARCHAR:
      case CHAR:
      case VARCHAR:
        return String.class;
      case NUMERIC:
      case DECIMAL:
        return BigDecimal.class;
      case BIT:
        return Boolean.class;
      case TINYINT:
        return Byte.class;
      case INTEGER:
      case SMALLINT:
        return Integer.class;
      case BIGINT:
        return Long.class;
      case REAL:
        return Float.class;
      case FLOAT:
      case DOUBLE:
        return Double.class;
      case DATE:
        return Date.class;
      case TIME:
        return Time.class;
      case TIMESTAMP:
        return Timestamp.class;
      default:
        return Object.class;
    }
  }





  public static final Object getValue(int paramInt, Object object)
      throws NumberFormatException {
    if (object == null)
      return null;
    switch (paramInt) {
      case LONGVARBINARY:
      case LONGVARCHAR:
      case CHAR:
      case VARCHAR:
      case BLOB:
      case CLOB:
        return object.toString();
      case NUMERIC:
      case DECIMAL:
        return new BigDecimal(object.toString());
      case BIT:
        return Boolean.valueOf(object.toString());
      case TINYINT:
        return Byte.valueOf(object.toString());
      case INTEGER:
      case SMALLINT:
        return Integer.valueOf(object.toString());
      case BIGINT:
        return Long.valueOf(object.toString());
      case REAL:
        return Float.valueOf(object.toString());
      case FLOAT:
      case DOUBLE:
        return Double.valueOf(object.toString());
      case DATE:
        return Date.valueOf(object.toString());
      case TIME:
        return Time.valueOf(object.toString());
      default:
        return object;
    }

  }
}
