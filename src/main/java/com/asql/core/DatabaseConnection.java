package com.asql.core;

import com.asql.core.io.ConsoleUtils;
import com.asql.core.io.SqlCompleter;
import org.jline.reader.Completer;
import org.jline.reader.impl.completer.ArgumentCompleter;

import java.lang.reflect.Proxy;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.asql.tools.ASQL.*;

/**
 * Holds a database connection, credentials, and other associated state.
 */
public class DatabaseConnection {

    Connection connection;
    DatabaseMetaData meta;
    private final String driver;
    private final String url;
    private final Properties info;
    private String nickname;
    private Schema schema = null;
    private Completer sqlCompleter = null;
    private Dialect dialect;
    private ConsoleUtils console = ConsoleUtils.getInstance();

    public DatabaseConnection(
            String driver, String url, String username, String password,
            Properties properties) {
        this.driver = driver;
        this.url = url;
        this.info = properties == null ? new Properties() : properties;
        if (username != null) {
            this.info.put("user", username);
        }
        if (password != null) {
            this.info.put("password", password);
        }
    }


    @Override
    public String toString() {
        return getUrl() + "";
    }

    public void setCompletions() {
        final boolean skipMeta = getOpts().getFastConnect();
        // setup the completer for the database
        sqlCompleter = new ArgumentCompleter(new SqlCompleter(skipMeta));
        // not all argument elements need to hold true
        ((ArgumentCompleter) sqlCompleter).setStrict(false);
    }

    /**
     * Initializes a syntax rule for a given database connection.
     *
     * <p>The rule is good for different highlighter and completer instances,
     * but not necessarily for other database connections (because it
     * depends on the set of keywords and identifier quote string).
     */
    private void initSyntaxRule() throws SQLException {
        // Deduce the string used to quote identifiers.
        // For example, Oracle
        // uses double-quotes:
        //   SELECT * FROM "My Schema"."My Table"
        String identifierQuoteString = meta.getIdentifierQuoteString();
        if (identifierQuoteString.length() > 1) {
            console.error("Identifier quote string is '" + identifierQuoteString
                    + "'; quote strings longer than 1 char are not supported");
            identifierQuoteString = null;
        }
        final String productName = meta.getDatabaseProductName();
        final Set<String> keywords =
                Stream.of(meta.getSQLKeywords().split(","))
                        .collect(Collectors.toSet());
        dialect = DialectImpl.create(keywords, identifierQuoteString,
                productName, meta.storesLowerCaseIdentifiers(),
                meta.storesUpperCaseIdentifiers(), meta.getExtraNameCharacters());
    }

    /**
     * Connection to the specified data source.
     */
    public boolean connect() throws SQLException {
        try {
            if (driver != null && driver.length() != 0) {
                Class.forName(driver);
            }
        } catch (ClassNotFoundException cnfe) {
            return console.error(cnfe);
        }

        boolean foundDriver = false;
        Driver theDriver = null;
        try {
            theDriver = DriverManager.getDriver(url);
            foundDriver = theDriver != null;
        } catch (Exception e) {
            // ignore
        }

        if (!foundDriver) {
            console.output(loc("autoloading-known-drivers", url));
        }

        try {
            close();
        } catch (Exception e) {
            return console.error(e);
        }

        // Avoid using DriverManager.getConnection(). It is a synchronized
        // method and thus holds the lock while making the connection.
        // Deadlock can occur if the driver's connection processing uses any
        // synchronized DriverManager methods.  One such example is the
        // RMI-JDBC driver, whose RJDriverServer.connect() method uses
        // DriverManager.getDriver(). Because RJDriverServer.connect runs in
        // a different thread (RMI) than the getConnection() caller (here),
        // this sequence will hang every time.
/*
          connection = DriverManager.getConnection (url, username, password);
*/
        // Instead, we use the driver instance to make the connection

        connection = theDriver.connect(url, info);
        meta = (DatabaseMetaData) Proxy.newProxyInstance(
                DatabaseMetaData.class.getClassLoader(),
                new Class[]{DatabaseMetaData.class},
                new DatabaseMetaDataHandler(connection.getMetaData()));
        try {
            console.debug(
                    loc("connected",
                            meta.getDatabaseProductName(),
                            meta.getDatabaseProductVersion()));
        } catch (Exception e) {
            handleException(e);
        }

        try {
            console.debug(
                    loc("driver",
                            meta.getDriverName(),
                            meta.getDriverVersion()));
        } catch (Exception e) {
            handleException(e);
        }

        try {
            connection.setAutoCommit(getOpts().getAutoCommit());
            autocommitStatus(connection);
        } catch (Exception e) {
            handleException(e);
        }

        try {
            connection.setReadOnly(getOpts().getReadOnly());
        } catch (Exception e) {
            handleException(e);
        }

        try {
            initSyntaxRule();
        } catch (Exception e) {
            handleException(e);
        }

        DBUtils.getInstance().showWarnings(true);

        return true;
    }

    public void readonlyStatus(Connection c) throws SQLException {
        console.debug(loc("readonly-status", c.isReadOnly() + ""));
    }

    public void autocommitStatus(Connection c) throws SQLException {
        console.debug(loc("autocommit-status", c.getAutoCommit() + ""));
    }

    public Connection getConnection() throws SQLException {
        if (connection != null) {
            return connection;
        }

        connect();
        DBUtils.getInstance().setCompletions();
        return connection;
    }

    public void reconnect() throws Exception {
        close();
        getConnection();
    }

    public void close() {
        try {
            try {
                if (connection != null && !connection.isClosed()) {
                    console.debug(
                            loc("closing", connection.getClass().getName()));
                    connection.close();
                }
            } catch (Exception e) {
                handleException(e);
            }
        } finally {
            connection = null;
            meta = null;
            schema = null;
        }
    }

    public Collection<String> getTableNames(boolean force) {
        return getSchema().getSchema2tables().values().stream()
                .map(Map::keySet).flatMap(Collection::stream)
                .collect(Collectors.toSet());
    }

    public Schema getSchema(boolean force) {
        if (schema == null || force) {
            schema = new Schema();
        }
        return schema;
    }

    public Schema getSchema() {
        return getSchema(false);
    }

    public DatabaseMetaData getDatabaseMetaData() {
        return meta;
    }

    public String getUrl() {
        return url;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public Completer getSqlCompleter() {
        return sqlCompleter;
    }

    public Dialect getDialect() {
        return dialect;
    }

    public DatabaseMetaData getMeta() {
        return meta;
    }

    public String getCurrentSchema() {
        try {
            return connection.getSchema();
        } catch (Exception e) {
            // ignore
            return null;
        }
    }

    /**
     * Schema.
     */
    public class Schema {
        private Map<String, Map<String, Set<String>>> schema2tables;

        public Map<String, Map<String, Set<String>>> getSchema2tables() {
            if (schema2tables != null) {
                return schema2tables;
            }

            schema2tables = new HashMap<>();

            try (ResultSet rs = getDatabaseMetaData()
                    .getTables(getConnection().getCatalog(),
                            null, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    final String tableSchema = rs.getString("TABLE_SCHEM");
                    schema2tables.computeIfAbsent(tableSchema, k -> new HashMap<>());
                    schema2tables.get(tableSchema).put(rs.getString("TABLE_NAME"), null);
                }
            } catch (Throwable t) {
                // ignore
            }

            return schema2tables;
        }


        public Set<String> getColumnNames(String schemaName, String tableName) {
            Map<String, Set<String>> table2Column = schema2tables.get(schemaName);
            if (schemaName == null) {
                schema2tables.putIfAbsent(null, new HashMap<>());
                table2Column = schema2tables.get(null);
            }
            if (table2Column == null) {
                return Collections.emptySet();
            }
            if (table2Column.get(tableName) != null) {
                return table2Column.get(tableName);
            }
            try (ResultSet rs = getDatabaseMetaData().getColumns(
                    getConnection().getCatalog(), schemaName, tableName, "%")) {
                table2Column.put(tableName, new HashSet<>());
                while (rs.next()) {
                    final String columnName = rs.getString("COLUMN_NAME");
                    table2Column.get(tableName).add(columnName);
                }
            } catch (Throwable t) {
                // ignore
            }
            table2Column.putIfAbsent(tableName, Collections.emptySet());
            return table2Column.get(tableName);
        }
    }
}

// End DatabaseConnection.java