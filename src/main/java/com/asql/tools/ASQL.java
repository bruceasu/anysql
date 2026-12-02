package com.asql.tools;

import com.asql.core.*;
import com.asql.core.io.ConsoleUtils;
import com.asql.core.io.HighlightStyle;
import com.asql.core.io.PromptHandler;
import com.asql.mysql.MySqlSQLExecutor;
import com.asql.oracle.OracleSQLExecutor;
import com.asql.pgsql.PgSqlSQLExecutor;
import com.asql.sybase.SybaseSQLExecutor;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.text.ChoiceFormat;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

public class ASQL {
    private static final ResourceBundle RESOURCE_BUNDLE =
            ResourceBundle.getBundle("message", Locale.ROOT);
    public static Application application = new Application();
    public static Config appConfig = new Config(application);

    static {
        /*proxy*/
        /*socks5*/
        // System.getProperties().setProperty("socksProxyHost", "localhost");
        // System.getProperties().setProperty("socksProxyPort", "1080");
        /*http*/
//        System.getProperties().setProperty("http.proxyHost", networkBean.getAddress());
//        System.getProperties().setProperty("http.proxyPort", networkBean.getPort());
        appConfig.getOpts().loadProperties(System.getProperties());

        DBConnection.setLocale("ENGLISH");
    }

    public static void main(String[] args)
            throws IOException {

        DefaultSQLExecutor sqlExecutor = null;
        String database = "ORACLE";
        String userId = null;
        String file = null;
        boolean tui = false;

        for (int i = 0; i < args.length; i++) {
            if ("--tui".equalsIgnoreCase(args[i])) {
                tui = true;
            } else if (args[i].toUpperCase().startsWith("--")) {
                database = args[i].substring(2);
            } else if (args[i].toUpperCase().startsWith("USERID=")) {
                userId = args[i].substring(7);
            } else if (args[i].toUpperCase().startsWith("START=")) {
                file = args[i].substring(6);

            }
        }

        if (tui) {
            if (userId != null || file != null) {
                throw new IllegalArgumentException("Use the TUI connection dialog. USERID and START are CLI options.");
            }
            SqlTui.launch("MYSQL".equalsIgnoreCase(database));
            return;
        }

        sqlExecutor = createSQLExecutor(database);

        if ((userId != null) && (userId.length() > 0)) {
            String cmd = "CONNECT " + userId;
            Command localCommand = new Command(CMDType.ASQL_SINGLE, CMDType.ASQL_SINGLE, cmd);
            sqlExecutor.run(localCommand);
        }

        if ((file != null) && (file.length() > 0)) {
            String cmd = "@ " + file;
            Command localCommand = new Command(CMDType.ASQL_SQL_FILE, CMDType.ASQL_SQL_FILE, cmd);
            sqlExecutor.run(localCommand);
        } else {
            sqlExecutor.run();
        }

        CommandLog commandLog = sqlExecutor.getCommandLog();
        CommandLog logFile = commandLog.getLogFile();
        if (logFile != null) {
            logFile.close();
        }

        commandLog.setLogFile(null);
    }

    public static AsqlOpts getOpts() {
        return appConfig.getOpts();
    }

    private static DefaultSQLExecutor createSQLExecutor(String database) {
        DefaultSQLExecutor sqlExecutor;
        if ("ORACLE".equalsIgnoreCase(database)) {
            sqlExecutor = new OracleSQLExecutor();
        } else if ("SYBASE".equalsIgnoreCase(database)) {
            sqlExecutor = new SybaseSQLExecutor();
        } else if ("MSSQL".equalsIgnoreCase(database)) {
            sqlExecutor = new SybaseSQLExecutor();
        } else if ("MYSQL".equalsIgnoreCase(database)) {
            sqlExecutor = new MySqlSQLExecutor();
        } else if ("PGSQL".equalsIgnoreCase(database)) {
            sqlExecutor = new PgSqlSQLExecutor();
        } else {
            sqlExecutor = new OracleSQLExecutor();
        }
        return sqlExecutor;
    }

    public static String getApplicationTitle() {
        try {
            return application.getInfoMessage();
        } catch (Exception e) {
            handleException(e);
            return Application.DEFAULT_APP_INFO_MESSAGE;
        }
    }

    public static HighlightStyle getHighlightStyle() {
        return appConfig.getName2HighlightStyle().get(getOpts().getColorScheme());
    }

    public static PromptHandler getPromptHandler() {
        return appConfig.getPromptHandler();
    }

    public static void updatePromptHandler(PromptHandler promptHandler) {
        appConfig = appConfig.withPromptHandler(promptHandler);
    }

    public static Manifest getManifest() throws IOException {
        URL base = ConsoleUtils.class.getResource("/META-INF/MANIFEST.MF");
        URLConnection c = base.openConnection();
        if (c instanceof JarURLConnection) {
            return ((JarURLConnection) c).getManifest();
        }

        return null;
    }

    public static String getManifestAttribute(String name) {
        try {
            Manifest m = getManifest();
            if (m == null) {
                return "??";
            }

            Attributes attrs = m.getAttributes("asql");
            if (attrs == null) {
                return "???";
            }

            String val = attrs.getValue(name);
            if (val == null || "".equals(val)) {
                return "????";
            }

            return val;
        } catch (Exception e) {
            e.printStackTrace();
            return "?????";
        }
    }

    public static String getApplicationContactInformation() {
        return getManifestAttribute("Implementation-Vendor");
    }

    public static Dialect getDialect() {
        final DatabaseConnection databaseConnection = DBUtils.getInstance().getDatabaseConnection();
        return databaseConnection == null || databaseConnection.getDialect() == null
                ? DialectImpl.getDefault()
                : databaseConnection.getDialect();
    }

    public static void usage() {
        ConsoleUtils.getInstance().output(loc("cmd-usage"));
    }

    public static String getVersion() {
        try {
            return application.getVersion();
        } catch (Exception e) {
            handleException(e);
            return Application.DEFAULT_APP_INFO_MESSAGE;
        }
    }

    ///////////////////////////////
    // log messages
    ///////////////////////////////
    public static String loc(String res, int param) {
        try {
            return new MessageFormat(
                    new ChoiceFormat(RESOURCE_BUNDLE.getString(res)).format(param),
                    Locale.ROOT).format(new Object[]{param});
        } catch (Exception e) {
            return res + ": " + param;
        }
    }

    public static String loc(String res, Object... params) {
        return locStatic(ConsoleUtils.getInstance().getErrorStream(), res, params);
    }

    public static String locStatic(PrintStream err,
                                   String res, Object... params) {
        try {
            return new MessageFormat(RESOURCE_BUNDLE.getString(res), Locale.ROOT)
                    .format(params);
        } catch (Exception e) {
            e.printStackTrace(err);

            try {
                return res + ": " + Arrays.toString(params);
            } catch (Exception e2) {
                return res;
            }
        }
    }

    public static String locElapsedTime(long milliseconds) {
        return loc("time-ms", milliseconds / 1000d);
    }


    ///////////////////////////////
    // Exception handling routines
    ///////////////////////////////

    public static void handleException(Throwable e) {
        while (e instanceof InvocationTargetException) {
            e = ((InvocationTargetException) e).getTargetException();
        }

        if (e instanceof SQLException) {
            handleSQLException((SQLException) e);
        } else if (!getOpts().getVerbose()) {
            // all init errors must be verbose
            if (e.getMessage() == null) {
                ConsoleUtils.getInstance().error(e.getClass().getName());
            } else {
                ConsoleUtils.getInstance().error(e.getMessage());
            }
        } else {
            e.printStackTrace(ConsoleUtils.getInstance().getErrorStream());
        }
    }

    public static void handleSQLException(SQLException e) {
        // all init errors must be verbose
        final boolean showWarnings = getOpts().getShowWarnings();
        final boolean verbose = getOpts().getVerbose();
        final boolean showNested = getOpts().getShowNestedErrs();

        if (e instanceof SQLWarning && !showWarnings) {
            return;
        }

        String type = e instanceof SQLWarning ? loc("Warning") : loc("Error");

        ConsoleUtils.getInstance().error(
                loc(e instanceof SQLWarning ? "Warning" : "Error",
                        e.getMessage() == null ? "" : e.getMessage().trim(),
                        e.getSQLState() == null ? "" : e.getSQLState().trim(),
                        e.getErrorCode()));

        if (verbose) {
            e.printStackTrace();
        }

        if (!showNested) {
            return;
        }

        for (SQLException nested = e.getNextException();
             nested != null && nested != e;
             nested = nested.getNextException()) {
            handleSQLException(nested);
        }
    }
}
