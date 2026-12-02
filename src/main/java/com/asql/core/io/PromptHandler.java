package com.asql.core.io;

import com.asql.core.AsqlOpts;
import com.asql.core.AsqlProperty;
import com.asql.core.BuiltInProperty;
import com.asql.core.ConnectionMetadata;
import com.asql.core.DBUtils;
import com.asql.core.DatabaseConnection;
import com.asql.tools.ASQL;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.jline.utils.StyleResolver;

import javax.script.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.Supplier;

import static com.asql.tools.ASQL.getOpts;
import static com.asql.tools.ASQL.loc;

/**
 * Default prompt handler class which allows customization
 * for the prompt shown at the start of each line.
 *
 * <p>This class can be extended to allow customizations for:
 * default prompt, prompt or right prompt.
 */
public class PromptHandler {
    private static final Map<Character, Supplier<String>>
            DATE_TIME_FORMATS = Collections.unmodifiableMap(
            new HashMap<Character, Supplier<String>>() {
                {
                    put('D', () -> getFormattedDateTime("yyyy-MM-dd HH:mm:ss.SSS"));
                    put('m', () -> getFormattedDateTime("mm"));
                    put('o', () -> getFormattedDateTime("MM"));
                    put('O', () -> getFormattedDateTime("MMM"));
                    put('P', () -> getFormattedDateTime("aa"));
                    put('r', () -> getFormattedDateTime("hh:mm"));
                    put('R', () -> getFormattedDateTime("HH:mm"));
                    put('s', () -> getFormattedDateTime("ss"));
                    put('w', () -> getFormattedDateTime("d"));
                    put('W', () -> getFormattedDateTime("E"));
                    put('y', () -> getFormattedDateTime("YY"));
                    put('Y', () -> getFormattedDateTime("YYYY"));
                }
            });

    private static final StyleResolver STYLE_RESOLVER =
            new StyleResolver(s -> "");


    final Supplier<ScriptEngine> scriptEngineSupplier =
            getEngineSupplier();

    private final ConsoleUtils console = ConsoleUtils.getInstance();

    MemoizingSupplier<ScriptEngine> getEngineSupplier() {
        return new MemoizingSupplier<>(() -> {
            final ScriptEngineManager engineManager = new ScriptEngineManager();
            String engineName = getOpts().get(BuiltInProperty.SCRIPT_ENGINE);
            ScriptEngine scriptEngine = engineManager.getEngineByName(engineName);
            if (scriptEngine == null) {
                if (engineManager.getEngineFactories().isEmpty()) {
                    console.error(loc("not-supported-script-engine-no-available",
                            engineName));
                } else {
                    console.error(loc("not-supported-script-engine",
                            engineName, BuiltInProperty.SCRIPT_ENGINE.getAvailableValues()));
                }
            }
            return scriptEngine;
        });
    }


    public AttributedString getRightPrompt() {
        final int connectionIndex = DBUtils.getInstance().getDatabaseConnections().getIndex();
        final String currentPrompt =
                getOpts().isDefault(BuiltInProperty.RIGHT_PROMPT)
                        ? (String) BuiltInProperty.RIGHT_PROMPT.defaultValue()
                        : getOpts().get(BuiltInProperty.RIGHT_PROMPT);
        return getPrompt(console, connectionIndex, currentPrompt);
    }

    public AttributedString getPrompt() {
        final int connectionIndex = DBUtils.getInstance().getConnectionMetadata().getIndex();
        if (!getOpts().isDefault(BuiltInProperty.PROMPT_SCRIPT)) {
            final String promptScript =
                    getOpts().get(BuiltInProperty.PROMPT_SCRIPT);
            return getPrompt(console, connectionIndex,
                    getPromptFromScript(console, promptScript));
        }
        final String defaultPrompt =
                String.valueOf(BuiltInProperty.PROMPT.defaultValue());
        final String currentPrompt = getOpts().get(BuiltInProperty.PROMPT);
        final DatabaseConnection dbc = DBUtils.getInstance().getDatabaseConnection();
        final boolean useDefaultPrompt =
                getOpts().isDefault(BuiltInProperty.PROMPT);
        final String prompt;
        if (dbc == null || dbc.getUrl() == null) {
            if (useDefaultPrompt) {
                prompt = getDefaultPrompt(connectionIndex, null, defaultPrompt);
            } else {
                prompt = currentPrompt;
            }
        } else if (dbc.getNickname() != null) {
            final String nickname = dbc.getNickname();
            prompt = getDefaultPrompt(connectionIndex, nickname, defaultPrompt);
        } else if (useDefaultPrompt) {
            final String url = dbc.getUrl();
            prompt = getDefaultPrompt(connectionIndex, url, defaultPrompt);
        } else {
            prompt = currentPrompt;
        }
        return getPrompt(console, connectionIndex, prompt);
    }

    private String getPromptFromScript(ConsoleUtils consoleUtils,
                                       String promptScript) {
        try {
            final ScriptEngine engine = scriptEngineSupplier.get();
            if (engine == null) {
                return ">";
            } else {
                final Bindings bindings = new SimpleBindings();
                final ConnectionMetadata meta = DBUtils.getInstance().getConnectionMetadata();
                bindings.put("connectionIndex", meta.getIndex());
                bindings.put("databaseProductName", meta.getDatabaseProductName());
                bindings.put("userName", meta.getUserName());
                bindings.put("url", meta.getUrl());
                bindings.put("currentSchema", meta.getCurrentSchema());
                final Object o = engine.eval(promptScript, bindings);
                return String.valueOf(o);
            }
        } catch (ScriptException e) {
            e.printStackTrace();
            return ">";
        }
    }

    protected AttributedString getPrompt(
            ConsoleUtils consoleUtils, int connectionIndex, String prompt) {
        AttributedStringBuilder promptStringBuilder = new AttributedStringBuilder();
        final AsqlOpts opts = getOpts();
        final ConnectionMetadata meta = DBUtils.getInstance().getConnectionMetadata();
        for (int i = 0; i < prompt.length(); i++) {
            switch (prompt.charAt(i)) {
                case '%':
                    if (i < prompt.length() - 1) {
                        String dateTime = formatDateTime(prompt.charAt(i + 1));
                        if (dateTime != null) {
                            promptStringBuilder.append(dateTime);
                        } else {
                            switch (prompt.charAt(i + 1)) {
                                case 'c':
                                    if (connectionIndex >= 0) {
                                        promptStringBuilder.append(String.valueOf(connectionIndex));
                                    }
                                    break;
                                case 'C':
                                    if (connectionIndex >= 0) {
                                        promptStringBuilder
                                                .append(String.valueOf(connectionIndex)).append(": ");
                                    }
                                    break;
                                case 'd':
                                    String databaseProductName = meta.getDatabaseProductName();
                                    if (databaseProductName != null) {
                                        promptStringBuilder.append(databaseProductName);
                                    }
                                    break;
                                case 'n':
                                    String userName = meta.getUserName();
                                    if (userName != null) {
                                        promptStringBuilder.append(userName);
                                    }
                                    break;
                                case 'u':
                                    String url = meta.getUrl();
                                    if (url != null) {
                                        promptStringBuilder.append(url);
                                    }
                                    break;
                                case 'S':
                                    String currentSchema = meta.getCurrentSchema();
                                    if (currentSchema != null) {
                                        promptStringBuilder.append(currentSchema);
                                    }
                                    break;
                                case '[':
                                    int closeBracketIndex = prompt.indexOf("%]", i + 2);
                                    if (closeBracketIndex > 0) {
                                        String color = prompt.substring(i + 2, closeBracketIndex);
                                        AttributedStyle style = resolveStyle(color);
                                        promptStringBuilder.style(style);
                                        i = closeBracketIndex;
                                        break;
                                    }
                                    // fall through if not a color
                                case ':':
                                    int nextColonIndex = prompt.indexOf(":", i + 2);
                                    AsqlProperty property;
                                    if (nextColonIndex > 0
                                            && (property = BuiltInProperty.valueOf(
                                            prompt.substring(i + 2, nextColonIndex),
                                            true)) != null) {
                                        promptStringBuilder.append(opts.get(property));
                                        i = nextColonIndex - 1;
                                        break;
                                    }
                                    // fall through if not a variable name
                                default:
                                    promptStringBuilder
                                            .append(prompt.charAt(i)).append(prompt.charAt(i + 1));
                            }
                        }
                        i = i + 1;
                    }
                    break;
                default:
                    promptStringBuilder.append(prompt.charAt(i));
            }
        }
        return promptStringBuilder.toAttributedString();
    }

    protected String getDefaultPrompt(
            int connectionIndex, String url, String defaultPrompt) {
        String resultPrompt;
        if (url == null || url.length() == 0) {
            return defaultPrompt;
        } else {
            if (url.contains(";")) {
                url = url.substring(0, url.indexOf(";"));
            }
            if (url.contains("?")) {
                url = url.substring(0, url.indexOf("?"));
            }
            resultPrompt = connectionIndex + ": " + url;
            if (resultPrompt.length() > 45) {
                resultPrompt = resultPrompt.substring(0, 45);
            }
            return resultPrompt + "> ";
        }
    }

    protected AttributedStyle resolveStyle(String value) {
        return STYLE_RESOLVER.resolve(value);
    }

    protected String formatDateTime(char c) {
        Supplier<String> dateFormat = DATE_TIME_FORMATS.get(c);
        if (dateFormat != null) {
            return dateFormat.get();
        }
        return null;
    }

    private static String getFormattedDateTime(final String pattern) {
        final SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.ROOT);
        return sdf.format(new Date());
    }
}

// End PromptHandler.java