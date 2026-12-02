package com.asql.tools;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/** One execution or fetch. Cancellation must not carry over to the next request. */
final class QueryRequest {
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private Statement statement;

    synchronized void attach(Statement statement) throws SQLException {
        check();
        this.statement = statement;
    }

    synchronized void finish() {
        statement = null;
    }

    void check() throws SQLException {
        if (cancelled.get()) {
            throw new SQLException("Request cancelled", "57014");
        }
    }

    boolean wasCancelled() {
        return cancelled.get();
    }

    void cancel() {
        if (cancelled.compareAndSet(false, true)) {
            CompletableFuture.runAsync(this::cancelActiveStatement);
        }
    }

    private void cancelActiveStatement() {
        try {
            // A driver may ignore cancel() just before execute() begins.
            while (cancelIfAttached()) {
                Thread.sleep(150);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (SQLException ignored) {
            // Some drivers complete or close the statement during cancellation.
        }
    }

    private synchronized boolean cancelIfAttached() throws SQLException {
        if (statement == null) {
            return false;
        }
        statement.cancel();
        return true;
    }
}
