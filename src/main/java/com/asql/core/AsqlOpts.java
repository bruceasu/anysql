package com.asql.core;

import com.asql.core.io.ConsoleUtils;
import org.jline.builtins.Completers;
import org.jline.keymap.KeyMap;
import org.jline.reader.*;
import org.jline.reader.impl.completer.StringsCompleter;
import org.jline.reader.impl.history.DefaultHistory;

import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

import static com.asql.core.BuiltInProperty.*;
import static com.asql.tools.ASQL.*;


/**
 * Session options.
 */
public class AsqlOpts implements Completer {
    public static final String PROPERTY_PREFIX = "com.asql.";
    public static final String PROPERTY_NAME_EXIT = PROPERTY_PREFIX + "system.exit";
    public static final String ANYSQL_BASE_DIR = PROPERTY_PREFIX + "basedir";

    private static final Date TEST_DATE = new Date();
    private static final String DEV_NULL = "/dev/null";
    private final ConsoleUtils console = ConsoleUtils.getInstance();
    private String runFile;
    private Pattern compiledConfirmPattern = null;
    private Set<String> propertyNames;

    private final Map<AsqlProperty, Object> propertiesMap = new HashMap<>();

    private final Map<AsqlProperty, AsqlProperty.Writer> propertiesConfig =
        Collections.unmodifiableMap(
            new HashMap<AsqlProperty, AsqlProperty.Writer>() {{
                put(COLOR_SCHEME, AsqlOpts.this::setColorScheme);
                put(CONFIRM_PATTERN, AsqlOpts.this::setConfirmPattern);
                put(CONNECTION_CONFIG, AsqlOpts.this::setConnectionConfig);
                put(CSV_QUOTE_CHARACTER, AsqlOpts.this::setCsvQuoteCharacter);
                put(DATE_FORMAT, AsqlOpts.this::setDateFormat);
                put(HISTORY_FILE, AsqlOpts.this::setHistoryFile);
                put(MAX_HISTORY_FILE_ROWS, AsqlOpts.this::setMaxHistoryFileRows);
                put(MAX_HISTORY_ROWS, AsqlOpts.this::setMaxHistoryRows);
                put(MODE, AsqlOpts.this::setMode);
                put(NUMBER_FORMAT, AsqlOpts.this::setNumberFormat);
                put(PROPERTIES_FILE, AsqlOpts.this::setPropertiesFile);
                put(SCRIPT_ENGINE, AsqlOpts.this::setScriptEngine);
                put(SHOW_COMPLETION_DESCR, AsqlOpts.this::setShowCompletionDesc);
                put(TIME_FORMAT, AsqlOpts.this::setTimeFormat);
                put(TIMESTAMP_FORMAT, AsqlOpts.this::setTimestampFormat);
            }});


    public AsqlOpts() {

    }

    public AsqlOpts(Properties props) {
        loadProperties(props);
    }

    public List<Completer> resetOptionCompleters() {
        return Collections.singletonList(this);
    }

    /**
     * Builds and returns {@link Completers.RegexCompleter} for
     * <code>!set</code> command based on
     * (in decreasing order of priority)
     * <ul>
     * <li>Customizations via {@code customCompletions}</li>
     * <li>Available values defined in {@link BuiltInProperty}</li>
     * <li>{@link Type} of property.
     * Currently there is completion only for boolean type</li>
     * </ul>
     *
     * @param customCompletions defines custom completions values per property
     * @return a singleton list with a built RegexCompleter
     */
    public List<Completer> setOptionCompleters(
            Map<BuiltInProperty, Collection<String>> customCompletions) {
        Map<String, Completer> comp = new HashMap<>();
        final String start = "START";
//        comp.put(start,
//                new StringsCompleter(
//                        new SqlLineCommandCompleter.SqlLineCandidate(console, "!set",
//                                "!set", console.loc("command-name"), console.loc("help-set"),
//                                null, "!set", true)));
        Collection<BuiltInProperty> booleanProperties = new ArrayList<>();
        Collection<BuiltInProperty> filePathProperties = new ArrayList<>();
        Collection<BuiltInProperty> withDefinedAvailableValues = new ArrayList<>();
        StringBuilder sb = new StringBuilder(start + " (");
        for (BuiltInProperty property : BuiltInProperty.values()) {
            if (customCompletions.containsKey(property)) {
                continue;
            } else if (!property.getAvailableValues().isEmpty()) {
                withDefinedAvailableValues.add(property);
            } else if (property.type() == Type.BOOLEAN) {
                booleanProperties.add(property);
            } else if (property.type() == Type.FILE_PATH) {
                filePathProperties.add(property);
            } else {
                sb.append(property.name()).append(" | ");
                comp.put(property.name(),
                        new StringsCompleter(property.propertyName()));
            }
        }
        addCompletionForProperties(sb, comp, Type.FILE_PATH,
                filePathProperties, new Completers.FileNameCompleter());
        sb.append(" | ");
        addCompletionForProperties(sb, comp, Type.BOOLEAN, booleanProperties,
                new StringsCompleter(BuiltInProperty.BOOLEAN_VALUES));

        // If a property has defined values they will be used for autocompletion
        for (BuiltInProperty property : withDefinedAvailableValues) {
            final String propertyName = property.propertyName();
            sb.append(" | ").append(propertyName);
            comp.put(propertyName, new StringsCompleter(propertyName));
            final String propertyValueKey = propertyName + "_value";
            comp.put(propertyValueKey,
                    new StringsCompleter(
                            property.getAvailableValues().toArray(new String[0])));
            sb.append(" ").append(propertyValueKey);
        }
        for (Map.Entry<BuiltInProperty, Collection<String>> mapEntry
                : customCompletions.entrySet()) {
            final String propertyName = mapEntry.getKey().propertyName();
            comp.put(propertyName, new StringsCompleter(propertyName));
            final String propertyValueKey = propertyName + "_value";
            comp.put(propertyValueKey,
                    new StringsCompleter(mapEntry.getValue().toArray(new String[0])));
            sb.append("| ").append(propertyName).append(" ")
                    .append(propertyValueKey);
        }
        sb.append(") ");
        return Collections.singletonList(
                new Completers.RegexCompleter(sb.toString(), comp::get));
    }

    private void addCompletionForProperties(StringBuilder syntax,
                                            Map<String, Completer> completerMap,
                                            Type type, Collection<BuiltInProperty> properties,
                                            Completer completer) {
        final String typeStringName = type.toString();
        syntax.append(typeStringName);
        completerMap.put(typeStringName,
                new StringsCompleter(properties
                        .stream()
                        .map(BuiltInProperty::propertyName)
                        .toArray(String[]::new)));
        final String filenamePropertyValueKey = typeStringName + "_value";
        completerMap.put(filenamePropertyValueKey, completer);
        syntax.append(" ").append(filenamePropertyValueKey);
    }

    public List<Completer> helpCompleters() {
        Set<String> commands = new HashSet<>(Collections.singletonList("help"));
        return Collections.singletonList(new StringsCompleter(commands));
    }

    /**
     * The save directory if HOME/.asql/ on UNIX, and HOME/asql/ on Windows.
     *
     * @return save directory
     */
    public static File saveDir() {
        String dir = System.getProperty("asql.rcfile");
        if (dir != null && dir.length() > 0) {
            return new File(dir);
        }

        String baseDir = System.getProperty(ANYSQL_BASE_DIR);
        if (baseDir != null && baseDir.length() > 0) {
            File saveDir = new File(baseDir).getAbsoluteFile();
            saveDir.mkdirs();
            return saveDir;
        }

        File f =
                new File(
                        System.getProperty("user.home"),
                        ((System.getProperty("os.name")
                                .toLowerCase(Locale.ROOT).contains("windows"))
                                ? "" : ".") + "sqlline")
                        .getAbsoluteFile();
        try {
            f.mkdirs();
        } catch (Exception e) {
            // ignore
        }

        return f;
    }

    @Override
    public void complete(LineReader lineReader, ParsedLine parsedLine,
                         List<Candidate> list) {
        try {
            new StringsCompleter(propertyNames())
                    .complete(lineReader, parsedLine, list);
        } catch (Throwable ignored) {
        }
    }

    public void save() throws IOException {
        final String pathToPropertyFile = get(PROPERTIES_FILE);
        if (DEV_NULL.equals(pathToPropertyFile)) {
            console.error(loc("saving-to-dev-null-not-supported"));
            return;
        }
        OutputStream out = new FileOutputStream(pathToPropertyFile);
        save(out);
        out.close();
    }

    public void save(OutputStream out) {
        try {
            Properties props = toProperties(true);
            props.store(out, getApplicationTitle());
        } catch (Exception e) {
            handleException(e);
        }
    }

    public Set<String> propertyNames() {
        if (propertyNames != null) {
            return propertyNames;
        }
        // properties names do not change at runtime
        // cache for further re-use
        Set<String> set = Arrays.stream(BuiltInProperty.values())
                .map(t -> t.propertyName().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(TreeSet::new));
        propertyNames = Collections.unmodifiableSet(set);
        return propertyNames;
    }

    public Properties toProperties() {
        return toProperties(false);
    }

    public Properties toProperties(boolean toSave) {
        Properties props = new Properties();

        for (BuiltInProperty property : BuiltInProperty.values()) {
            if (!toSave || property.couldBeStored()) {
                props.setProperty(PROPERTY_PREFIX + property.propertyName(),
                        String.valueOf(
                                propertiesMap.getOrDefault(property, property.defaultValue())));
            }
        }

        console.debug("properties: " + props.toString());
        return props;
    }

    public void load() throws IOException {
        final File rcFile = new File(getPropertiesFile());
        if (rcFile.exists()) {
            InputStream in = new FileInputStream(rcFile);
            load(in);
            in.close();
        }
    }

    public void load(InputStream fin) throws IOException {
        Properties p = new Properties();
        p.load(fin);
        loadProperties(p);
    }

    public void loadProperties(Properties props) {
        for (String key : props.stringPropertyNames()) {
            if (key.equals(PROPERTY_NAME_EXIT)) {
                // fix for sf.net bug 879422
                continue;
            }
            if (key.startsWith(PROPERTY_PREFIX)) {
                set(key.substring(PROPERTY_PREFIX.length()),
                        props.getProperty(key), false);
            }
        }
    }

    private AsqlProperty getAnySqlProperty(String key, boolean quiet) {
        final AsqlProperty property = BuiltInProperty.valueOf(key, true);
        if (property == null) {
            if (!quiet) {
                // need to use System.err here because when bad command args
                // are passed this is called before init is done, meaning
                // that sqlline's error() output chokes because it depends
                // on properties like text coloring that can get set in
                // arbitrary order.
                System.err.println(loc("unknown-prop", key));
            }
            return null;
        }
        return property;
    }

    public boolean setEmptyValue(String key, boolean quiet) {
        final AsqlProperty property = getAnySqlProperty(key, quiet);
        if (property == null) {
            return false;
        }
        if (property.type() == Type.STRING || property.type() == Type.FILE_PATH) {
            set(property, "");
            return true;
        } else {
            console.error(loc("empty-value-not-supported", property.type()));
        }
        return false;
    }

    public void set(String key, String value) {
        set(key, value, false);
    }

    public boolean set(String key, boolean value, boolean quiet) {
        final AsqlProperty property = getAnySqlProperty(key, true);
        if (property == null || property.type() != Type.BOOLEAN) {
            console.error(loc("no-prop-not-supported", key));
            return false;
        }
        if (property == SILENT) {
            set(PROMPT, "");
            set(RIGHT_PROMPT, "");
        }
        return set(key, String.valueOf(value), quiet);
    }

    public boolean set(String key, String value, boolean quiet) {
        final AsqlProperty property = getAnySqlProperty(key, true);
        if (property == null) {
            return false;
        }
        if (property.isReadOnly()) {
            if (!quiet) {
                console.error(loc("property-readonly", key));
            }
            return false;
        } else {
            AsqlProperty.Writer propertyWriter = propertiesConfig.get(property);
            if (propertyWriter != null) {
                propertyWriter.write(value);
            } else {
                set(property, value);
            }
            return true;
        }
    }

    public boolean hasProperty(String name) {
        try {
            return propertyNames().contains(name);
        } catch (Exception e) {
            // this should not happen
            // since property names are retrieved
            // based on available getters in this class
            console.debug(e.getMessage());
            return false;
        }
    }

    public String get(AsqlProperty key) {
        return String.valueOf(propertiesMap.getOrDefault(key, key.defaultValue()));
    }

    public char getChar(AsqlProperty key) {
        if (key.type() == Type.CHAR) {
            return (char) propertiesMap.getOrDefault(key, key.defaultValue());
        } else {
            throw new IllegalArgumentException(
                    loc("wrong-prop-type", key.propertyName(), key.type()));
        }
    }

    public int getInt(AsqlProperty key) {
        if (key.type() == Type.INTEGER) {
            return (int) propertiesMap.getOrDefault(key, key.defaultValue());
        } else {
            throw new IllegalArgumentException(
                    loc("wrong-prop-type", key.propertyName(), key.type()));
        }
    }

    public boolean getBoolean(AsqlProperty key) {
        if (key.type() == Type.BOOLEAN) {
            return (boolean) propertiesMap.getOrDefault(key, key.defaultValue());
        } else {
            throw new IllegalArgumentException(
                    loc("wrong-prop-type", key.propertyName(), key.type()));
        }
    }

    /**
     * Returns whether the property is its default value.
     *
     * <p>This true if it has not been assigned a value,
     * or if has been assigned a value equal to its default value.
     *
     * @param property Property
     * @return whether property has its default value
     */
    public boolean isDefault(AsqlProperty property) {
        final String defaultValue = String.valueOf(property.defaultValue());
        final Object currentValue =
                propertiesMap.getOrDefault(property, property.defaultValue());
        return currentValue == null
                || Objects.equals(String.valueOf(currentValue), defaultValue);
    }

    public String get(String key) {
        AsqlProperty property = BuiltInProperty.valueOf(key, true);
        if (property == null) {
            return null; // unknown property
        }
        final Object o =
                propertiesMap.getOrDefault(property, property.defaultValue());
        return String.valueOf(o);
    }

    public void set(AsqlProperty key, Object value) {
        Object valueToSet = value;
        String strValue;
        switch (key.type()) {
            case FILE_PATH:
            case STRING:
                strValue = value instanceof String
                        ? (String) value : String.valueOf(value);
                valueToSet = DEFAULT.equalsIgnoreCase(strValue)
                        ? key.defaultValue() : value;
                if (!DEFAULT.equalsIgnoreCase(strValue)
                        && !key.getAvailableValues().isEmpty()
                        && !key.getAvailableValues().contains(valueToSet.toString())) {
                    console.error(
                            loc("unknown-value",
                                    key.propertyName(), value, key.getAvailableValues()));
                    return;
                }
                break;
            case INTEGER:
                try {
                    valueToSet = value instanceof Integer || value.getClass() == int.class
                            ? value : Integer.parseInt(String.valueOf(value));
                } catch (Exception e) {
                    console.error(
                            loc("not-a-number",
                                    key.propertyName().toLowerCase(Locale.ROOT),
                                    value));
                    if (getVerbose()) {
                        handleException(e);
                    }
                    return;
                }
                break;
            case BOOLEAN:
                if (value instanceof Boolean || value.getClass() == boolean.class) {
                    valueToSet = value;
                } else {
                    strValue = String.valueOf(value);
                    valueToSet = evaluateBoolean(strValue);
                }
                break;
        }
        propertiesMap.put(key, valueToSet);
    }

    private boolean evaluateBoolean(String value) {
        return "true".equalsIgnoreCase(value)
                || "1".equalsIgnoreCase(value)
                || "on".equalsIgnoreCase(value)
                || "yes".equalsIgnoreCase(value);
    }

    public boolean getFastConnect() {
        return getBoolean(FAST_CONNECT);
    }

    public boolean getAutoCommit() {
        return getBoolean(AUTO_COMMIT);
    }

    public boolean getReadOnly() {
        return getBoolean(READ_ONLY);
    }

    public boolean getVerbose() {
        return getBoolean(VERBOSE);
    }

    public boolean getShowElapsedTime() {
        return getBoolean(SHOW_ELAPSED_TIME);
    }

    public boolean getShowWarnings() {
        return getBoolean(SHOW_WARNINGS);
    }

    public boolean getShowCompletionDescr() {
        return getBoolean(SHOW_COMPLETION_DESCR);
    }

    public boolean getShowNestedErrs() {
        return getBoolean(SHOW_NESTED_ERRS);
    }

    public boolean getShowTypes() {
        return getBoolean(SHOW_TYPES);
    }

    public String getNumberFormat() {
        return get(NUMBER_FORMAT);
    }

    public boolean getEscapeOutput() {
        return getBoolean(ESCAPE_OUTPUT);
    }

    public void setNumberFormat(String numberFormat) {
        if (DEFAULT.equalsIgnoreCase(numberFormat)) {
            propertiesMap.put(NUMBER_FORMAT, NUMBER_FORMAT.defaultValue());
            return;
        }
        try {
            NumberFormat nf = new DecimalFormat(numberFormat,
                    DecimalFormatSymbols.getInstance(Locale.ROOT));
            nf.format(Integer.MAX_VALUE);
        } catch (Exception e) {
            handleException(e);
        }
        propertiesMap.put(NUMBER_FORMAT, numberFormat);
    }

    public String getDateFormat() {
        return get(DATE_FORMAT);
    }

    public void setDateFormat(String dateFormat) {
        set(DATE_FORMAT, getValidDateTimePatternOrThrow(dateFormat));
    }

    public String getTimeFormat() {
        return get(TIME_FORMAT);
    }

    public void setTimeFormat(String timeFormat) {
        set(TIME_FORMAT, getValidDateTimePatternOrThrow(timeFormat));
    }

    public String getTimestampFormat() {
        return get(TIMESTAMP_FORMAT);
    }

    public void setTimestampFormat(String timestampFormat) {
        set(TIMESTAMP_FORMAT,
                getValidDateTimePatternOrThrow(timestampFormat));
    }

    public void setShowCompletionDesc(String setShowCompletionDesc) {
        set(SHOW_COMPLETION_DESCR, setShowCompletionDesc);
    }

    public String getNullValue() {
        return get(NULL_VALUE);
    }

    public int getRowLimit() {
        return getInt(ROW_LIMIT);
    }

    public int getTimeout() {
        return getInt(TIMEOUT);
    }

    public String getIsolation() {
        return get(ISOLATION);
    }

    public void setIsolation(String isolation) {
        set(ISOLATION, isolation.toUpperCase(Locale.ROOT));
    }

    public String getHistoryFile() {
        return get(HISTORY_FILE);
    }

    public void setHistoryFile(String historyFile) {
        final String currentValue = get(HISTORY_FILE);
        if (Objects.equals(currentValue, historyFile)) {
            return;
        }
        if (DEFAULT.equalsIgnoreCase(historyFile)) {
            set(HISTORY_FILE, DEFAULT);
        } else {
            propertiesMap.put(HISTORY_FILE, historyFile);
        }
        if (console != null && console.getLineReader() != null) {
            History history = console.getLineReader().getHistory();
            if (history == null) {
                history = new DefaultHistory();
            } else {
                try {
                    history.save();
                } catch (IOException e) {
                    handleException(e);
                }
            }
            console.getLineReader()
                    .setVariable(LineReader.HISTORY_FILE, get(HISTORY_FILE));
            history.attach(console.getLineReader());
        }
    }

    public void setColorScheme(String colorScheme) {
        if (DEFAULT.equals(colorScheme)
                || BuiltInHighlightStyle.BY_NAME.containsKey(colorScheme)) {
            propertiesMap.put(COLOR_SCHEME, colorScheme);
            return;
        }
        console.error(
                loc("unknown-value", COLOR_SCHEME.propertyName(), colorScheme,
                        COLOR_SCHEME.getAvailableValues()));
    }

    public String getColorScheme() {
        return get(COLOR_SCHEME);
    }

    public boolean getColor() {
        return getBoolean(COLOR);
    }

    public String getConnectionConfig() {
        return get(CONNECTION_CONFIG);
    }

    public void setConnectionConfig(String filename) {
        if (filename == null || filename.isEmpty()) {
            return;
        }
        if (DEFAULT.equalsIgnoreCase(filename)) {
            set(CONNECTION_CONFIG, DEFAULT);
            return;
        }
        Path path = Paths.get(filename);
        if (!Files.exists(path) || Files.isDirectory(path)) {
            console.error(loc("no-file", filename));
            return;
        }
        set(CONNECTION_CONFIG, filename);
        // todo reset connection
    }

    public String getCsvDelimiter() {
        return get(CSV_DELIMITER);
    }

    public char getCsvQuoteCharacter() {
        return getChar(CSV_QUOTE_CHARACTER);
    }

    public void setMaxHistoryRows(String maxHistoryRows) {
        setLineReaderHistoryIntVariable(
                LineReader.HISTORY_SIZE,
                maxHistoryRows,
                BuiltInProperty.MAX_HISTORY_ROWS);
    }

    public void setMaxHistoryFileRows(String maxHistoryFileRows) {
        setLineReaderHistoryIntVariable(
                LineReader.HISTORY_FILE_SIZE,
                maxHistoryFileRows,
                MAX_HISTORY_FILE_ROWS);
    }

    private void setLineReaderHistoryIntVariable(
            String variableName, String value, AsqlProperty property) {
        LineReader lineReader = console.getLineReader();
        if (lineReader == null) {
            return;
        }
        int currentValue = getInt(property);
        try {
            if (DEFAULT.equals(value)) {
                if (currentValue == (Integer) property.defaultValue()) {
                    return;
                } else {
                    lineReader.setVariable(variableName, property.defaultValue());
                    lineReader.getHistory().save();
                    propertiesMap.put(property, property.defaultValue());
                    return;
                }
            }

            int parsedValue = Integer.parseInt(value);
            if (parsedValue == currentValue) {
                return;
            } else {
                lineReader.setVariable(variableName, parsedValue);
                lineReader.getHistory().save();
                propertiesMap.put(property, parsedValue);
            }
        } catch (Exception e) {
            handleException(e);
        }
    }

    public void setCsvQuoteCharacter(String csvQuoteCharacter) {
        if (DEFAULT.equals(csvQuoteCharacter)) {
            propertiesMap.put(
                    CSV_QUOTE_CHARACTER, CSV_QUOTE_CHARACTER.defaultValue());
            return;
        } else if (csvQuoteCharacter != null) {
            if (csvQuoteCharacter.length() == 1) {
                propertiesMap.put(CSV_QUOTE_CHARACTER, csvQuoteCharacter.charAt(0));
                return;
            } else if (csvQuoteCharacter.length() == 2
                    && csvQuoteCharacter.charAt(0) == '\\') {
                propertiesMap.put(CSV_QUOTE_CHARACTER, csvQuoteCharacter.charAt(1));
                return;
            }
        }
        console.error("CsvQuoteCharacter is '"
                + csvQuoteCharacter + "'; it must be a character or default");
    }

    public boolean getShowHeader() {
        return getBoolean(SHOW_HEADER);
    }

    public int getHeaderInterval() {
        return getInt(HEADER_INTERVAL);
    }

    public boolean getForce() {
        return getBoolean(FORCE);
    }

    public boolean getIncremental() {
        return getBoolean(INCREMENTAL);
    }

    public int getIncrementalBufferRows() {
        return getInt(INCREMENTAL_BUFFER_ROWS);
    }

    public boolean getSilent() {
        return getBoolean(SILENT);
    }

    /**
     * @return true if auto save is on, false otherwise
     * @deprecated Use {@link #getAutoSave()}
     */
    @Deprecated
    public boolean getAutosave() {
        return getAutoSave();
    }

    public boolean getAutoSave() {
        return getBoolean(AUTO_SAVE);
    }

    public boolean getAutoResize() {
        return getBoolean(AUTO_RESIZE);
    }

    public boolean getShowLineNumbers() {
        return getBoolean(SHOW_LINE_NUMBERS);
    }

    public String getOutputFormat() {
        return get(OUTPUT_FORMAT);
    }

    public String getPrompt() {
        return get(PROMPT);
    }

    public String getRightPrompt() {
        return get(RIGHT_PROMPT);
    }

    public boolean getTrimScripts() {
        return getBoolean(TRIM_SCRIPTS);
    }

    public boolean getKeepSemicolon() {
        return getBoolean(KEEP_SEMICOLON);
    }

    public int getMaxHeight() {
        return getInt(MAX_HEIGHT);
    }

    public int getMaxWidth() {
        return getInt(MAX_WIDTH);
    }

    public int getMaxColumnWidth() {
        return getInt(MAX_COLUMN_WIDTH);
    }

    public boolean getUseLineContinuation() {
        return getBoolean(USE_LINE_CONTINUATION);
    }


    public String getMode() {
        return get(MODE);
    }

    public void setMode(String mode) {
        final LineReader reader = console.getLineReader();
        if (reader == null || reader.getKeyMaps() == null) {
            return;
        }
        final Map<String, KeyMap<Binding>> keyMaps = reader.getKeyMaps();
        switch (mode) {
            case LineReader.EMACS:
            case AsqlProperty.DEFAULT:
                set(BuiltInProperty.MODE, LineReader.EMACS);
                keyMaps.put(LineReader.MAIN, keyMaps.get(LineReader.EMACS));
                break;
            case "vi":
                set(BuiltInProperty.MODE, mode);
                keyMaps.put(LineReader.MAIN, keyMaps.get(LineReader.VIINS));
                break;
            default:
                console.error(
                        loc("unknown-value", MODE.propertyName(),
                                mode, Arrays.asList(LineReader.EMACS, "vi")));
        }
    }


    public boolean getStrictJdbc() {
        return getBoolean(STRICT_JDBC);
    }

    public String getPropertiesFile() {
        return get(PROPERTIES_FILE);
    }

    public void setPropertiesFile(String propertyFile) {
        final String oldPropertyFile = get(PROPERTIES_FILE);
        if (Objects.equals(propertyFile, oldPropertyFile)
                || Objects.equals(PROPERTIES_FILE.defaultValue(), oldPropertyFile)
                && DEFAULT.equalsIgnoreCase(propertyFile)) {
            return;
        }
        // reset properties
        propertiesMap.clear();
        set(PROPERTIES_FILE, propertyFile);
        if (DEV_NULL.equals(propertyFile)) {
            return;
        }
        try {
            load();
        } catch (IOException e) {
            handleException(e);
        }
    }


    public boolean getConfirm() {
        return getBoolean(CONFIRM);
    }

    public String getConfirmPattern() {
        return get(CONFIRM_PATTERN);
    }

    public void setConfirmPattern(String confirmPattern) {
        set(CONFIRM_PATTERN, getValidConfirmPatternOrThrow(confirmPattern));
    }

    private String getValidDateTimePatternOrThrow(String dateTimePattern) {
        if (DEFAULT.equalsIgnoreCase(dateTimePattern)) {
            return dateTimePattern;
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat(dateTimePattern, Locale.ROOT);
            sdf.format(TEST_DATE);
        } catch (Exception e) {
            throw new IllegalArgumentException(e.getMessage());
        }
        return dateTimePattern;
    }

    private String getValidConfirmPatternOrThrow(String confirmPattern) {
        if (confirmPattern == null) {
            throw new IllegalArgumentException("Confirm pattern is null");
        }
        if (DEFAULT.equalsIgnoreCase(confirmPattern)) {
            confirmPattern = loc("default-confirm-pattern");
        }
        set(CONFIRM_PATTERN, confirmPattern);
        try {
            compiledConfirmPattern = Pattern.compile(confirmPattern);
        } catch (PatternSyntaxException ex) {
            throw new IllegalArgumentException("confirmPattern is invalid regex: "
                    + confirmPattern);
        }
        return confirmPattern;
    }

    public Pattern getCompiledConfirmPattern() {
        if (compiledConfirmPattern == null) {
            compiledConfirmPattern = Pattern.compile(getConfirmPattern());
        }
        return compiledConfirmPattern;
    }

    public String getHistoryFlags() {
        return get(HISTORY_FLAGS);
    }

    public String getScriptEngine() {
        return get(SCRIPT_ENGINE);
    }

    public void setScriptEngine(String engineName) {
        if (DEFAULT.equalsIgnoreCase(engineName)) {
            set(SCRIPT_ENGINE, SCRIPT_ENGINE.defaultValue());
            return;
        }
        final ScriptEngineManager engineManager = new ScriptEngineManager();
        ScriptEngine scriptEngine = engineManager.getEngineByName(engineName);
        if (scriptEngine == null && engineManager.getEngineFactories().isEmpty()) {
            console.error(loc("not-supported-script-engine-no-available",
                    engineName));
        }
        set(SCRIPT_ENGINE, engineName);
    }
    public String getTableStyle() {
        return get(TABLE_STYLE);
    }
}

// End SqlLineOpts.java