package com.asql.core;

import com.asql.core.io.HighlightStyle;
import com.asql.core.io.PromptHandler;

import javax.script.ScriptEngineFactory;
import javax.script.ScriptEngineManager;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.sql.DatabaseMetaData;
import java.util.*;

public class Application {

  public static final String DEFAULT_APP_INFO_MESSAGE = "asql version ???";

  private static final String[] CONNECTION_URLS = {
      "jdbc:JSQLConnect://<hostname>/database=<database>",
      "jdbc:clickhouse://<host>:<port>[/<database>]",
      "jdbc:cloudscape:<database>;create=true",
      "jdbc:twtds:sqlserver://<hostname>/<database>",
      "jdbc:daffodilDB_embedded:<database>;create=true",
      "jdbc:datadirect:db2://<hostname>:50000;databaseName=<database>",
      "jdbc:inetdae:<hostname>:1433",
      "jdbc:datadirect:oracle://<hostname>:1521;SID=<database>;"
          + "MaxPooledStatements=0",
      "jdbc:datadirect:sqlserver://<hostname>:1433;SelectMethod=cursor;"
          + "DatabaseName=<database>",
      "jdbc:datadirect:sybase://<hostname>:5000",
      "jdbc:db2://<hostname>/<database>",
      "jdbc:hsqldb:<database>",
      "jdbc:hive2://<hostname>:<port>/<database>",
      "jdbc:hive2://<hostname>:<port>/<database>;"
          + "transportMode=http;"
          + "httpPath=<http_endpoint>",
      "jdbc:hive2://<hostname>:<port>/<database>;"
          + "ssl=true;"
          + "sslTrustStore=<trust_store_path>;"
          + "trustStorePassword=<trust_store_password>",
      "jdbc:idb:<database>.properties",
      "jdbc:informix-sqli://<hostname>:1526/<database>:INFORMIXSERVER=<database>",
      "jdbc:interbase://<hostname>//<database>.gdb",
      "jdbc:luciddb:http://<hostname>",
      "jdbc:microsoft:sqlserver://<hostname>:1433;DatabaseName=<database>;"
          + "SelectMethod=cursor",
      "jdbc:mysql://<hostname>/<database>?autoReconnect=true",
      "jdbc:oracle:thin:@<hostname>:1521:<database>",
      "jdbc:pointbase:<database>,database.home=<database>,create=true",
      "jdbc:postgresql://<hostname>:5432/<database>",
      "jdbc:postgresql:net//<hostname>/<database>",
      "jdbc:sybase:Tds:<hostname>:4100/<database>?ServiceName=<database>",
      "jdbc:weblogic:mssqlserver4:<database>@<hostname>:1433",
      "jdbc:odbc:<database>",
      "jdbc:sequelink://<hostname>:4003/[Oracle]",
      "jdbc:sequelink://<hostname>:4004/[Informix];Database=<database>",
      "jdbc:sequelink://<hostname>:4005/[Sybase];Database=<database>",
      "jdbc:sequelink://<hostname>:4006/[SQLServer];Database=<database>",
      "jdbc:sequelink://<hostname>:4011/[ODBC MS Access];Database=<database>",
      "jdbc:openlink://<hostname>/DSN=SQLServerDB/UID=sa/PWD=",
      "jdbc:solid://<hostname>:<port>/<UID>/<PWD>",
      "jdbc:dbaw://<hostname>:8889/<database>",
  };

  private static final List<String> DEFAULT_CONNECTION_URL_EXAMPLES =
      Collections.unmodifiableList(Arrays.asList(CONNECTION_URLS));

  private static final String[] ISOLATION_LEVELS = {
      "TRANSACTION_NONE",
      "TRANSACTION_READ_COMMITTED",
      "TRANSACTION_READ_UNCOMMITTED",
      "TRANSACTION_REPEATABLE_READ",
      "TRANSACTION_SERIALIZABLE"
  };

  private static final List<String> ISOLATION_LEVEL_LIST =
      Collections.unmodifiableList(Arrays.asList(ISOLATION_LEVELS));

  private static final String[] CONNECT_MODES = {
      "askCredentials",
      "notAskCredentials",
      "useNPTogetherOrEmpty",
  };

  private static final List<String> CONNECT_INTERACTIVE_MODES =
      Collections.unmodifiableList(Arrays.asList(CONNECT_MODES));

  /** Creates an Application. */
  public Application() {
  }

  /**
   * Returns the information message, by default "sqlline version x.x".
   *
   * <p>Override this method to return a custom information message.
   *
   * @return custom information message
   * @see #DEFAULT_APP_INFO_MESSAGE
   */
  public String getInfoMessage() {
    return getVersion();
  }

  public String getVersion() {
    final String path = "/META-INF/maven/me.asu/anysql/pom.properties";
    InputStream inputStream = getClass().getResourceAsStream(path);
    Properties properties = new Properties();
    properties.put("artifactId", "sqlline");
    properties.put("version", "???");
    if (inputStream != null) {
      // If not running from a .jar, pom.properties will not exist, and
      // inputStream is null.
      try {
        properties.load(inputStream);
      } catch (IOException e) {
        e.printStackTrace();
      }
    }
    return String.format(Locale.ROOT, "%s version %s",
        properties.getProperty("artifactId"),
        properties.getProperty("version"));
  }

  /**
   * Deprecated, now that drivers are loaded using {@link ServiceLoader}
   * and {@code META-INF/services/java.sql.Driver};
   * use {@link #allowedDrivers} instead.
   *
   * @return Collection of known drivers
   */
  @Deprecated public Collection<String> initDrivers() {
    return allowedDrivers();
  }

  /**
   * Returns the list of the class names of allowed JDBC drivers.
   *
   * <p>The default implementation returns null, which means there are
   * no restrictions, and SQLLine will use all drivers on the class path.
   *
   * <p>Override this method to modify list of allowed drivers.
   *
   * @return List of allowed drivers, null if any is allowed
   */
  public List<String> allowedDrivers() {
    return null;
  }



  /**
   * Override this method to modify connection url examples.
   *
   * <p>When overriding connection url examples, connect / open command
   * should be re-initialized unless default commands handlers are used.
   *
   * @return Collection of connection url examples
   */
  public Collection<String> getConnectionUrlExamples() {
    return DEFAULT_CONNECTION_URL_EXAMPLES;
  }

  /**
   * Override this method to modify session options.
   *
   * <p>If method is not overridden, current state of options will be
   * reset to default ({@code super.getOpts(sqlLine)}).
   *
   * <p>To update / leave current state, override this method
   * and use {@code sqlLine.getOpts()}.
   *
   *
   * @return SQLLine session options
   */
  public AsqlOpts getOpts() {
    return new AsqlOpts();
  }

  public PromptHandler getPromptHandler() {
    return new PromptHandler();
  }

  private Set<String> getMetadataMethodNames() {
    try {
      TreeSet<String> methodNames = new TreeSet<>();
      for (Method method : DatabaseMetaData.class.getDeclaredMethods()) {
        methodNames.add(method.getName());
      }

      return methodNames;
    } catch (Throwable t) {
      return Collections.emptySet();
    }
  }

  public List<String> getIsolationLevels() {
    return ISOLATION_LEVEL_LIST;
  }

  public Map<String, HighlightStyle> getName2HighlightStyle() {
    return BuiltInHighlightStyle.BY_NAME;
  }

  public Collection<String> getConnectInteractiveModes() {
    return CONNECT_INTERACTIVE_MODES;
  }

  public String getDefaultInteractiveMode() {
    return "askCredentials";
  }


  /**
   * Override this method to modify available script engine names.
   *
   * <p>If method is not overridden, current set of engine names will
   * contain first non intersected values (ordered by abc).
   *
   * @return Set of available script engine names
   */
  public Set<String> getAvailableScriptEngineNames() {
    final Set<String> result = new HashSet<>();
    final Map<String, Set<String>> fName2Aliases = new HashMap<>();
    final List<ScriptEngineFactory> factories =
        new ScriptEngineManager().getEngineFactories();
    for (ScriptEngineFactory factory: factories) {
      fName2Aliases.put(factory.getEngineName(),
          new HashSet<>(factory.getNames()));
    }
    for (Map.Entry<String, Set<String>> fEntry: fName2Aliases.entrySet()) {
      Set<String> aliases = new TreeSet<>(fEntry.getValue());
      for (Map.Entry<String, Set<String>> fEntry2: fName2Aliases.entrySet()) {
        if (fEntry.getKey().equals(fEntry2.getKey())) {
          continue;
        }
        aliases.removeAll(fEntry2.getValue());
      }
      if (!aliases.isEmpty()) {
        result.add(aliases.iterator().next());
      }
    }
    return result;
  }
}

// End Application.java