package com.asql.core;

import java.util.Arrays;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Database-specific rule which is used for highlighting,
 * completion and line continuation.
 *
 * <p>Provides an additional set of keywords,
 * and the quotation character for SQL identifiers.
 */
public interface Dialect {
  Set<String> DEFAULT_KEYWORD_SET = BuiltInDialect.initDefaultKeywordSet();
  // SQL92 comment prefix is "--"
  // sqlline also supports shell-style "#" prefix
  String[] SQLLINE_ONE_LINE_COMMENTS = {"#", "--"};

  boolean containsKeyword(String keyword);

  Set<String> getOneLineComments();

  default Set<String> getSqlLineOneLineComments() {
    return Arrays.stream(
        SQLLINE_ONE_LINE_COMMENTS).collect(Collectors.toSet());
  }

  char getOpenQuote();

  char getCloseQuote();

  boolean isLower();

  boolean isUpper();

  /**
   * Retrieves all the "extra" characters that can be used
   * in unquoted identifier names (those beyond a-z, A-Z, 0-9 and _).
   *
   * @return the string containing the extra characters
   */
  String getExtraNameCharacters();

  CodeBlocks getCodeBlocks();

  interface CodeBlocks {
    default Predicate<String> isBlockStarting() {
      return null;
    }
    Predicate<String> isBlockStarted();
    default BiPredicate<String, String> isBlockEnding() {
      return null;
    }
    BiPredicate<String, String> isBlockEnded();
  }
}

// End Dialect.java