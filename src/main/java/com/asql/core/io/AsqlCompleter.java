package com.asql.core.io;

import com.asql.core.DBUtils;
import org.jline.reader.Candidate;
import org.jline.reader.Completer;
import org.jline.reader.LineReader;
import org.jline.reader.ParsedLine;

import java.util.List;

/**
 * Completer for ASQL. It dispatches to sub-completers based on the
 * current arguments.
 */
class AsqlCompleter implements Completer {
    @Override
    public void complete(LineReader reader, ParsedLine line, List<Candidate> candidates) {
        final String bufferStr = reader.getBuffer().substring(0).trim();
        if (bufferStr.startsWith(ConsoleUtils.COMMAND_PREFIX)
                && !bufferStr.startsWith(ConsoleUtils.COMMAND_PREFIX + "all")
                && !bufferStr.startsWith(ConsoleUtils.COMMAND_PREFIX + "sql")) {
            ConsoleUtils.getInstance().getCommandCompleter().complete(reader, line, candidates);
        } else if (DBUtils.getInstance().getDatabaseConnection() != null
                && DBUtils.getInstance().getDatabaseConnection().getSqlCompleter() != null) {
            DBUtils.getInstance().getDatabaseConnection().getSqlCompleter()
                    .complete(reader, line, candidates);
        }
    }
}

// End SqlLineCompleter.java