package com.asql.tools;

import com.asql.core.DBConnection;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

final class TuiSession implements AutoCloseable {
    static final int PAGE_SIZE = 500;
    private Connection connection;
    private Statement statement;
    private ResultSet rows;
    private boolean positioned;
    private int resultNumber;
    private int pageNumber;

    record Relation(String schema, String name, String sqlName) {}

    List<Relation> connect(String driver, String address, String user, String password)
            throws SQLException {
        Properties properties = DBConnection.getProperties(driver);
        properties.setProperty("connectTimeout", "PGSQL".equals(driver) ? "10" : "10000");
        Connection candidate = DBConnection.getConnection(driver, address, user, password, properties);
        try {
            List<Relation> tables = tables(candidate);
            close();
            connection = candidate;
            return tables;
        } catch (SQLException e) {
            try {
                candidate.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    List<Relation> tables() throws SQLException {
        return tables(connection);
    }

    private List<Relation> tables(Connection connection) throws SQLException {
        DatabaseMetaData metadata = connection.getMetaData();
        String quote = metadata.getIdentifierQuoteString().trim();
        List<Relation> names = new ArrayList<>();
        try (ResultSet rows = metadata.getTables(connection.getCatalog(), null, "%",
                new String[]{"TABLE", "VIEW", "MATERIALIZED VIEW", "PARTITIONED TABLE"})) {
            while (rows.next()) {
                String schema = rows.getString("TABLE_SCHEM");
                String name = rows.getString("TABLE_NAME");
                String sqlName = quote(name, quote);
                if (schema != null && !schema.isEmpty()) {
                    sqlName = quote(schema, quote) + "." + sqlName;
                }
                names.add(new Relation(schema, name, sqlName));
            }
        }
        return names;
    }

    private String quote(String name, String quote) {
        return quote.isEmpty() ? name : quote + name.replace(quote, quote + quote) + quote;
    }

    QueryResult firstPage(String sql, QueryRequest request) throws SQLException {
        closeResults();
        statement = connection.createStatement();
        try {
            request.attach(statement);
            statement.setQueryTimeout(30);
            resultNumber = 0;
            startResult(statement.execute(sql));
            return readPage(request);
        } catch (SQLException e) {
            closeAfterFailure(e);
            throw e;
        } finally {
            request.finish();
        }
    }

    QueryResult nextPage(QueryRequest request) throws SQLException {
        try {
            if (statement == null) {
                throw new SQLException("The result cursor is closed.");
            }
            request.attach(statement);
            return readPage(request);
        } catch (SQLException e) {
            closeAfterFailure(e);
            throw e;
        } finally {
            request.finish();
        }
    }

    private void startResult(boolean hasRows) throws SQLException {
        rows = hasRows ? statement.getResultSet() : null;
        positioned = hasRows && rows.next();
        resultNumber++;
        pageNumber = 0;
    }

    private QueryResult readPage(QueryRequest request) throws SQLException {
        QueryResult page = new QueryResult(resultNumber, ++pageNumber);
        if (rows != null) {
            ResultSetMetaData metadata = rows.getMetaData();
            int columns = metadata.getColumnCount();
            for (int column = 1; column <= columns; column++) {
                page.headers.add(metadata.getColumnLabel(column));
            }
            while (positioned && page.rows.size() < PAGE_SIZE) {
                request.check();
                List<String> values = new ArrayList<>(columns);
                for (int column = 1; column <= columns; column++) {
                    String value = rows.getString(column);
                    values.add(value == null ? "NULL" : value);
                }
                page.rows.add(values);
                positioned = rows.next();
            }
            page.summary = page.rows.size() + " row(s)";
        } else {
            int count = statement.getUpdateCount();
            page.summary = count < 0 ? "Statement completed" : count + " row(s) affected";
        }
        if (!positioned) {
            // getMoreResults closes the previous result set.
            boolean next = statement.getMoreResults();
            if (next || statement.getUpdateCount() != -1) {
                startResult(next);
            } else {
                closeResults();
            }
        }
        page.hasMore = statement != null;
        return page;
    }

    private void closeAfterFailure(SQLException error) {
        try {
            closeResults();
        } catch (SQLException closeError) {
            error.addSuppressed(closeError);
        }
    }

    private void closeResults() throws SQLException {
        try {
            if (statement != null) {
                statement.close();
            }
        } finally {
            statement = null;
            rows = null;
            positioned = false;
        }
    }

    @Override
    public void close() throws SQLException {
        try {
            closeResults();
        } finally {
            if (connection != null) {
                connection.close();
                connection = null;
            }
        }
    }

    static final class QueryResult {
        final List<String> headers = new ArrayList<>();
        final List<List<String>> rows = new ArrayList<>();
        final int resultNumber;
        final int pageNumber;
        String summary;
        boolean hasMore;

        QueryResult(int resultNumber, int pageNumber) {
            this.resultNumber = resultNumber;
            this.pageNumber = pageNumber;
        }
    }
}
