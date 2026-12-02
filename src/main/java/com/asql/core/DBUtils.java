package com.asql.core;

import com.asql.core.io.ConsoleUtils;
import com.asql.tools.ASQL;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.sql.*;
import java.util.Date;
import java.util.*;

import static com.asql.tools.ASQL.*;

public class DBUtils {
    private final DatabaseConnections connections = new DatabaseConnections();
    private final ConsoleUtils console = new ConsoleUtils();
    private final Map<SQLWarning, Date> seenWarnings = new HashMap<>();
    private final ConnectionMetadata connectionMetadata = new ConnectionMetadata();

    public static class DBUtilsHolder {
        public static final DBUtils INSTANCE = new DBUtils();
    }

    public static DBUtils getInstance() {
        return DBUtilsHolder.INSTANCE;
    }

    public static boolean getMoreResults(Statement stmnt) {
        try {
            return stmnt.getMoreResults();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Try to obtain the current size of the specified {@link ResultSet} by
     * jumping to the last row and getting the row number.
     *
     * @param rs the {@link ResultSet} to get the size for
     * @return the size, or -1 if it could not be obtained
     */
    public static int getSize(ResultSet rs) {
        try {
            if (rs.getType() == ResultSet.TYPE_FORWARD_ONLY) {
                return -1;
            }

            rs.last();
            int total = rs.getRow();
            rs.beforeFirst();
            return total;
        } catch (SQLException | AbstractMethodError sqle) {
            return -1;
        }
    }

    private DBUtils() {
    }



    public void runBatch(List<String> statements) {
        try (Statement stmnt = createStatement(3000, 0)) {
            for (String statement : statements) {
                stmnt.addBatch(statement);
            }

            int[] counts = stmnt.executeBatch();
            if (counts == null) {
                counts = new int[0];
            }

            console.output(new AttributedStringBuilder()
                    .append(console.rpad("COUNT", 8), AttributedStyle.BOLD)
                    .append("STATEMENT", AttributedStyle.BOLD)
                    .toAttributedString());

            for (int i = 0; i < counts.length; i++) {
                console.output(new AttributedStringBuilder()
                        .append(console.rpad(counts[i] + "", 8))
                        .append(statements.get(i))
                        .toAttributedString());
            }
        } catch (Exception e) {
            handleException(e);
        }
    }

    public ConnectionMetadata getConnectionMetadata() {
        return connectionMetadata;
    }


    private Driver findRegisteredDriver(String url) {
        for (Enumeration<Driver> drivers = DriverManager.getDrivers();
             drivers.hasMoreElements(); ) {
            Driver driver = drivers.nextElement();
            try {
                if (driver.acceptsURL(url)) {
                    return driver;
                }
            } catch (Exception e) {
                // ignore
            }
        }

        return null;
    }

    public void setCompletions() {
        if (getDatabaseConnection() != null) {
            getDatabaseConnection().setCompletions();
        }
    }

    public Statement createStatement(int timeout, int rowLimit) throws SQLException {
        Statement stmnt = getDatabaseConnection().getConnection().createStatement();
        if (timeout > -1) {
            stmnt.setQueryTimeout(timeout);
        }
        if (rowLimit != 0) {
            stmnt.setMaxRows(rowLimit);
        }

        return stmnt;
    }

    public DatabaseConnection getDatabaseConnection() {
        return connections.current();
    }

    /**
     * Walk through all the known drivers and try to register them.
     */
    public void registerKnownDrivers(List<String> allowedDrivers) {
        if (allowedDrivers == null) {
            return;
        }
        for (String driverName : allowedDrivers) {
            try {
                Class.forName(driverName);
            } catch (Throwable t) {
                // ignore
            }
        }
    }

    public Connection getConnection() {
        if (getDatabaseConnections().current() == null) {
            throw new IllegalArgumentException(loc("no-current-connection"));
        }
        if (getDatabaseConnections().current().connection == null) {
            throw new IllegalArgumentException(loc("no-current-connection"));
        }
        return getDatabaseConnections().current().connection;
    }

    public DatabaseMetaData getDatabaseMetaData() {
        if (getDatabaseConnections().current() == null) {
            throw new IllegalArgumentException(loc("no-current-connection"));
        }
        if (getDatabaseConnections().current().getDatabaseMetaData() == null) {
            throw new IllegalArgumentException(loc("no-current-connection"));
        }
        return connections.current().getDatabaseMetaData();
    }

    public ResultSet getColumns(String table) throws SQLException {
        if (!assertConnection()) {
            return null;
        }

        return getDatabaseConnection().meta.getColumns(
                getDatabaseConnection().meta.getConnection().getCatalog(),
                null,
                table,
                "%");
    }

    public ResultSet getTables(String schemaTemplate) throws SQLException {
        if (!assertConnection()) {
            return null;
        }

        return getDatabaseConnection().meta.getTables(
                getDatabaseConnection().meta.getConnection().getCatalog(),
                schemaTemplate,
                "%",
                new String[]{"TABLE"});
    }

    /**
     * Assert that we have an active, living connection. Print an console.error message
     * if we do not.
     *
     * @return true if there is a current, active connection
     */
    public boolean assertConnection() {
        try {
            if (getDatabaseConnection() == null
                    || getDatabaseConnection().connection == null) {
                return console.error(loc("no-current-connection"));
            }

            if (getDatabaseConnection().connection.isClosed()) {
                return console.error(loc("connection-is-closed"));
            }
        } catch (SQLException sqle) {
            return console.error(loc("no-current-connection"));
        }

        return true;
    }

    /**
     * Ensure that autocommit is on for the current connection
     *
     * @return true if autocommit is set
     */
    public boolean assertAutoCommit() {
        if (!assertConnection()) {
            return false;
        }

        try {
            if (getDatabaseConnection().connection.getAutoCommit()) {
                return console.error(loc("autocommit-needs-off"));
            }
        } catch (Exception e) {
            return console.error(e);
        }

        return true;
    }

    public DatabaseConnections getDatabaseConnections() {
        return connections;
    }

    /**
     * Print out any warnings that exist for the current connection.
     */
    public void showWarnings(boolean show) {
        if (getDatabaseConnection().connection == null) {
            return;
        }

        if (!show) {
            return;
        }

        try {
            showWarnings(getDatabaseConnection().getConnection().getWarnings());
        } catch (Exception e) {
            handleException(e);
        }
    }

    /**
     * Print the specified warning on the console, as well as any warnings that
     * are returned from {@link SQLWarning#getNextWarning}.
     *
     * @param warn the {@link SQLWarning} to print
     */
    public void showWarnings(SQLWarning warn) {
        if (warn == null) {
            return;
        }

        if (seenWarnings.get(warn) == null) {
            // don't re-display warnings we have already seen
            seenWarnings.put(warn, new Date());
            handleSQLException(warn);
        }

        SQLWarning next = warn.getNextWarning();
        if (next != warn) {
            showWarnings(next);
        }
    }

    public Dialect getDialect() {
        final DatabaseConnection databaseConnection = getDatabaseConnection();
        return databaseConnection == null || databaseConnection.getDialect() == null
                ? DialectImpl.getDefault()
                : databaseConnection.getDialect();
    }

    /**
     * Looks for a driver with a particular URL. Returns the name of the class
     * if found, null if not found.
     */
    public String scanForDriver(String url) {
        try {
            // already registered
            Driver driver;
            if ((driver = findRegisteredDriver(url)) != null) {
                return driver.getClass().getCanonicalName();
            }

            if ((driver = findRegisteredDriver(url)) != null) {
                return driver.getClass().getCanonicalName();
            }

            return null;
        } catch (Exception e) {
            console.debug(e.toString());
            return null;
        }
    }
}