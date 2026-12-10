import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.net.URI;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.ExecutionException;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

public class BookApp extends JPanel {
    private static final String DEFAULT_URL = "jdbc:mariadb://192.168.100.174:3306/cs366-2267_slindejs08";
    private static final String PREF_NODE = "edu/uww/cs366/BookApp";
    private static final String URL_KEY = "lastJdbcUrl";
    private static final String BOOK_ORDER = " ORDER BY b.title, b.book_id LIMIT 20";

    private static final String Q1 = """
            SELECT b.book_id, b.title, p.publisher_name
            FROM book b LEFT JOIN publisher p ON p.publisher_id = b.publisher_id
            WHERE b.title LIKE CONCAT('%', ?, '%')
            """ + BOOK_ORDER;
    private static final String Q2 = """
            SELECT b.book_id, b.title
            FROM author a JOIN book_author ba ON ba.author_id = a.author_id
            JOIN book b ON b.book_id = ba.book_id
            WHERE a.author_name = ?
            """ + BOOK_ORDER;
    private static final String Q3 = """
            SELECT b.book_id, b.title, bt.tag_count
            FROM tag t JOIN book_tag bt ON bt.tag_id = t.tag_id
            JOIN book b ON b.book_id = bt.book_id
            WHERE t.tag_name = ?
            ORDER BY bt.tag_count DESC, b.book_id LIMIT 20
            """;
    private static final String Q4 = """
            SELECT b.book_id, b.title, ROUND(AVG(r.rating), 2) AS average_rating,
                   COUNT(*) AS rating_count
            FROM book b JOIN rating r ON r.book_id = b.book_id
            GROUP BY b.book_id, b.title
            HAVING COUNT(*) >= ?
            ORDER BY average_rating DESC, rating_count DESC, b.book_id LIMIT 20
            """;
    private static final String Q5 = """
            SELECT b.book_id, b.title, rl.date_added
            FROM reading_list rl JOIN book b ON b.book_id = rl.book_id
            WHERE rl.user_id = ?
            """ + BOOK_ORDER;
    private static final String Q6 = """
            SELECT u.user_name, b.book_id, b.title, r.rating
            FROM `user` u JOIN rating r ON r.user_id = u.user_id
            JOIN book b ON b.book_id = r.book_id
            WHERE u.user_id = ?
            ORDER BY r.rating DESC, b.title, b.book_id LIMIT 20
            """;
    private static final String Q7 = """
            SELECT p.publisher_name, COUNT(b.book_id) AS book_count
            FROM publisher p LEFT JOIN book b ON b.publisher_id = p.publisher_id
            GROUP BY p.publisher_id, p.publisher_name
            ORDER BY book_count DESC, p.publisher_id
            """;
    private static final String Q8 = """
            SELECT b.title, a.author_name
            FROM book b JOIN book_author ba ON ba.book_id = b.book_id
            JOIN author a ON a.author_id = ba.author_id
            WHERE b.book_id = ?
            ORDER BY a.author_name, a.author_id
            """;
    private static final String Q9 = """
            SELECT b.title, t.tag_name, bt.tag_count
            FROM book b JOIN book_tag bt ON bt.book_id = b.book_id
            JOIN tag t ON t.tag_id = bt.tag_id
            WHERE b.book_id = ?
            ORDER BY bt.tag_count DESC, t.tag_id LIMIT 20
            """;
    private static final String Q10 = """
            SELECT b.book_id, b.title
            FROM book b LEFT JOIN rating r ON r.book_id = b.book_id AND r.user_id = ?
            WHERE r.user_id IS NULL ORDER BY b.book_id LIMIT 20
            """;

    private static final String MOST_RATED = """
            SELECT b.book_id, b.title, COUNT(*) AS rating_count,
                   ROUND(AVG(r.rating), 2) AS average_rating
            FROM book b JOIN rating r ON r.book_id = b.book_id
            GROUP BY b.book_id, b.title
            ORDER BY rating_count DESC, b.book_id LIMIT 10
            """;
    private static final String TOP_BY_TAG = """
            SELECT b.book_id, b.title, ROUND(AVG(r.rating), 2) AS average_rating,
                   COUNT(*) AS rating_count
            FROM book b JOIN rating r ON r.book_id = b.book_id
            WHERE EXISTS (
                SELECT 1 FROM book_tag bt JOIN tag t ON t.tag_id = bt.tag_id
                WHERE bt.book_id = b.book_id AND LOWER(t.tag_name) = LOWER(?)
            )
            GROUP BY b.book_id, b.title
            ORDER BY average_rating DESC, rating_count DESC, b.book_id LIMIT 10
            """;
    private static final String POPULAR_AUTHORS = """
            SELECT a.author_id, a.author_name, COUNT(DISTINCT ba.book_id) AS total_books
            FROM author a JOIN book_author ba ON ba.author_id = a.author_id
            GROUP BY a.author_id, a.author_name
            ORDER BY total_books DESC, a.author_name, a.author_id LIMIT 10
            """;
    private static final String BOOK_STATS = """
            SELECT b.book_id, b.title, COUNT(r.rating) AS total_ratings,
                   ROUND(AVG(r.rating), 2) AS average_rating,
                   MIN(r.rating) AS lowest_rating, MAX(r.rating) AS highest_rating
            FROM book b LEFT JOIN rating r ON b.book_id = r.book_id
            WHERE b.book_id = ?
            GROUP BY b.book_id, b.title
            """;
    private static final String SEARCH_PUBLISHER = """
            SELECT b.book_id, b.title, p.publisher_name
            FROM book b JOIN publisher p ON p.publisher_id = b.publisher_id
            WHERE p.publisher_name LIKE CONCAT('%', ?, '%')
            """ + BOOK_ORDER;
    private static final String SEARCH_BOOKS = """
            SELECT b.book_id, b.title, p.publisher_name,
                   (SELECT ROUND(AVG(r.rating), 2) FROM rating r WHERE r.book_id = b.book_id) AS average_rating,
                   (SELECT COUNT(*) FROM rating r WHERE r.book_id = b.book_id) AS rating_count
            FROM book b LEFT JOIN publisher p ON p.publisher_id = b.publisher_id
            """;
    private static final String SEARCH_TITLE = SEARCH_BOOKS + " WHERE b.title LIKE CONCAT('%', ?, '%')" + BOOK_ORDER;
    private static final String SEARCH_AUTHOR = SEARCH_BOOKS + """
            WHERE EXISTS (
                SELECT 1 FROM book_author ba JOIN author a ON a.author_id = ba.author_id
                WHERE ba.book_id = b.book_id AND a.author_name LIKE CONCAT('%', ?, '%')
            )
            """ + BOOK_ORDER;
    private static final String SEARCH_GENRE = SEARCH_BOOKS + """
            WHERE EXISTS (
                SELECT 1 FROM book_tag bt JOIN tag t ON t.tag_id = bt.tag_id
                WHERE bt.book_id = b.book_id AND t.tag_name LIKE CONCAT('%', ?, '%')
            )
            """ + BOOK_ORDER;
    private static final String MINIMUM_AVERAGE = """
            SELECT b.book_id, b.title, p.publisher_name, ROUND(s.mean_rating, 2) AS average_rating, s.rating_count
            FROM book b JOIN (
                SELECT book_id, AVG(rating) AS mean_rating, COUNT(*) AS rating_count
                FROM rating GROUP BY book_id HAVING AVG(rating) >= ?
                ORDER BY mean_rating DESC, rating_count DESC, book_id LIMIT 20
            ) s ON s.book_id = b.book_id
            LEFT JOIN publisher p ON p.publisher_id = b.publisher_id
            ORDER BY s.mean_rating DESC, s.rating_count DESC, b.book_id
            """;
    private static final String FIND_READERS = """
            SELECT user_id, user_name FROM `user`
            WHERE user_name LIKE CONCAT('%', ?, '%')
            ORDER BY user_name, user_id LIMIT 20
            """;

    private final Connection db;
    private final List<JButton> commands = new ArrayList<>();
    private final JTable table = new JTable();
    private final JLabel status = new JLabel("Choose an action.");
    private final JTextField title = new JTextField("Harry Potter", 18);
    private final JTextField author = new JTextField("J.K. Rowling", 15);
    private final JTextField tag = new JTextField("fantasy", 13);
    private final JTextField publisher = new JTextField(17);
    private final JTextField minAverage = new JTextField("4", 4);
    private final JTextField minCount = new JTextField("50", 4);
    private final JTextField readerId = new JTextField("1", 8);
    private final JTextField bookId = new JTextField("2", 8);
    private final JTextField readerName = new JTextField(16);
    private final JComboBox<Integer> score = new JComboBox<>(new Integer[]{1, 2, 3, 4, 5});
    private boolean busy;

    BookApp(Connection db) {
        super(new BorderLayout(0, 10));
        this.db = db;
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        score.setSelectedItem(4);
        table.setModel(new ResultsModel());
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (event.getValueIsAdjusting() || table.getSelectedRow() < 0) return;
            int row = table.convertRowIndexToModel(table.getSelectedRow());
            for (int column = 0; column < table.getModel().getColumnCount(); column++) {
                String name = table.getModel().getColumnName(column);
                Object value = table.getModel().getValueAt(row, column);
                if ("book_id".equalsIgnoreCase(name)) bookId.setText(String.valueOf(value));
                if ("user_id".equalsIgnoreCase(name)) readerId.setText(String.valueOf(value));
            }
        });

        JPanel header = column();
        JLabel heading = new JLabel("Book Recommendation System");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 21f));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.add(heading);
        header.add(row("Reader ID", readerId, "Book ID", bookId,
                "Select a book in the results to fill in its ID."));

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Explore books", explorePanel());
        tabs.addTab("Reader ratings", ratingsPanel());
        tabs.addTab("Reading list", readingListPanel());
        tabs.addTab("Database demo", demoPanel());
        tabs.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.add(tabs);
        add(header, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    private JPanel explorePanel() {
        JPanel panel = column();
        panel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        panel.add(row("Title contains", title, searchButton("Search title", title, "Title search", SEARCH_TITLE, "a title"),
                "Author contains", author, searchButton("Find author", author, "Author search", SEARCH_AUTHOR, "an author name")));
        panel.add(row("Tag or genre", tag, searchButton("Find genre", tag, "Genre search", SEARCH_GENRE, "a tag"),
                button("Browse exact tag", () -> checkpointQuery(2, false)),
                button("Top rated by tag", () -> routine("TopRatedBooksByTag", TOP_BY_TAG, required(tag, "a tag")))));
        panel.add(row("Publisher contains", publisher,
                searchButton("Find publisher", publisher, "Books by publisher", SEARCH_PUBLISHER, "a publisher"),
                "Minimum average", minAverage, button("Filter by rating",
                        () -> query("Books by minimum average", MINIMUM_AVERAGE, averageValue()))));
        panel.add(row("Minimum ratings", minCount, button("Top rated books", () -> checkpointQuery(3, false)),
                button("Most rated books", () -> routine("MostRatedBook", MOST_RATED)),
                button("Popular authors", () -> routine("GetPopularAuthors", POPULAR_AUTHORS))));
        panel.add(row("For the selected book",
                button("Rating statistics", () -> routine("BookRatingStatistics", BOOK_STATS, book())),
                button("Author credits", () -> query("Q8 · Author credits", Q8, book())),
                button("Book tags", () -> query("Q9 · Book tags", Q9, book()))));
        return panel;
    }

    private JPanel ratingsPanel() {
        JPanel panel = column();
        panel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        panel.add(row("Reader name contains", readerName,
                searchButton("Find reader", readerName, "Reader search", FIND_READERS, "a reader name"),
                "Select a reader in the results to fill in their ID."));
        panel.add(row("Rating", score, button("Save or update rating", this::saveRating),
                button("Delete rating", this::deleteRating)));
        panel.add(row(button("Show reader ratings", () -> query("Q6 · Reader ratings", Q6, reader())),
                button("Find unrated books", () -> query("Q10 · Books this reader has not rated", Q10, reader()))));
        return panel;
    }

    private JPanel readingListPanel() {
        JPanel panel = column();
        panel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        panel.add(row("Use the Reader ID above. To add or remove a book, enter or select its Book ID."));
        panel.add(row(button("Show saved books", () -> query("Reading list", "CALL sp_get_reading_list(?)", reader())),
                button("Add book", this::addSavedBook),
                button("Remove book", this::removeSavedBook)));
        return panel;
    }

    private JPanel demoPanel() {
        JPanel panel = column();
        panel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        String[] indexedQueries = {QUERY_LABELS[0], QUERY_LABELS[2], QUERY_LABELS[3], QUERY_LABELS[6], QUERY_LABELS[9]};
        int[] indexedChoices = {0, 2, 3, 6, 9};
        JComboBox<String> queries = new JComboBox<>(QUERY_LABELS);
        JComboBox<String> plans = new JComboBox<>(indexedQueries);
        panel.add(row(button("Search via stored procedure", () -> routine("sp_search_books", Q1, required(title, "a title"))),
                button("Count books by publisher", () -> query("Q7 · Publisher counts", Q7)),
                button("Show table sizes", this::tableSizes)));
        panel.add(row("Checkpoint 3", queries, button("Run checkpoint query", () -> checkpointQuery(queries.getSelectedIndex(), false))));
        panel.add(row("Checkpoint 4", plans,
                button("Show live query plan", () -> checkpointQuery(indexedChoices[plans.getSelectedIndex()], true)),
                button("Show recorded timings", this::showTimings)));
        panel.add(row("Queries use the IDs and filters you entered. Checkpoint author and tag names use exact matches."));
        return panel;
    }

    private static final String[] QUERY_LABELS = {
            "Q1 · Title search", "Q2 · Author books", "Q3 · Books by tag count", "Q4 · Top rated books",
            "Q5 · Reading list", "Q6 · Reader ratings", "Q7 · Publisher counts", "Q8 · Author credits",
            "Q9 · Book tags", "Q10 · Unrated books"
    };

    private void checkpointQuery(int choice, boolean explain) {
        String sql = new String[]{Q1, Q2, Q3, Q4, Q5, Q6, Q7, Q8, Q9, Q10}[choice];
        String label = QUERY_LABELS[choice];
        if (explain) {
            sql = "EXPLAIN " + sql;
            label += " query plan";
        }
        switch (choice) {
            case 0 -> query(label, sql, required(title, "a title"));
            case 1 -> query(label, sql, required(author, "an author name"));
            case 2 -> query(label, sql, required(tag, "a tag"));
            case 3 -> query(label, sql, positiveInt(minCount, "Minimum ratings"));
            case 4, 5, 9 -> query(label, sql, reader());
            case 6 -> query(label, sql);
            case 7, 8 -> query(label, sql, book());
        }
    }

    private void showTimings() {
        ResultsModel timings = new ResultsModel("query", "before_index_seconds", "after_index_seconds");
        timings.addRow(new Object[]{"Q1 · Title search", 0.015, 0.013});
        timings.addRow(new Object[]{"Q3 · Tag search", 0.022, 0.082});
        timings.addRow(new Object[]{"Q4 · Top rated books", 5.183, 2.751});
        timings.addRow(new Object[]{"Q7 · Publisher counts", 0.032, 0.018});
        timings.addRow(new Object[]{"Q10 · Unrated books", 0.001, 0.002});
        showResults("Checkpoint 4 recorded timings", timings);
    }

    private void tableSizes() {
        run("Live table sizes", () -> {
            ResultsModel sizes = new ResultsModel("table_name", "rows", "columns");
            // These are the project tables. No table name comes from a textbox.
            String[] names = {"author", "book", "book_author", "book_tag", "publisher",
                    "rating", "reading_list", "tag", "user"};
            for (String name : names) {
                ResultsModel size = execute("""
                        SELECT (SELECT COUNT(*) FROM `%s`) AS row_count, COUNT(*) AS column_count
                        FROM information_schema.columns
                        WHERE table_schema = DATABASE() AND table_name = ?
                        """.formatted(name), name);
                sizes.addRow(new Object[]{name, size.getValueAt(0, 0), size.getValueAt(0, 1)});
            }
            return sizes;
        });
    }

    private void saveRating() {
        int user = reader();
        int book = book();
        int rating = (Integer) score.getSelectedItem();
        if (!confirm("Save rating " + rating + " for reader " + user + " and book " + book + "?")) return;
        run("Rating saved", () -> execute("CALL sp_save_rating(?, ?, ?)", user, book, rating));
    }

    private void deleteRating() {
        int user = reader();
        int book = book();
        if (!confirm("Delete the rating for reader " + user + " and book " + book + "?")) return;
        run("Delete rating", () -> execute("DELETE FROM rating WHERE user_id = ? AND book_id = ?", user, book));
    }

    private void addSavedBook() {
        int user = reader();
        int book = book();
        if (!confirm("Add book " + book + " to reader " + user + "'s list?")) return;
        Date today = Date.valueOf(LocalDate.now());
        run("Book added", () -> execute("CALL sp_add_to_reading_list(?, ?, ?)", user, book, today));
    }

    private void removeSavedBook() {
        int user = reader();
        int book = book();
        if (!confirm("Remove book " + book + " from reader " + user + "'s list?")) return;
        run("Remove saved book", () -> execute("CALL sp_remove_from_reading_list(?, ?)", user, book));
    }

    private boolean confirm(String message) {
        return JOptionPane.showConfirmDialog(this, message, "Confirm database change",
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
    }

    private int reader() { return positiveInt(readerId, "Reader ID"); }
    private int book() { return positiveInt(bookId, "Book ID"); }

    private static int positiveInt(JTextField field, String name) {
        try {
            int number = Integer.parseInt(field.getText().trim());
            if (number > 0) return number;
        } catch (NumberFormatException ignored) {
            // Show the same message for all invalid whole numbers.
        }
        throw new IllegalArgumentException(name + " must be a positive whole number.");
    }

    private static String required(JTextField field, String name) {
        String value = field.getText().trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Enter " + name + ".");
        if (value.length() > 255) throw new IllegalArgumentException("Use at most 255 characters.");
        return value;
    }

    private BigDecimal averageValue() {
        try {
            BigDecimal number = new BigDecimal(minAverage.getText().trim());
            if (number.compareTo(BigDecimal.ONE) >= 0 && number.compareTo(BigDecimal.valueOf(5)) <= 0) return number;
        } catch (NumberFormatException ignored) {
            // Show the same message for nonnumbers and out-of-range values.
        }
        throw new IllegalArgumentException("Minimum average must be a number from 1 to 5.");
    }

    private JButton button(String label, Runnable action) {
        JButton button = new JButton(label);
        commands.add(button);
        button.addActionListener(event -> {
            if (busy) return;
            try {
                action.run();
            } catch (IllegalArgumentException ex) {
                status.setText(ex.getMessage());
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Check your input", JOptionPane.WARNING_MESSAGE);
            }
        });
        return button;
    }

    private JButton searchButton(String label, JTextField field, String resultLabel, String sql, String hint) {
        JButton search = button(label, () -> query(resultLabel, sql, required(field, hint)));
        field.addActionListener(event -> search.doClick());
        return search;
    }

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }

    private static JPanel row(Object... items) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        for (Object item : items) {
            if (item instanceof String label) row.add(new JLabel(label));
            else row.add((Component) item);
        }
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    private void query(String label, String sql, Object... parameters) {
        run(label, () -> execute(sql, parameters));
    }

    private void routine(String name, String fallback, Object... parameters) {
        String arguments = String.join(", ", Collections.nCopies(parameters.length, "?"));
        run(name, () -> {
            try {
                return execute("CALL " + name + "(" + arguments + ")", parameters);
            } catch (SQLException ex) {
                if (ex.getErrorCode() != 1305) throw ex;
                ResultsModel results = execute(fallback, parameters);
                results.note = " · Procedure is missing. Used the equivalent query.";
                return results;
            }
        });
    }

    private void run(String label, DatabaseAction action) {
        busy = true;
        commands.forEach(button -> button.setEnabled(false));
        status.setText("Running " + label + "...");
        new SwingWorker<ResultsModel, Void>() {
            @Override
            protected ResultsModel doInBackground() throws SQLException { return action.run(); }

            @Override
            protected void done() {
                try {
                    showResults(label, get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    status.setText("Action interrupted.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    status.setText("Could not complete " + label + ".");
                    JOptionPane.showMessageDialog(BookApp.this, databaseMessage(cause),
                            "Database action failed", JOptionPane.ERROR_MESSAGE);
                } finally {
                    busy = false;
                    commands.forEach(button -> button.setEnabled(true));
                }
            }
        }.execute();
    }

    private String databaseMessage(Throwable error) {
        if (error instanceof SQLException sql) {
            return switch (sql.getErrorCode()) {
                case 1062 -> "This entry already exists.";
                case 1452 -> "Check that the reader ID and book ID exist.";
                case 1305 -> "A stored procedure is missing. Check the project database setup.";
                default -> sql.getMessage();
            };
        }
        return error.getMessage();
    }

    private void showResults(String label, ResultsModel model) {
        table.setModel(model);
        String result = model.getRowCount() == 0 ? "No matching rows."
                : model.getRowCount() + (model.getRowCount() == 1 ? " row." : " rows.");
        status.setText(label + " · " + result + model.note);
    }

    private ResultsModel execute(String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = db.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) statement.setObject(i + 1, parameters[i]);
            boolean hasRows = statement.execute();
            ResultsModel results = null;
            int affected = 0;
            // CALL can return both a result table and a trailing update count.
            while (hasRows || statement.getUpdateCount() != -1) {
                if (hasRows) {
                    try (ResultSet rows = statement.getResultSet()) {
                        if (results == null) results = readResults(rows);
                    }
                } else {
                    affected += statement.getUpdateCount();
                }
                hasRows = statement.getMoreResults();
            }
            if (results != null) return results;
            ResultsModel count = new ResultsModel("rows_affected");
            count.addRow(new Object[]{affected});
            return count;
        }
    }

    private ResultsModel readResults(ResultSet rows) throws SQLException {
        ResultSetMetaData meta = rows.getMetaData();
        String[] columns = new String[meta.getColumnCount()];
        for (int i = 0; i < columns.length; i++) columns[i] = meta.getColumnLabel(i + 1);
        ResultsModel results = new ResultsModel(columns);
        while (rows.next()) {
            Object[] values = new Object[columns.length];
            for (int i = 0; i < values.length; i++) values[i] = rows.getObject(i + 1);
            results.addRow(values);
        }
        return results;
    }

    private static class ResultsModel extends DefaultTableModel {
        private String note = "";

        ResultsModel(String... columns) { super(columns, 0); }

        @Override
        public boolean isCellEditable(int row, int column) { return false; }

        @Override
        public Class<?> getColumnClass(int column) {
            for (int row = 0; row < getRowCount(); row++) {
                Object value = getValueAt(row, column);
                if (value != null) return value.getClass();
            }
            return Object.class;
        }
    }

    @FunctionalInterface
    private interface DatabaseAction {
        ResultsModel run() throws SQLException;
    }

    // Persist a plain endpoint and recognized non-secret options only. Other URL forms
    // can still connect for this session. Never write the original URL as a fallback.
    static String urlForPreferences(String url) {
        if (!url.startsWith("jdbc:")) return null;
        try {
            URI uri = URI.create(url.substring(5));
            if (!("mariadb".equals(uri.getScheme()) || "mysql".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getRawFragment() != null
                    || !uri.getRawPath().matches("/?[a-zA-Z0-9_$.-]*")) return null;
            String endpoint = "jdbc:" + uri.getScheme() + "://" + uri.getHost()
                    + (uri.getPort() < 0 ? "" : ":" + uri.getPort()) + uri.getRawPath();
            StringJoiner options = new StringJoiner("&");
            if (uri.getRawQuery() != null) {
                for (String option : uri.getRawQuery().split("&")) {
                    String name = option.split("=", 2)[0];
                    if (name.matches("(?i)user(name)?|password|passwd|pwd")) continue;
                    if (!option.matches("(?i)(connectTimeout|socketTimeout)=[0-9]+"
                            + "|(useSsl|requireSsl|verifyServerCertificate|allowPublicKeyRetrieval|tcpKeepAlive)=(true|false)"
                            + "|sslMode=(disable[d]?|trust|verify-ca|verify-full|required|preferred|verify_ca|verify_identity)")) {
                        return null;
                    }
                    options.add(option);
                }
            }
            return options.length() == 0 ? endpoint : endpoint + "?" + options;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String lastUrl() {
        try {
            return Preferences.userRoot().node(PREF_NODE).get(URL_KEY, DEFAULT_URL);
        } catch (SecurityException ex) {
            return DEFAULT_URL;
        }
    }

    private static String rememberUrl(String url) {
        String safe = urlForPreferences(url);
        if (safe == null || safe.length() > Preferences.MAX_VALUE_LENGTH) {
            return "Connected. This URL format is used for this session only.";
        }
        try {
            Preferences prefs = Preferences.userRoot().node(PREF_NODE);
            prefs.put(URL_KEY, safe);
            prefs.flush();
            return "Choose an action.";
        } catch (BackingStoreException | SecurityException ex) {
            return "Connected. Could not save the URL preference.";
        }
    }

    public static void main(String[] args) {
        String url = JOptionPane.showInputDialog("JDBC URL (use your working Lab 2 host and port)", lastUrl());
        if (url == null) return;
        url = url.trim();
        String user = JOptionPane.showInputDialog("MariaDB username", "slindejs08");
        if (user == null) return;
        JPasswordField password = new JPasswordField();
        if (JOptionPane.showConfirmDialog(null, password, "MariaDB password",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        char[] entered = password.getPassword();
        password.setText("");
        try {
            Connection db = DriverManager.getConnection(url, user, new String(entered));
            String message = rememberUrl(url);
            SwingUtilities.invokeLater(() -> {
                JFrame window = new JFrame("Book Recommendation System");
                window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                BookApp app = new BookApp(db);
                app.status.setText(message);
                window.setContentPane(app);
                window.setMinimumSize(new Dimension(980, 530));
                window.setSize(1070, 670);
                window.setLocationRelativeTo(null);
                window.setVisible(true);
            });
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(null, ex.getMessage(), "Connection failed", JOptionPane.ERROR_MESSAGE);
        } finally {
            Arrays.fill(entered, '\0');
        }
    }
}
