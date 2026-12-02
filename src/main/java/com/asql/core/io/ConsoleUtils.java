package com.asql.core.io;

import com.asql.core.*;
import org.jline.reader.*;
import org.jline.reader.impl.history.DefaultHistory;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.*;
import java.util.function.Supplier;

import static com.asql.tools.ASQL.*;
import static org.jline.keymap.KeyMap.alt;
import static org.jline.keymap.KeyMap.ctrl;

public class ConsoleUtils {


    private static final String SEPARATOR = System.getProperty("line.separator");

    public static final class ConsoleUtilsHolder {
        public static final ConsoleUtils INSTANCE = new ConsoleUtils();
    }

    public static ConsoleUtils getInstance() {
        return ConsoleUtilsHolder.INSTANCE;
    }

    private boolean exit = false;
    /**
     * Whether we are currently prompting for input (say, user name or
     * password). If prompting, we ignore trailing linefeeds, but for SQL input we
     * include them in a multi-line command.
     */
    private boolean prompting = false;

    public static final String COMMAND_PREFIX = "!";
    private Set<Driver> drivers = null;

    private PrintStream outputStream;
    private PrintStream errorStream;
    private LineReader lineReader;
    private Terminal terminal;
    History fileHistory = new DefaultHistory();
    final DispatchCallback callback = new DispatchCallback();
//    private Application application;
//    private Config appConfig;

    private final AsqlSignalHandler signalHandler;
    private final Completer sqlLineCommandCompleter;

    static {
        String testClass = "org.jline.reader.LineReader";
        try {
            Class.forName(testClass);
        } catch (Throwable t) {
            String message = locStatic(System.err, "jline-missing", testClass);
            throw new ExceptionInInitializerError(message);
        }
    }


    public ConsoleUtils() {

        try {
            outputStream = new PrintStream(System.out, true, StandardCharsets.UTF_8.name());
            errorStream = new PrintStream(System.err, true, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            handleException(e);
        }


        sqlLineCommandCompleter = new AsqlCommandCompleter();
        signalHandler = new AsqlSignalHandler();
    }


    /**
     * Runs SQLLine, accepting input from the given input stream,
     * dispatching it to the appropriate
     *
     * <p>Before you invoke this method, you can redirect output by
     * calling {@link #setOutputStream(OutputStream)}
     * and/or {@link #setErrorStream(OutputStream)}.
     *
     * @param inputStream Input stream
     * @throws IOException if SQLLine cannot obtain
     *                     history file or start console reader
     */
    public void begin(InputStream inputStream) throws IOException {
        try {
            getOpts().load();
        } catch (Exception e) {
            handleException(e);
        }

        lineReader = getConsoleReader(inputStream, fileHistory);
        try {
            info(getApplicationTitle());
        } catch (Exception e) {
            handleException(e);
        }

        // basic setup done. From this point on, honor opts value for showing
        // exception
        terminal = lineReader.getTerminal();

    }

    public String readLine(boolean saveHistory) {
        try {
            if (lineReader == null) {
                begin(null);
            }
            // Execute one instruction; terminate on executing a script if
            // there is an error.
            signalHandler.setCallback(callback);
            final String input = lineReader.readLine(
                    getPromptHandler().getPrompt().toAnsi(terminal),
                    getPromptHandler().getRightPrompt().toAnsi(terminal),
                    (Character) null, null);
            if (saveHistory) {
                fileHistory.save();
            }
            return input;
        } catch (EndOfFileException eof) {
            // CTRL-D
        } catch (UserInterruptException ioe) {
            // CTRL-C
            try {
                callback.forceKillSqlQuery();
                callback.setToCancel();
                output(loc("command-canceled"));
            } catch (SQLException sqle) {
                handleException(sqle);
            }
        } catch (Throwable t) {
            handleException(t);
            callback.setToFailure();
        }

        return null;
    }

    public LineReader getConsoleReader(InputStream inputStream,
                                       History fileHistory) throws IOException {
        if (getLineReader() != null) {
            return getLineReader();
        }
        final TerminalBuilder terminalBuilder =
                TerminalBuilder.builder().signalHandler(signalHandler);
        final Terminal terminal;
        if (inputStream != null) {
            terminal = terminalBuilder.streams(inputStream, getOutputStream())
                    .build();
        } else {
            terminal = terminalBuilder.system(true).build();
            getOpts().set(BuiltInProperty.MAX_WIDTH, terminal.getWidth());
            getOpts().set(BuiltInProperty.MAX_HEIGHT, terminal.getHeight());
        }

        final LineReaderBuilder lineReaderBuilder = LineReaderBuilder.builder()
                .terminal(terminal)
                .parser(new AsqlParser())
                .variable(LineReader.HISTORY_FILE, getOpts().getHistoryFile())
                .variable(LineReader.LINE_OFFSET, 1)  // start line numbers with 1
                .option(LineReader.Option.AUTO_LIST, false)
                .option(LineReader.Option.AUTO_MENU, true)
                .option(LineReader.Option.GROUP_PERSIST, true)
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true);
        final LineReader lineReader;
        if (inputStream == null) {
            lineReader = lineReaderBuilder
                    .appName("asql")
                    .completer(new AsqlCompleter())
                    .highlighter(new AsqlHighlighter())
                    .expander(new SqlExpander())
                    .build();
            addSqlLineWidgets(lineReader);
        } else {
            lineReader = lineReaderBuilder.build();
        }
        fileHistory.attach(lineReader);
        setLineReader(lineReader);
        return lineReader;
    }

    private void addSqlLineWidgets(LineReader lineReader) {
        addWidget(lineReader,
                this::nextColorSchemeWidget, "CHANGE_COLOR_SCHEME", alt('h'));
        addWidget(lineReader,
                this::toggleLineNumbersWidget, "TOGGLE_LINE_NUMBERS", alt(ctrl('n')));
    }

    private void addWidget(
            LineReader lineReader, Widget widget, String name, CharSequence keySeq) {
        lineReader.getWidgets().put(name, widget);
        lineReader.getKeyMaps().get(LineReader.EMACS).bind(widget, keySeq);
        lineReader.getKeyMaps().get(LineReader.VIINS).bind(widget, keySeq);
    }

    boolean nextColorSchemeWidget() {
        String current = getOpts().getColorScheme();
        Set<String> colorSchemes = application.getName2HighlightStyle().keySet();
        if (BuiltInProperty.DEFAULT.equalsIgnoreCase(current)) {
            if (!colorSchemes.isEmpty()) {
                getOpts().setColorScheme(colorSchemes.iterator().next());
            } else {
                getOpts().setColorScheme(BuiltInProperty.DEFAULT);
            }
            return true;
        }

        Iterator<String> colorSchemeIterator = colorSchemes.iterator();
        while (colorSchemeIterator.hasNext()) {
            String nextColorScheme = colorSchemeIterator.next();
            if (Objects.equals(nextColorScheme, current)) {
                if (colorSchemeIterator.hasNext()) {
                    getOpts().setColorScheme(colorSchemeIterator.next());
                } else {
                    getOpts().setColorScheme(BuiltInProperty.DEFAULT);
                }
                return true;
            }
        }
        getOpts().setColorScheme(BuiltInProperty.DEFAULT);
        return true;
    }

    boolean toggleLineNumbersWidget() {
        getOpts().set(BuiltInProperty.SHOW_LINE_NUMBERS,
                !getOpts().getShowLineNumbers());
        getLineReader().callWidget(LineReader.REDISPLAY);
        return true;
    }


    /**
     * Test whether a line is a help request other than !help.
     *
     * @param line the line to be tested
     * @return true if a help request
     */
    boolean isHelpRequest(String line) {
        return line.equals("?") || line.equalsIgnoreCase("help");
    }

    /**
     * Test whether a line is a comment.
     *
     * @param line the line to be tested
     * @return true if a comment
     */
    boolean isOneLineComment(String line, boolean trim) {
        String[] inputLines = line.split("\n");
        for (String inputLine : inputLines) {
            if (!isComment(inputLine, trim)) {
                return false;
            }
        }
        return true;
    }

    boolean isOneLineComment(String line) {
        return isOneLineComment(line, true);
    }

    private boolean isComment(String line, boolean trim) {
        final String trimmedLine = trim ? line.trim() : line;
        for (String comment : getDialect().getSqlLineOneLineComments()) {
            if (trimmedLine.startsWith(comment)) {
                return true;
            }
        }
        return false;
    }



    /**
     * Print the specified message to the console
     *
     * @param msg the message to print
     */
    public void output(String msg) {
        output(msg, true, getOutputStream());
    }

    public void info(String msg) {
        if (!getOpts().getSilent()) {
            output(msg, true, getErrorStream());
        }
    }

    public void info(AttributedString msg) {
        if (!getOpts().getSilent()) {
            output(msg, true, getErrorStream());
        }
    }

    /**
     * Issue the specified error message
     *
     * @param msg the message to issue
     * @return false always
     */
    public boolean error(String msg) {
        output(new AttributedString(msg, AttributedStyles.RED), true, errorStream);
        return false;
    }

    public boolean error(Throwable t) {
        handleException(t);
        return false;
    }

    public void debug(String msg) {
        if (getOpts().getVerbose()) {
            output(
                    new AttributedString(msg, AttributedStyles.BLUE), true, errorStream);
        }
    }

    public void output(AttributedString msg) {
        output(msg, true);
    }

    public void output(AttributedString msg, boolean newline) {
        output(msg, newline, getOutputStream());
    }

    public void output(String ansiMsg, boolean newline, PrintStream out) {
        if (newline) {
            out.println(ansiMsg);
        } else {
            out.print(ansiMsg);
        }

    }

    public void output(AttributedString msg, boolean newline, PrintStream out) {
        if (getOpts().getColor()) {
            final String ansiMsg = getTerminal() == null
                    ? msg.toAnsi()
                    : msg.toAnsi(getTerminal());
            output(ansiMsg, newline, out);
        } else {
            output(msg.toString(), newline, out);
        }
    }


    /**
     * Splits the line into an array, tokenizing on space characters.
     *
     * @param line the line to break up
     * @return an array of individual words
     */
    String[] split(String line) {
        return split(line, 0);
    }

    /**
     * Splits the line into an array, tokenizing on space characters,
     * limiting the number of words to read.
     *
     * @param line  the line to break up
     * @param limit the limit for number of tokens
     *              to be processed (0 means no limit)
     * @return an array of individual words
     */
    String[] split(String line, int limit) {
        return split(line, " ", limit);
    }

    /**
     * Splits the line into an array of possibly-compound identifiers, observing
     * the database's quoting syntax.
     *
     * <p>For example, on Oracle, which uses double-quote (&quot;) as quote
     * character,</p>
     *
     * <blockquote>!tables "My Schema"."My Table"</blockquote>
     *
     * <p>returns</p>
     *
     * <blockquote>{ {"!tables"}, {"My Schema", "My Table"} }</blockquote>
     *
     * @param line                    the line to break up
     * @param keepSqlIdentifierQuotes keep SQL identifiers
     * @param keepCase                keep case
     * @return an array of compound words
     */
    public String[][] splitCompound(
            String line, boolean keepSqlIdentifierQuotes, boolean keepCase) {
        final Dialect dialect = getDialect();

        int state = SPACE;
        int idStart = -1;
        final char[] chars = line.toCharArray();
        int n = chars.length;

        // Trim off trailing semicolon and/or whitespace
        while (n > 0
                && (Character.isWhitespace(chars[n - 1])
                || chars[n - 1] == ';')) {
            --n;
        }

        final List<String[]> words = new ArrayList<>();
        final List<String> current = new ArrayList<>();
        for (int i = 0; i < n; ) {
            char c = chars[i];
            switch (state) {
                case SPACE:
                case DOT_SPACE:
                    ++i;
                    if (Character.isWhitespace(c)) {
                        // nothing
                    } else if (c == '.') {
                        state = DOT_SPACE;
                    } else if (c == dialect.getOpenQuote()) {
                        if (state == SPACE) {
                            if (current.size() > 0) {
                                words.add(
                                        current.toArray(new String[current.size()]));
                                current.clear();
                            }
                        }
                        state = QUOTED;
                        idStart = i;
                    } else {
                        if (state == SPACE) {
                            if (current.size() > 0) {
                                words.add(
                                        current.toArray(new String[current.size()]));
                                current.clear();
                            }
                        }
                        state = UNQUOTED;
                        idStart = i - 1;
                    }
                    break;
                case QUOTED:
                    ++i;
                    if (c == dialect.getCloseQuote()) {
                        if (i < n
                                && chars[i] == dialect.getCloseQuote()) {
                            // Repeated quote character inside a quoted identifier.
                            // Eliminate one of the repeats, and we remain inside a
                            // quoted identifier.
                            System.arraycopy(chars, i, chars, i - 1, n - i);
                            --n;
                        } else {
                            state = SPACE;
                            final String word =
                                    String.copyValueOf(chars, idStart, i - idStart - 1);
                            current.add(keepSqlIdentifierQuotes
                                    ? dialect.getOpenQuote() + word + dialect.getCloseQuote()
                                    : word);
                        }
                    }
                    break;
                case UNQUOTED:
                    // We are in an unquoted identifier. Whitespace or dot ends
                    // the identifier, anything else extends it.
                    ++i;
                    if (Character.isWhitespace(c) || c == '.') {
                        String word = String.copyValueOf(chars, idStart, i - idStart - 1);
                        if (word.equalsIgnoreCase("NULL")) {
                            word = null;
                        } else if (!keepCase) {
                            if (dialect.isUpper()) {
                                word = word.toUpperCase(Locale.ROOT);
                            } else if (dialect.isLower()) {
                                word = word.toLowerCase(Locale.ROOT);
                            }
                        }
                        current.add(word);
                        state = c == '.' ? DOT_SPACE : SPACE;
                    }
                    break;
                default:
                    throw new AssertionError("unexpected state " + state);
            }
        }

        switch (state) {
            case SPACE:
            case DOT_SPACE:
                break;
            case QUOTED:
            case UNQUOTED:
                // In the middle of a quoted string. Be lenient, and complete the
                // word.
                String word = String.copyValueOf(chars, idStart, n - idStart);
                if (state == UNQUOTED) {
                    if (word.equalsIgnoreCase("NULL")) {
                        word = null;
                    } else if (!keepCase) {
                        if (dialect.isUpper()) {
                            word = word.toUpperCase(Locale.ROOT);
                        } else if (dialect.isLower()) {
                            word = word.toLowerCase(Locale.ROOT);
                        }
                    }
                }
                current.add(word);
                break;
            default:
                throw new AssertionError("unexpected state " + state);
        }

        if (current.size() > 0) {
            words.add(current.toArray(new String[0]));
        }

        return words.toArray(new String[0][]);
    }

    public String[][] splitCompound(String line) {
        return splitCompound(line, false);
    }

    public String[][] splitCompound(
            String line, boolean keepSqlIdentifierQuotes) {
        return splitCompound(line, keepSqlIdentifierQuotes, false);
    }


    /**
     * In a region of whitespace.
     */
    private static final int SPACE = 0;

    /**
     * In a region of whitespace that contains a dot.
     */
    private static final int DOT_SPACE = 1;

    /**
     * Inside a quoted identifier.
     */
    private static final int QUOTED = 2;

    /**
     * Inside an unquoted identifier.
     */
    private static final int UNQUOTED = 3;

    String dequote(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }

        if (str.length() == 1 && (str.charAt(0) == '\'' || str.charAt(0) == '\"')
                || (str.charAt(0) == '"' || str.charAt(0) == '\''
                || str.charAt(str.length() - 1) == '"'
                || str.charAt(str.length() - 1) == '\'')
                && str.charAt(0) != str.charAt(str.length() - 1)) {
            throw new IllegalArgumentException(
                    "A quote should be closed for <" + str + ">");
        }
        char prevQuote = 0;
        int index = 0;
        while (str.charAt(index) == str.charAt(str.length() - index - 1)
                && (str.charAt(index) == '"' || str.charAt(index) == '\'')) {
            // if start and end point to the same element
            if (index == str.length() - index - 1) {
                if (prevQuote == str.charAt(index)) {
                    throw new IllegalArgumentException(
                            "A non-paired quote may not occur between the same quotes");
                } else {
                    break;
                }
                // else if start and end point to neighbour elements
            } else if (index == str.length() - index - 2) {
                index++;
                break;
            }
            prevQuote = str.charAt(index);
            index++;
        }

        return index == 0 ? str : str.substring(index, str.length() - index);
    }

    String[] split(String line, String delim) {
        return split(line, delim, 0);
    }

    public String[] split(String line, String delim, int limit) {
        if (delim.indexOf('\'') != -1 || delim.indexOf('"') != -1) {
            // quotes in delim are not supported yet
            throw new UnsupportedOperationException();
        }
        boolean inQuotes = false;
        int tokenStart = 0;
        int lastProcessedIndex = 0;

        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < line.length(); i++) {
            if (limit > 0 && tokens.size() == limit) {
                break;
            }
            if (line.charAt(i) == '\'' || line.charAt(i) == '"') {
                if (isCharEscaped(line, i)) {
                    continue;
                }
                if (inQuotes) {
                    if (line.charAt(tokenStart) == line.charAt(i)) {
                        inQuotes = false;
                        tokens.add(line.substring(tokenStart, i + 1));
                        lastProcessedIndex = i;
                    }
                } else {
                    tokenStart = i;
                    inQuotes = true;
                }
            } else if (line.regionMatches(i, delim, 0, delim.length())) {
                if (inQuotes) {
                    i += delim.length() - 1;
                    continue;
                } else if (i > 0
                        && !line.regionMatches(i - delim.length(), delim, 0, delim.length())
                        && line.charAt(i - 1) != '\''
                        && line.charAt(i - 1) != '"') {
                    tokens.add(line.substring(tokenStart, i));
                    lastProcessedIndex = i;
                    i += delim.length() - 1;

                }
            } else if (i > 0
                    && line.regionMatches(i - delim.length(), delim, 0, delim.length())) {
                if (inQuotes) {
                    continue;
                }
                tokenStart = i;
            }
        }
        if (lastProcessedIndex != line.length() - 1
                && (limit == 0 || limit > tokens.size())
                || lastProcessedIndex == 0 && line.length() == 1) {
            tokens.add(line.substring(tokenStart));
        }
        String[] ret = new String[tokens.size()];
        for (int i = 0; i < tokens.size(); i++) {
            final String token = tokens.get(i);
            if (token != null && !token.isEmpty() && token.charAt(0) == '"') {
                ret[i] = unescape(dequote(tokens.get(i)));
            } else {
                ret[i] = dequote(tokens.get(i));
            }
        }

        return ret;
    }

    String unescape(String input) {
        final String escapingSymbols = "\\\"";
        StringBuilder builder = new StringBuilder();
        boolean escaping = true;
        for (int i = 0; i < input.length(); i++) {
            if (escaping
                    && input.charAt(i) == '\\'
                    && i < input.length() - 1
                    && escapingSymbols.indexOf(input.charAt(i + 1)) != -1) {
                escaping = false;
                continue;
            }
            escaping = true;
            builder.append(input.charAt(i));
        }
        return builder.toString();
    }

    // escape and quote if first and last symbols are not equal quotes
    String escapeAndQuote(String input) {
        if (input == null || input.isEmpty()) {
            return "\"\"";
        }
        if (input.length() > 1
                && input.charAt(0) == input.charAt(input.length() - 1)
                && (input.charAt(0) == '"' || input.charAt(0) == '\'')) {
            return input;
        }
        final String escapingSymbols = "\\\"";
        StringBuilder builder = new StringBuilder("\"");
        for (int i = 0; i < input.length(); i++) {
            if (escapingSymbols.indexOf(input.charAt(i)) != -1) {
                builder.append("\\");
            }
            builder.append(input.charAt(i));
        }
        builder.append("\"");
        return builder.toString();
    }

    boolean isCharEscaped(String input, int charAt) {

        if (charAt < 0 || charAt >= input.length()) {
            return false;
        }
        int current = charAt;
        while (current > 0 && input.charAt(current - 1) == '\\') {
            current--;
        }
        return (charAt - current) % 2 != 0;
    }

    public static <K, V> Map<K, V> map(K key, V value, Object... obs) {
        final Map<K, V> m = new HashMap<>();
        m.put(key, value);
        for (int i = 0; i < obs.length - 1; i += 2) {
            //noinspection unchecked
            m.put((K) obs[i], (V) obs[i + 1]);
        }
        return m;
    }


    static String xmlEncode(String str, String charsCouldBeNotEncoded) {
        if (str == null) {
            return str;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            switch (ch) {
                case '"':
                    // could be skipped for xml attribute in case of single quotes
                    // could be skipped for element text
                    if (charsCouldBeNotEncoded.indexOf(ch) == -1) {
                        sb.append("&quot;");
                    } else {
                        sb.append(ch);
                    }
                    break;
                case '<':
                    sb.append("&lt;");
                    break;
                case '&':
                    sb.append("&amp;");
                    break;
                case '>':
                    // could be skipped for xml attribute and there is no sequence ]]>
                    // could be skipped for element text and there is no sequence ]]>
                    if (i > 1 && str.charAt(i - 1) == ']' && str.charAt(i - 2) == ']'
                            || charsCouldBeNotEncoded.indexOf(ch) == -1) {
                        sb.append("&gt;");
                    } else {
                        sb.append(ch);
                    }
                    break;
                case '\'':
                    // could be skipped for xml attribute in case of double quotes
                    // could be skipped for element text
                    if (charsCouldBeNotEncoded.indexOf(ch) == -1) {
                        sb.append("&apos;");
                    } else {
                        sb.append(ch);
                    }
                    break;
                default:
                    sb.append(ch);
            }
        }
        return sb.toString();
    }

    /**
     * Split the line based on spaces, asserting that the number of words is
     * correct.
     *
     * @param line      the line to split
     * @param assertLen the number of words to assure
     * @param usage     the message to output if there are an incorrect number of
     *                  words.
     * @return the split lines, or null if the assertion failed.
     */
    String[] split(String line, int assertLen, String usage) {
        String[] ret = split(line);

        if (ret.length != assertLen) {
            error(usage);
            return null;
        }

        return ret;
    }

    /**
     * Wrap the specified string by breaking on space characters.
     *
     * @param toWrap the string to wrap
     * @param len    the maximum length of any line
     * @param start  the number of spaces to pad at the beginning of a line
     * @return the wrapped string
     */
    String wrap(String toWrap, int len, int start) {
        final StringBuilder buff = new StringBuilder();
        final StringBuilder line = new StringBuilder();

        char[] head = new char[start];
        Arrays.fill(head, ' ');

        for (StringTokenizer tok = new StringTokenizer(toWrap, " ");
             tok.hasMoreTokens(); ) {
            String next = tok.nextToken();
            final int x = line.length();
            final int index = next.indexOf('\n');
            if (index >= 0) {
                line.setLength(x + index);
                buff.append(line).append(' ').append(next, 0, index)
                        .append(SEPARATOR).append(head);
                line.setLength(0);
                if (next.length() > index + 1) {
                    line.append(next.substring(index + 1));
                }
            } else {
                line.append(line.length() == 0 ? "" : " ").append(next);
            }
            if (line.length() > len) {
                // The line is now too long. Backtrack: remove the last word, start a
                // new line containing just that word.
                line.setLength(x);
                buff.append(line).append(SEPARATOR).append(head);
                line.setLength(0);
                line.append(next);
            }
        }

        buff.append(line);

        return buff.toString();
    }

    /**
     * Returns a value padded with spaces to a given length,
     * with spaces added to right side.
     */
    public static String rpad(String value, int padLen) {
        return String.format(Locale.ROOT, "%1$-" + padLen + "s",
                Objects.toString(value, ""));
    }

    /**
     * Returns a value padded with spaces to a given length,
     * with equal numbers of spaces on left and right side.
     */
    static String center(String str, int len) {
        final int n = len - str.length();
        if (n <= 0) {
            return str;
        }
        final StringBuilder buf = new StringBuilder();
        final int left = n / 2;
        final int right = n - left;
        for (int i = 0; i < left; i++) {
            buf.append(' ');
        }
        buf.append(str);
        for (int i = 0; i < right; i++) {
            buf.append(' ');
        }
        return buf.toString();
    }


    public void outputProperty(String key, String value) {
        output(new AttributedStringBuilder()
                .append(rpad(key, 20), AttributedStyles.GREEN)
                .append(value)
                .toAttributedString());
    }

    public boolean isExit() {
        return exit;
    }

    public void setExit(boolean exit) {
        this.exit = exit;
    }

    public Set<Driver> getDrivers() {
        return drivers;
    }

    public void setDrivers(Set<Driver> drivers) {
        this.drivers = drivers;
    }

    public static String getSeparator() {
        return SEPARATOR;
    }

    public void setOutputStream(OutputStream outputStream) {
        try {
            this.outputStream =
                    new PrintStream(outputStream, true, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            handleException(e);
        }
    }

    public PrintStream getOutputStream() {
        return outputStream;
    }

    public void setErrorStream(OutputStream errorStream) {
        try {
            this.errorStream = new PrintStream(
                    errorStream, true, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            handleException(e);
        }
    }

    public PrintStream getErrorStream() {
        return errorStream;
    }

    public LineReader getLineReader() {
        return lineReader;
    }

    public Terminal getTerminal() {
        return lineReader == null ? null : lineReader.getTerminal();
    }

    public void setLineReader(LineReader reader) {
        this.lineReader = reader;
    }

    public Completer getCommandCompleter() {
        return sqlLineCommandCompleter;
    }

    /**
     * Enables prompting, applies an action, and disables prompting.
     */
    public <R> R withPrompting(Supplier<R> action) {
        if (prompting) {
            throw new IllegalArgumentException();
        }
        prompting = true;
        try {
            return action.get();
        } finally {
            prompting = false;
        }
    }

    public boolean isPrompting() {
        return prompting;
    }

    /**
     * Exit status returned to the operating system. OK, ARGS, OTHER
     * correspond to 0, 1, 2.
     */
    public enum Status {
        OK, ARGS, OTHER
    }

}

// End SqlLine.java
