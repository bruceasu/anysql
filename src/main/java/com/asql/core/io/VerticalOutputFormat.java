package com.asql.core.io;

import com.asql.core.OutputFormat;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;


/**
 * OutputFormat for vertical column name: value format.
 */
class VerticalOutputFormat implements OutputFormat {

  public int print(Rows rows) {
    int count = 0;
    Rows.Row header = rows.next();

    while (rows.hasNext()) {
      printRow(rows, header, rows.next());
      count++;
    }

    return count;
  }

  public void printRow(Rows rows, Rows.Row header, Rows.Row row) {
    String[] head = header.values;
    String[] vals = row.values;
    int headWidth = 0;
    for (int i = 0; i < head.length && i < vals.length; i++) {
      headWidth = Math.max(headWidth, head[i].length());
    }

    headWidth += 2;

    for (int i = 0; i < head.length && i < vals.length; i++) {
      ConsoleUtils.getInstance().output(
          new AttributedStringBuilder()
              .append(ConsoleUtils.getInstance().rpad(head[i], headWidth), AttributedStyle.BOLD)
              .append((vals[i] == null) ? "" : vals[i])
              .toAttributedString());
    }

    ConsoleUtils.getInstance().output(""); // spacing
  }
}

// End VerticalOutputFormat.java