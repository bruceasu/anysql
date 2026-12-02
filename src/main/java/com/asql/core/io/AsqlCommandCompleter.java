package com.asql.core.io;

import org.jline.builtins.Completers;
import org.jline.reader.Candidate;
import org.jline.reader.Completer;
import org.jline.reader.impl.completer.AggregateCompleter;
import org.jline.reader.impl.completer.ArgumentCompleter;
import org.jline.reader.impl.completer.NullCompleter;
import org.jline.reader.impl.completer.StringsCompleter;
import org.jline.utils.AttributedString;

import java.util.LinkedList;
import java.util.List;

import static com.asql.tools.ASQL.getOpts;
import static com.asql.tools.ASQL.loc;

/**
 * Suggests completions for a command.
 */
public class AsqlCommandCompleter extends AggregateCompleter {
  AsqlCommandCompleter() {
    super(new LinkedList<>());
    List<Completer> completers = new LinkedList<>();

//    for (CommandHandler commandHandler : consoleUtils.getCommandHandlers()) {
//      for (String cmd : commandHandler.getNames()) {
//        List<Completer> compl = new LinkedList<>();
//        final List<Completer> parameterCompleters = commandHandler.getParameterCompleters();
//        if (parameterCompleters.size() == 1
//            && parameterCompleters.iterator().next()
//                instanceof Completers.RegexCompleter) {
//          completers.add(parameterCompleters.iterator().next());
//        } else {
//          final String commandName = ConsoleUtils.COMMAND_PREFIX + cmd;
//          final String helpText = commandHandler.getHelpText();
//          final int firstEndOfLineIndex = helpText.indexOf('\n');
//          compl.add(
//              new StringsCompleter(
//                  new SqlLineCandidate(AttributedString.stripAnsi(commandName), commandName,
//                      loc("command-name"),
//                      firstEndOfLineIndex == -1
//                          ? helpText
//                          : helpText.substring(0, firstEndOfLineIndex),
//                      // there could be whatever else instead helpText
//                      // which is the same for commands with all theirs aliases
//                      null, helpText, true)));
//          compl.addAll(parameterCompleters);
//          compl.add(new NullCompleter()); // last param no complete
//          completers.add(new ArgumentCompleter(compl));
//        }
//      }
//    }

    getCompleters().addAll(completers);
  }

  /**
   * Sqlline candidate showing description depending on
   * showCompletionDescr's property value.
   */
  static class SqlLineCandidate extends Candidate {

    SqlLineCandidate(String value, String displ,
                     String group, String descr, String suffix,
                     String key, boolean complete) {
      super(value, displ, group, descr, suffix, key, complete);
    }

    @Override public String descr() {
      if (getOpts().getShowCompletionDescr()) {
        return super.descr();
      }
      return null;
    }
  }
}

// End SqlLineCommandCompleter.java