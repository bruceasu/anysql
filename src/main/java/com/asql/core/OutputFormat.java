package com.asql.core;

import com.asql.core.io.Rows;

/**
 * Converts a collection of rows into text.
 */
public interface OutputFormat {
  int print(Rows rows);
}

// End OutputFormat.java