package com.asql.core;

import com.asql.core.io.PromptHandler;

/**
 * Provides information about database connection
 * and its metadata without exposing internal API.
 * Intended to be used by {@link PromptHandler} class
 * and its sub-classes.
 */
public final class ConnectionMetadata {


  public int getIndex() {
    return DBUtils.getInstance().getDatabaseConnections().getIndex();
  }

  public String getDatabaseProductName() {
    DatabaseConnection connection = DBUtils.getInstance().getDatabaseConnection();
    if (connection != null) {
      try {
        return connection.meta.getDatabaseProductName();
      } catch (Exception e) {
        // ignore
      }
    }
    return null;
  }

  public String getUserName() {
    DatabaseConnection connection = DBUtils.getInstance().getDatabaseConnection();
    if (connection != null) {
      try {
        return connection.meta.getUserName();
      } catch (Exception e) {
        // ignore
      }
    }
    return null;
  }

  public String getUrl() {
    DatabaseConnection connection = DBUtils.getInstance().getDatabaseConnection();
    if (connection != null) {
      return connection.getUrl();
    }
    return null;
  }

  public String getCurrentSchema() {
    DatabaseConnection connection = DBUtils.getInstance().getDatabaseConnection();
    if (connection != null) {
      return connection.getCurrentSchema();
    }
    return null;
  }

}

// End ConnectionMetadata.java