package com.asql.core.io;

import com.asql.core.DBUtils;
import org.jline.reader.Candidate;
import org.jline.reader.Completer;
import org.jline.reader.LineReader;
import org.jline.reader.ParsedLine;
import org.jline.reader.impl.completer.StringsCompleter;

import java.util.List;

/**
 * Suggests completions for table names.
 */
class TableNameCompleter implements Completer {
  private ConsoleUtils consoleUtils;

  TableNameCompleter(ConsoleUtils consoleUtils) {
    this.consoleUtils = consoleUtils;
  }

  @Override public void complete(LineReader lineReader, ParsedLine parsedLine,
      List<Candidate> list) {
    if (DBUtils.getInstance().getDatabaseConnection() == null) {
      return;
    }

    new StringsCompleter(DBUtils.getInstance().getDatabaseConnection().getTableNames(true))
        .complete(lineReader, parsedLine, list);
  }
}

// End TableNameCompleter.java