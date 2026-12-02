package com.asql.core.io;

import com.asql.core.OutputFormat;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import static com.asql.tools.ASQL.getOpts;

/**
 * OutputFormat for a table-like but borderless format.
 */
public class AnsiConsoleOutputFormat implements OutputFormat {

    public int print(Rows rows) {
        int index = 0;
        final int width = getCalculatedWidth();

        // normalize the columns sizes
        rows.normalizeWidths(getOpts().getMaxColumnWidth());

        for (; rows.hasNext(); ) {
            Rows.Row row = rows.next();
            AttributedString cbuf = getOutputString(
                    row, index == 0 ? AttributedStyle.INVERSE : AttributedStyle.DEFAULT);
            cbuf = cbuf.substring(0, Math.min(cbuf.length(), width));

            printRow(cbuf);

            index++;
        }

        return index - 1;
    }

    private int getCalculatedWidth() {
        final int maxWidth = getOpts().getMaxWidth();
        return Math.max(maxWidth == 0 && ConsoleUtils.getInstance().getLineReader() != null
                ? ConsoleUtils.getInstance().getLineReader().getTerminal().getWidth()
                : maxWidth, 0);
    }

    void printRow(AttributedString cbuff) {
        ConsoleUtils.getInstance().output(cbuff);
    }

    public AttributedString getOutputString(Rows.Row row, AttributedStyle style) {
        return getOutputString(row, " ", style);
    }

    private AttributedString getOutputString(
            Rows.Row row, String delim, AttributedStyle style) {
        AttributedStringBuilder builder = new AttributedStringBuilder();

        for (int i = 0; i < row.values.length; i++) {
            if (builder.length() > 0) {
                builder.append(delim);
            }
            builder.append(ConsoleUtils.rpad(row.values[i], row.sizes[i]), style);
        }

        return builder.toAttributedString();
    }
}

// End AnsiConsoleOutputFormat.java