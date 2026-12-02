package com.asql.tools;

import com.mysql.cj.jdbc.exceptions.MySQLStatementCancelledException;
import dev.tamboui.layout.Constraint;
import dev.tamboui.style.Color;
import dev.tamboui.style.Style;
import dev.tamboui.text.CharWidth;
import dev.tamboui.toolkit.Toolkit;
import dev.tamboui.toolkit.app.ToolkitRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.toolkit.elements.Row;
import dev.tamboui.toolkit.elements.ScrollableElement;
import dev.tamboui.toolkit.elements.TableElement;
import dev.tamboui.toolkit.elements.TextElement;
import dev.tamboui.toolkit.elements.TreeElement;
import dev.tamboui.toolkit.event.EventResult;
import dev.tamboui.toolkit.event.GlobalEventHandler;
import dev.tamboui.tui.event.Event;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.widgets.form.FieldType;
import dev.tamboui.widgets.form.FormState;
import dev.tamboui.widgets.input.TextAreaState;
import dev.tamboui.widgets.table.TableState;
import dev.tamboui.widgets.tree.TreeNode;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import static dev.tamboui.toolkit.Toolkit.*;
import static dev.tamboui.toolkit.event.EventResult.*;

final class SqlTui {
    private static final Color INK = Color.hex("#131d29");
    private static final Color PAPER = Color.hex("#d9e6ee");
    private static final Color MUTED = Color.hex("#8295a7");
    private static final Color ACCENT = Color.hex("#74dbc4");
    private static final Color GOLD = Color.hex("#f0c782");

    private final ToolkitRunner runner;
    private final TuiSession session = new TuiSession();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final TextAreaState sql = new TextAreaState("SELECT 1;");
    private final List<TuiSession.QueryResult> pages = new ArrayList<>();
    private TreeElement<TuiSession.Relation> relations = Toolkit.<TuiSession.Relation>tree().id("objects");
    private final TableState selection = new TableState();
    private TableElement grid;
    private int gridWidth;
    private int columnIndex;
    private int pageIndex;
    private boolean moreAvailable;
    private boolean mysql;
    private String address = "";
    private String username = "";
    private String status = "Press F2 to connect";
    private String activity;
    private long started;
    private QueryRequest request;
    private FormState formState;
    private String detailTitle;
    private String detail;
    private String returnFocus;
    private ScrollableElement detailLines;
    private int detailWidth;

    static void launch(boolean mysql) throws IOException {
        if (System.getProperty("tamboui.backend") == null && System.getenv("TAMBOUI_BACKEND") == null) {
            System.setProperty("tamboui.backend", "panama,jline3");
        }
        try (ToolkitRunner runner = ToolkitRunner.builder().mouseCapture(true)
                .bracketedPaste(true).tickRate(Duration.ofMillis(200)).build()) {
            SqlTui ui = new SqlTui(runner, mysql);
            try {
                runner.run(ui::screen);
            } finally {
                if (ui.request != null) ui.request.cancel();
                ui.worker.execute(() -> {
                    try {
                        ui.session.close();
                    } catch (SQLException e) {
                        System.err.println(e.getMessage());
                    }
                });
                ui.worker.shutdown();
            }
        } catch (Exception e) {
            throw new IOException("Could not run the SQL workspace", e);
        }
    }

    private SqlTui(ToolkitRunner runner, boolean mysql) {
        this.runner = runner;
        this.mysql = mysql;
        focus("sql");
        runner.eventRouter().addGlobalHandler((GlobalEventHandler) this::shortcut);
    }

    private Element screen() {
        int width = runner.tuiRunner().terminal().size().width();
        String engine = mysql ? "MySQL" : "PostgreSQL";
        var header = row(text(" AnySQL ").bold().fg(INK).bg(ACCENT).length(8),
                text("  " + engine + "   " + (address.isEmpty() ? "Disconnected" : address))
                        .fg(PAPER).ellipsis().fill()).length(1);
        StyledElement<?> body;
        Row commands;
        if (detail != null) {
            body = inspector(width);
            commands = row(action(" Esc Close ", this::closeDetail));
        } else if (formState != null) {
            body = panel(" Connect ", form(formState)
                    .field("engine", "Driver", FieldType.SELECT)
                    .field("address", "Host:port/database").field("user", "Username")
                    .field("password", "Password").rounded().labelWidth(19).fieldSpacing(0)
                    .borderColor(MUTED).focusedBorderColor(ACCENT)
                    .onSubmit(ignored -> connect()).submitOnEnter(true)).rounded().borderColor(ACCENT);
            commands = row(action(" Enter Connect ", this::connect), action(" Esc Back ", this::closeForm));
        } else {
            int sidebar = Math.min(32, Math.max(12, width / 4));
            var editor = textArea(sql).id("sql").title(" SQL editor ").rounded().showLineNumbers()
                    .borderColor(MUTED).focusedBorderColor(ACCENT).highlighter("sql");
            body = row(relations.focusable().title(" Objects ").rounded()
                            .borderColor(border("objects")).length(sidebar),
                    column(editor.percent(38), results(Math.max(1, width - sidebar)).fill()).fill());
            commands = row(action(" F2 Connect ", this::openForm), action(" F5 Run ", this::runQuery),
                    action(" F4 Cancel ", this::cancel), action(" F6 Refresh ", this::refresh),
                    action(" F7 Prev ", () -> page(-1)), action(" F8 Next ", () -> page(1)),
                    action(" F10 Quit ", runner::quit));
        }
        String message = activity == null ? status
                : "%s  %.1f s".formatted(activity, (System.nanoTime() - started) / 1e9);
        return column(header, body.fill(), text(" " + message).fg(activity == null ? MUTED : GOLD)
                .ellipsis().length(1), commands.length(1)).bg(INK).fg(PAPER);
    }

    private TextElement action(String label, Runnable run) {
        return text(label).fg(ACCENT).length(label.length()).onMouseEvent(e -> {
            if (e.isPress() && e.isLeftButton()) {
                run.run();
                return HANDLED;
            }
            return UNHANDLED;
        });
    }

    private EventResult shortcut(Event event) {
        if (!(event instanceof KeyEvent key) || key.isRelease()) return UNHANDLED;
        if (key.code() == KeyCode.F10) {
            runner.quit();
        } else if (detail != null || formState != null) {
            if (key.code() != KeyCode.ESCAPE) return UNHANDLED;
            if (detail != null) closeDetail(); else closeForm();
        } else {
            switch (key.code()) {
                case F2 -> openForm();
                case F4 -> cancel();
                case F5 -> runQuery();
                case F6 -> refresh();
                case F7 -> page(-1);
                case F8 -> page(1);
                default -> { return UNHANDLED; }
            }
        }
        return HANDLED;
    }

    private void focus(String id) {
        runner.focusManager().setFocus(id);
    }

    private Color border(String id) {
        return runner.focusManager().isFocused(id) ? ACCENT : MUTED;
    }

    private void openForm() {
        if (activity != null) return;
        formState = FormState.builder().selectField("engine", List.of("PostgreSQL", "MySQL"), mysql ? 1 : 0)
                .textField("address", address).textField("user", username).maskedField("password").build();
        focus("form-field-address");
        status = "Tab to move between connection fields";
    }

    private void closeForm() {
        formState.setTextValue("password", "");
        formState = null;
        focus("sql");
        status = address.isEmpty() ? "Press F2 to connect" : "Ready";
    }

    private void connect() {
        String endpoint = formState.textValue("address").trim();
        String login = formState.textValue("user").trim();
        if (endpoint.isEmpty() || login.isEmpty()) {
            status = "Enter a host and username";
            return;
        }
        boolean useMysql = formState.selectIndex("engine") == 1;
        String password = formState.textValue("password");
        closeForm();
        submit("Connecting", () -> session.connect(useMysql ? "MYSQL" : "PGSQL", endpoint, login, password),
                found -> {
                    mysql = useMysql;
                    username = login;
                    address = endpoint;
                    clearResults();
                    showRelations(found);
                });
    }

    private void showRelations(List<TuiSession.Relation> found) {
        var root = TreeNode.<TuiSession.Relation>of(address).expanded();
        var schemas = new LinkedHashMap<String, TreeNode<TuiSession.Relation>>();
        for (var relation : found) {
            var parent = relation.schema() == null ? root : schemas.computeIfAbsent(relation.schema(), schema -> {
                var node = TreeNode.<TuiSession.Relation>of(schema).expanded();
                root.add(node);
                return node;
            });
            parent.add(TreeNode.of(relation.name(), relation).leaf());
        }
        relations = tree(root).id("objects").scrollbar().highlightColor(ACCENT)
                .nodeRenderer(node -> text(singleLine(node.label())).ellipsis());
        relations.onKeyEvent(key -> {
            if (runner.focusManager().isFocused("objects") && key.code() == KeyCode.ENTER) {
                var node = relations.selectedNode();
                if (node != null && node.data() != null) {
                    sql.setText("SELECT * FROM " + node.data().sqlName() + " LIMIT 100;");
                    focus("sql");
                    return HANDLED;
                }
            }
            return UNHANDLED;
        });
        status = found.size() + " tables and views";
    }

    private void refresh() {
        if (ready()) submit("Refreshing objects", session::tables, this::showRelations);
    }

    private boolean ready() {
        if (address.isEmpty()) status = "Press F2 to connect";
        return activity == null && !address.isEmpty();
    }

    private void cancel() {
        if (request != null) {
            activity = "Cancelling";
            request.cancel();
        }
    }

    private void runQuery() {
        if (!ready()) return;
        String query = sql.text().strip();
        if (query.isEmpty()) {
            status = "Enter SQL to run";
            return;
        }
        clearResults();
        var task = new QueryRequest();
        request = task;
        submit("Running query · F4 Cancel", () -> session.firstPage(query, task), this::addPage);
    }

    private void clearResults() {
        pages.clear();
        pageIndex = 0;
        grid = null;
        moreAvailable = false;
    }

    private void addPage(TuiSession.QueryResult page) {
        pages.add(page);
        moreAvailable = page.hasMore;
        selectPage(pages.size() - 1);
    }

    private void selectPage(int index) {
        pageIndex = index;
        grid = null;
        columnIndex = 0;
        selection.selectFirst();
        selection.setOffset(0);
        var page = pages.get(index);
        status = "Result %d   Page %d   %s".formatted(page.resultNumber, page.pageNumber, page.summary);
    }

    private void page(int direction) {
        if (activity != null || pages.isEmpty()) return;
        int next = pageIndex + direction;
        if (next >= 0 && next < pages.size()) {
            selectPage(next);
        } else if (next == pages.size() && moreAvailable) {
            moreAvailable = false;
            var task = new QueryRequest();
            request = task;
            submit("Fetching rows · F4 Cancel", () -> session.nextPage(task), this::addPage);
        }
    }

    private StyledElement<?> results(int width) {
        if (pages.isEmpty() || pages.get(pageIndex).headers.isEmpty()) {
            return panel(" Results ", text(pages.isEmpty() ? "" : pages.get(pageIndex).summary))
                    .rounded().borderColor(MUTED);
        }
        var page = pages.get(pageIndex);
        if (grid == null || gridWidth != width) {
            gridWidth = width;
            int columns = Math.min(page.headers.size(), Math.max(1, (width - 4) / 16));
            int first = Math.min(columnIndex, page.headers.size() - columns);
            var widths = new Constraint[columns];
            Arrays.fill(widths, Constraint.fill());
            var labels = new String[columns];
            for (int i = 0; i < columns; i++) {
                labels[i] = (first + i == columnIndex ? "▸ " : "") + singleLine(page.headers.get(first + i));
            }
            grid = table().title(" Results ").rounded().id("results").focusable()
                    .header(labels).widths(widths).state(selection).highlightSymbol(" ")
                    .highlightStyle(Style.EMPTY.bg(Color.hex("#28424e")).fg(PAPER))
                    .onKeyEvent(key -> navigateGrid(key, page));
            for (var values : page.rows) {
                var cells = new String[columns];
                for (int i = 0; i < columns; i++) cells[i] = singleLine(values.get(first + i));
                grid.row(cells);
            }
        }
        return grid.borderColor(border("results"));
    }

    private EventResult navigateGrid(KeyEvent key, TuiSession.QueryResult page) {
        if (!runner.focusManager().isFocused("results") || page.rows.isEmpty()) return UNHANDLED;
        int row = selection.selected();
        switch (key.code()) {
            case UP -> selection.selectPrevious();
            case DOWN -> selection.selectNext(page.rows.size());
            case HOME -> selection.selectFirst();
            case END -> selection.selectLast(page.rows.size());
            case PAGE_UP, PAGE_DOWN -> {
                int step = Math.max(1, grid.renderedArea().height() - 3);
                selection.select(Math.clamp(row + (key.code() == KeyCode.PAGE_UP ? -step : step),
                        0, page.rows.size() - 1));
            }
            case LEFT, RIGHT -> {
                columnIndex = Math.clamp(columnIndex + (key.code() == KeyCode.LEFT ? -1 : 1),
                        0, page.headers.size() - 1);
                grid = null;
            }
            case ENTER -> inspect(page.headers.get(columnIndex), page.rows.get(row).get(columnIndex));
            default -> { return UNHANDLED; }
        }
        return HANDLED;
    }

    private static String singleLine(String text) {
        return text.replaceAll("\\p{Cc}", " ");
    }

    private void inspect(String title, String value) {
        detailTitle = singleLine(title);
        detail = value;
        detailLines = null;
        returnFocus = runner.focusManager().focusedId();
        focus("detail");
    }

    private StyledElement<?> inspector(int width) {
        if (detailLines == null || detailWidth != width) {
            detailWidth = width;
            var lines = new ArrayList<Element>();
            int maxWidth = Math.max(2, width - 6);
            for (String line : detail.split("\\R", -1)) {
                var part = new StringBuilder();
                int cells = 0;
                for (int offset = 0; offset < line.length();) {
                    int cp = line.codePointAt(offset);
                    offset += Character.charCount(cp);
                    if (Character.isISOControl(cp)) cp = ' ';
                    int charWidth = CharWidth.of(cp);
                    if (cells + charWidth > maxWidth) {
                        lines.add(text(part.toString()));
                        part.setLength(0);
                        cells = 0;
                    }
                    part.appendCodePoint(cp);
                    cells += charWidth;
                }
                lines.add(text(part.toString()));
            }
            detailLines = scrollable(lines.toArray(Element[]::new)).focusable().id("detail");
        }
        return panel(" " + detailTitle + " ", detailLines).rounded().borderColor(ACCENT);
    }

    private void closeDetail() {
        detail = null;
        detailLines = null;
        focus(returnFocus == null ? "sql" : returnFocus);
    }

    private <T> void submit(String label, Callable<T> action, Consumer<T> done) {
        activity = label;
        started = System.nanoTime();
        worker.execute(() -> {
            try {
                T value = action.call();
                runner.runOnRenderThread(() -> {
                    activity = null;
                    request = null;
                    done.accept(value);
                    status += "   %.2f s".formatted((System.nanoTime() - started) / 1e9);
                });
            } catch (Exception e) {
                runner.runOnRenderThread(() -> {
                    boolean cancelled = request != null && request.wasCancelled() && e instanceof SQLException se
                            && (se instanceof MySQLStatementCancelledException
                                || "57014".equals(se.getSQLState()) || "70100".equals(se.getSQLState()));
                    activity = null;
                    request = null;
                    status = cancelled ? "Request cancelled" : "Database error";
                    if (!cancelled) inspect("Database error", Objects.toString(e.getMessage(), e.toString()));
                });
            }
        });
    }
}

