package com.asql.pgsql.invoker;

import com.asql.core.Command;
import com.asql.core.ModuleInvoker;
import com.asql.core.CommandLog;
import com.asql.core.SimpleDBRowCache;
import com.asql.pgsql.PgSqlSQLExecutor;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Created by suk on 2017/8/13.
 */
public class DBCommandInvoker implements ModuleInvoker {

    private static final String COLUMNS =
            "SELECT a.attname AS \"Column\", pg_catalog.format_type(a.atttypid, a.atttypmod) AS \"Type\", "
            + "CASE WHEN a.attnotnull THEN 'NO' ELSE 'YES' END AS \"Nullable\", "
            + "pg_catalog.pg_get_expr(d.adbin, d.adrelid) AS \"Default\" "
            + "FROM pg_catalog.pg_attribute a LEFT JOIN pg_catalog.pg_attrdef d "
            + "ON d.adrelid = a.attrelid AND d.adnum = a.attnum "
            + "WHERE a.attrelid = pg_catalog.to_regclass(?) AND a.attnum > 0 "
            + "AND NOT a.attisdropped ORDER BY a.attnum";
    private final PgSqlSQLExecutor executor;
    private final CommandLog out;

    public DBCommandInvoker(PgSqlSQLExecutor executor) {
        this.executor = executor;
        out           = executor.getCommandLog();
    }

    @Override
    public boolean invoke(Command cmd) {
        String[] parts = cmd.command.trim().split("\\s+", 2);
        if (!"DESC".equalsIgnoreCase(parts[0]) && !"DESCRIBE".equalsIgnoreCase(parts[0])) {
            executor.procUnknownCommand(cmd);
            return true;
        }
        String name = parts.length == 2 ? parts[1].replaceFirst(";\\s*$", "").trim() : "";
        if (name.isEmpty()) {
            out.println("Usage: DESCRIBE [schema.]table");
            return true;
        }
        if (executor.checkNotConnected()) {
            return true;
        }
        try (PreparedStatement statement = executor.database.prepareStatement(COLUMNS)) {
            statement.setString(1, name);
            try (ResultSet rows = statement.executeQuery()) {
                SimpleDBRowCache columns = new SimpleDBRowCache();
                executor.fetch(rows, columns, 1600);
                if (columns.getRowCount() == 0) {
                    out.println("No columns found for " + name);
                } else {
                    executor.showDBRowCache(columns, true);
                }
            }
        } catch (SQLException e) {
            out.print(e);
        }
        return true;
    }
}
