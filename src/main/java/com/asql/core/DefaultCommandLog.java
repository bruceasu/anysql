package com.asql.core;

public class DefaultCommandLog extends OutputCommandLog {
  public DefaultCommandLog(CommandExecutor paramCommandExecutor) {
    super(paramCommandExecutor, System.out);
  }

  public void close() {
  }
}
