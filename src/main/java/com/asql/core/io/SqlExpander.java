package com.asql.core.io;

import org.jline.reader.Expander;
import org.jline.reader.History;

import java.util.Properties;

/**
 * SQLLine expander class for live templates.
 */
public class SqlExpander implements Expander {
  private Properties expandProperties = null;

  @Override public String expandHistory(History history, String line) {
    return line;
  }

  @Override public String expandVar(String word) {
    if (expandProperties != null) {
      final String expandValue = (String) expandProperties.get(word);
      if (expandValue != null) {
        return expandValue;
      }
    }
    return word;
  }

  public void reset() {
    expandProperties = null;
//    final String liveTemplatesFile = consoleUtils.getOpts().getLiveTemplatesFile();
//    if (Objects.equals(liveTemplatesFile, BuiltInProperty.LIVE_TEMPLATES.defaultValue())) {
//      return;
//    }
//    final File path = new File(liveTemplatesFile);
//    if (!path.exists() || !path.isFile()) {
//      consoleUtils.error(loc("no-file", path.getAbsolutePath()));
//      return;
//    }
//    try (BufferedReader reader = new BufferedReader(
//        new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
//      expandProperties = new Properties();
//      expandProperties.load(reader);
//    } catch (IOException e) {
//      consoleUtils.error(e);
//    }
  }
}