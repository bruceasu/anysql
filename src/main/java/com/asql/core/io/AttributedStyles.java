package com.asql.core.io;

import org.jline.utils.AttributedStyle;

/**
 * A collection of pre-defined attributed styles.
 */
public class AttributedStyles {
  private AttributedStyles() {}

  public static final AttributedStyle GREEN =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN);
  public static final AttributedStyle CYAN =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN);
  public static final AttributedStyle BRIGHT =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.BRIGHT);
  public static final AttributedStyle YELLOW =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.YELLOW);
  public static final AttributedStyle WHITE =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.WHITE);
  public static final AttributedStyle BLACK =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.BLACK);
  public static final AttributedStyle MAGENTA =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.MAGENTA);
  public static final AttributedStyle RED =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
  public static final AttributedStyle BLUE =
      AttributedStyle.DEFAULT.foreground(AttributedStyle.BLUE);

  public static final AttributedStyle BOLD_GREEN =
      AttributedStyle.BOLD.foreground(AttributedStyle.GREEN);
  public static final AttributedStyle BOLD_CYAN =
      AttributedStyle.BOLD.foreground(AttributedStyle.CYAN);
  public static final AttributedStyle BOLD_BRIGHT =
      AttributedStyle.BOLD.foreground(AttributedStyle.BRIGHT);
  public static final AttributedStyle BOLD_YELLOW =
      AttributedStyle.BOLD.foreground(AttributedStyle.YELLOW);
  public static final AttributedStyle BOLD_WHITE =
      AttributedStyle.BOLD.foreground(AttributedStyle.WHITE);
  public static final AttributedStyle BOLD_BLACK =
      AttributedStyle.BOLD.foreground(AttributedStyle.BLACK);
  public static final AttributedStyle BOLD_MAGENTA =
      AttributedStyle.BOLD.foreground(AttributedStyle.MAGENTA);
  public static final AttributedStyle BOLD_RED =
      AttributedStyle.BOLD.foreground(AttributedStyle.RED);
  public static final AttributedStyle BOLD_BLUE =
      AttributedStyle.BOLD.foreground(AttributedStyle.BLUE);

  public static final AttributedStyle ITALIC_GREEN =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.GREEN);
  public static final AttributedStyle ITALIC_CYAN =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.CYAN);
  public static final AttributedStyle ITALIC_BRIGHT =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.BRIGHT);
  public static final AttributedStyle ITALIC_YELLOW =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.YELLOW);
  public static final AttributedStyle ITALIC_WHITE =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.WHITE);
  public static final AttributedStyle ITALIC_BLACK =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.BLACK);
  public static final AttributedStyle ITALIC_MAGENTA =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.MAGENTA);
  public static final AttributedStyle ITALIC_RED =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.RED);
  public static final AttributedStyle ITALIC_BLUE =
      AttributedStyle.DEFAULT.italic().foreground(AttributedStyle.BLUE);
}

// End AttributedStyles.java