package com.asql.core.io;

import org.jline.terminal.Terminal;

import java.sql.SQLException;

/**
 * A signal handler for SQLLine that interprets Ctrl-C as a request to cancel
 * the currently executing query.
 */
public class AsqlSignalHandler implements Terminal.SignalHandler {
  private DispatchCallback dispatchCallback;

  /**
   * Sets the dispatch callback to be alerted by signals.
   *
   * @param dispatchCallback statement affected
   */
  public void setCallback(DispatchCallback dispatchCallback) {
    this.dispatchCallback = dispatchCallback;
  }

  public void handle(Terminal.Signal sig) {
    try {
      synchronized (this) {
        if (dispatchCallback != null) {
          dispatchCallback.forceKillSqlQuery();
          dispatchCallback.setToCancel();
        }
      }
    } catch (SQLException ex) {
      throw new RuntimeException(ex);
    }
  }
}

// End SqlLineSignalHandler.java