package com.asql.core.io;

import com.asql.core.OutputFormat;
import com.asql.tools.ASQL;

/**
 * Abstract OutputFormat.
 */
public abstract class AbstractOutputFormat implements OutputFormat {
  public int print(Rows rows) {
    int count = 0;
    Rows.Row header = rows.next();

    if (ASQL.getOpts().getShowHeader()) {
      printHeader(header);
    }
    while (rows.hasNext()) {
      printRow(rows, header, rows.next());
      count++;
    }

    printFooter(header);

    return count;
  }

  abstract void printHeader(Rows.Row header);

  abstract void printFooter(Rows.Row header);

  abstract void printRow(Rows rows, Rows.Row header, Rows.Row row);
}

// End AbstractOutputFormat.java