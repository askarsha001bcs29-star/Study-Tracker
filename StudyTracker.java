import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Study Tracker - a colourful desktop app built with Java Swing.
 *
 * Features:
 *  - Dashboard: stat cards, hours-per-subject bar chart, daily goal ring, motivational quotes,
 *    plus a learning strip (tests, scores, badges, next achievement)
 *  - Sessions: add / search / sort / delete study sessions
 *  - Study Timer: focus timer that logs the session automatically
 *  - Learn & Practice: AI notes + topic tests with scores and review
 *  - AI Tutor: chatbot for doubts
 *  - Achievements: marks-based badges
 *  - Progress: subject-wise progress and recommendations
 *  - Data is saved to study_tracker_data.txt and study_tracker_learning.txt in your home folder
 *
 * AI key (FREE, Google Gemini): get a key at https://aistudio.google.com/apikey, then set the environment
 *   variable GEMINI_API_KEY (or put the key in ~/.study_tracker_key).
 *
 * Compile:  javac StudyTracker.java
 * Run:      java StudyTracker
 */
public class StudyTracker extends JFrame {

    // ---------- colour palette ----------
    static final Color BG = new Color(0xF4F6FB);
    static final Color SIDEBAR = new Color(0x1E1B3A);
    static final Color PURPLE = new Color(0x6C5CE7);
    static final Color PINK = new Color(0xFD79A8);
    static final Color TEAL = new Color(0x00B8B0);
    static final Color ORANGE = new Color(0xFF9F43);
    static final Color BLUE = new Color(0x0984E3);
    static final Color RED = new Color(0xEE5253);
    static final Color GREEN = new Color(0x10AC84);
    static final Color TEXT = new Color(0x2D3436);
    static final Color MUTED = new Color(0x8395A7);
    static final Color[] PALETTE = {
            PURPLE, PINK, TEAL, ORANGE, BLUE, GREEN, new Color(0xF368E0), new Color(0xE1B12C)
    };

    static final String FONT = "SansSerif";

    // ---------- data ----------
    static class Session {
        LocalDate date;
        String subject, topic, mood;
        int minutes;

        Session(LocalDate date, String subject, String topic, int minutes, String mood) {
            this.date = date;
            this.subject = subject;
            this.topic = topic;
            this.minutes = minutes;
            this.mood = mood;
        }
    }

    private final List<Session> sessions = new ArrayList<>();
    private int goalMinutes = 120;
    private final String username;      // the logged-in account
    private final Path dataFile;        // this account's own session file
    private javax.swing.Timer clockTimer, quoteTimer;

    // ---------- UI pieces ----------
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    private final JLabel pageTitle = new JLabel("Dashboard");
    private final JLabel clockLabel = new JLabel();
    private final List<RoundButton> navButtons = new ArrayList<>();

    private final JLabel[] statValues = new JLabel[4];
    private final BarChart chart = new BarChart();
    private final Ring goalRing = new Ring();
    private JSpinner goalSpinner;
    private final JLabel quoteLabel = new JLabel();

    // ---------- learning features (NEW) ----------
    private final LearningStore learn;   // this account's own tests and badges
    private final JLabel[] learnValues = new JLabel[4];
    private final JLabel nextLabel = new JLabel(" ");
    private final JProgressBar nextBar = new JProgressBar(0, 100);
    private final JLabel recentLabel = new JLabel(" ");
    private PracticePage practicePage;
    private ChatPage chatPage;
    private AchievementsPage achPage;
    private ProgressPage progPage;

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"Date", "Subject", "Topic", "Minutes", "Mood"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return c == 3 ? Integer.class : String.class;
        }
    };
    private final JTable table = new JTable(tableModel);
    private TableRowSorter<DefaultTableModel> sorter;

    private final DefaultComboBoxModel<String> formSubjectModel = new DefaultComboBoxModel<>();
    private final DefaultComboBoxModel<String> timerSubjectModel = new DefaultComboBoxModel<>();
    private final JComboBox<String> formSubject = new JComboBox<>(formSubjectModel);
    private final JComboBox<String> timerSubject = new JComboBox<>(timerSubjectModel);
    private final JTextField topicField = new JTextField();
    private final JTextField dateField = new JTextField(LocalDate.now().toString());
    private final JSpinner minutesSpinner = new JSpinner(new SpinnerNumberModel(45, 5, 600, 5));
    private final JComboBox<String> moodBox =
            new JComboBox<>(new String[]{"Focused", "Super", "Okay", "Tired", "Distracted"});
    private final JLabel statusLabel = new JLabel(" ");

    // timer page
    private final Ring timerRing = new Ring();
    private final JSpinner focusSpinner = new JSpinner(new SpinnerNumberModel(25, 1, 180, 1));
    private RoundButton startBtn;
    private javax.swing.Timer studyTimer;
    private int remaining = 25 * 60, total = 25 * 60;
    private boolean running = false, started = false;

    private static final String[] QUOTES = {
            "\"The secret of getting ahead is getting started.\"",
            "Small steps every day lead to big results.",
            "Don't watch the clock - do what it does. Keep going.",
            "Discipline is choosing what you want most over what you want now.",
            "Study hard now, celebrate later.",
            "Consistency beats intensity. Show up today!"
    };

    // =====================================================================
    //  Construction
    // =====================================================================
    public StudyTracker(String username) {
        super("Study Tracker - " + username);
        this.username = username;
        Path userDir = UserStore.dirFor(username);      // every account has its own folder
        this.dataFile = userDir.resolve("study_tracker_data.txt");
        this.learn = new LearningStore(userDir.resolve("study_tracker_learning.txt"), username);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1200, 780);
        setMinimumSize(new Dimension(1050, 700));
        setLocationRelativeTo(null);

        loadData();
        learn.load();

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.add(buildSidebar(), BorderLayout.WEST);

        JPanel right = new JPanel(new BorderLayout());
        right.setOpaque(false);
        right.add(buildHeader(), BorderLayout.NORTH);

        pages.setOpaque(false);
        pages.setBorder(new EmptyBorder(20, 24, 20, 24));
        pages.add(buildDashboard(), "dash");
        pages.add(buildSessionsPage(), "sessions");
        pages.add(buildTimerPage(), "timer");
        practicePage = new PracticePage(this, learn);
        chatPage = new ChatPage();
        achPage = new AchievementsPage(learn);
        progPage = new ProgressPage(this, learn);
        pages.add(practicePage, "learn");
        pages.add(chatPage, "chat");
        pages.add(achPage, "badges");
        pages.add(progPage, "progress");
        right.add(pages, BorderLayout.CENTER);

        root.add(right, BorderLayout.CENTER);
        setContentPane(root);

        refreshAll();
        showPage("dash", "Dashboard", 0);
        startClocks();
    }

    // ---------- sidebar ----------
    private JPanel buildSidebar() {
        JPanel side = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setPaint(new GradientPaint(0, 0, SIDEBAR, 0, getHeight(), new Color(0x2D2660)));
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setPreferredSize(new Dimension(230, 0));
        side.setBorder(new EmptyBorder(26, 16, 20, 16));

        JLabel logo = new JLabel("StudyTracker");
        logo.setFont(new Font(FONT, Font.BOLD, 24));
        logo.setForeground(Color.WHITE);
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tag = new JLabel("learn. track. grow.");
        tag.setFont(new Font(FONT, Font.ITALIC, 12));
        tag.setForeground(new Color(0xB8B2E8));
        tag.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(logo);
        side.add(tag);
        side.add(Box.createVerticalStrut(34));

        String[][] items = {
                {"Dashboard", "dash"}, {"Sessions", "sessions"}, {"Study Timer", "timer"},
                {"Learn & Practice", "learn"}, {"AI Tutor", "chat"},
                {"Achievements", "badges"}, {"Progress", "progress"}
        };
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            final String title = items[i][0];
            final String card = items[i][1];
            RoundButton b = new RoundButton(title, new Color(255, 255, 255, 0));
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setBorder(new EmptyBorder(0, 20, 0, 0));
            b.setFont(new Font(FONT, Font.BOLD, 15));
            b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
            b.setPreferredSize(new Dimension(200, 46));
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            b.addActionListener(e -> showPage(card, title, idx));
            navButtons.add(b);
            side.add(b);
            side.add(Box.createVerticalStrut(8));
        }

        side.add(Box.createVerticalGlue());
        JLabel who = new JLabel("Signed in as " + username);
        who.setFont(new Font(FONT, Font.BOLD, 13));
        who.setForeground(Color.WHITE);
        who.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(who);
        side.add(Box.createVerticalStrut(8));
        RoundButton out = new RoundButton("Logout", RED);
        out.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        out.setPreferredSize(new Dimension(200, 40));
        out.setAlignmentX(Component.LEFT_ALIGNMENT);
        out.addActionListener(e -> logout());
        side.add(out);
        side.add(Box.createVerticalStrut(12));
        JLabel foot = new JLabel("<html>Mini Project<br>Java Swing</html>");
        foot.setFont(new Font(FONT, Font.PLAIN, 12));
        foot.setForeground(new Color(0x9C96CF));
        foot.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(foot);
        return side;
    }

    private void showPage(String card, String title, int index) {
        cards.show(pages, card);
        pageTitle.setText(title);
        for (int i = 0; i < navButtons.size(); i++) {
            navButtons.get(i).setBase(i == index ? PURPLE : new Color(255, 255, 255, 0));
        }
    }

    // ---------- header ----------
    private JPanel buildHeader() {
        JPanel header = new GradientPanel(PURPLE, PINK);
        header.setLayout(new BorderLayout());
        header.setBorder(new EmptyBorder(18, 28, 18, 28));
        header.setPreferredSize(new Dimension(0, 84));

        pageTitle.setFont(new Font(FONT, Font.BOLD, 28));
        pageTitle.setForeground(Color.WHITE);
        header.add(pageTitle, BorderLayout.WEST);

        clockLabel.setFont(new Font(FONT, Font.BOLD, 14));
        clockLabel.setForeground(Color.WHITE);
        clockLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        header.add(clockLabel, BorderLayout.EAST);
        return header;
    }

    private void startClocks() {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy   |   hh:mm:ss a");
        clockTimer = new javax.swing.Timer(1000, e -> clockLabel.setText(LocalDateTime.now().format(f)));
        clockTimer.setInitialDelay(0);
        clockTimer.start();

        final int[] q = {0};
        quoteLabel.setText(QUOTES[0]);
        quoteTimer = new javax.swing.Timer(8000, e -> {
            q[0] = (q[0] + 1) % QUOTES.length;
            quoteLabel.setText(QUOTES[q[0]]);
        });
        quoteTimer.start();
    }

    /** Closes this account's window and returns to the login screen. */
    private void logout() {
        if (running || (practicePage != null && practicePage.testInProgress())) {
            int ok = JOptionPane.showConfirmDialog(this,
                    "A timer or test is still running and will be lost. Log out anyway?",
                    "Logout", JOptionPane.YES_NO_OPTION);
            if (ok != JOptionPane.YES_OPTION) return;
        } else if (JOptionPane.showConfirmDialog(this, "Log out of " + username + "?",
                "Logout", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        clockTimer.stop();
        quoteTimer.stop();
        studyTimer.stop();
        if (practicePage != null) practicePage.stopClock();
        dispose();
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }

    // =====================================================================
    //  Dashboard page
    // =====================================================================
    private JPanel buildDashboard() {
        JPanel dash = new JPanel(new BorderLayout(0, 18));
        dash.setOpaque(false);

        // stat cards
        JPanel stats = new JPanel(new GridLayout(1, 4, 18, 0));
        stats.setOpaque(false);
        stats.setPreferredSize(new Dimension(0, 120));
        Color[][] grads = {
                {new Color(0x6C5CE7), new Color(0xA29BFE)},
                {new Color(0xFF7675), new Color(0xFD79A8)},
                {new Color(0x00B8B0), new Color(0x55EFC4)},
                {new Color(0xFF9F43), new Color(0xFECA57)}
        };
        String[] captions = {"Total Hours Studied", "Study Sessions", "Subjects", "Day Streak"};
        for (int i = 0; i < 4; i++) {
            Card c = new Card(grads[i][0], grads[i][1]);
            c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
            c.setBorder(new EmptyBorder(18, 22, 24, 28));
            statValues[i] = new JLabel("0");
            statValues[i].setFont(new Font(FONT, Font.BOLD, 36));
            statValues[i].setForeground(Color.WHITE);
            JLabel cap = new JLabel(captions[i]);
            cap.setFont(new Font(FONT, Font.BOLD, 13));
            cap.setForeground(new Color(255, 255, 255, 220));
            c.add(statValues[i]);
            c.add(Box.createVerticalStrut(2));
            c.add(cap);
            stats.add(c);
        }
        dash.add(stats, BorderLayout.NORTH);

        // middle: chart + goal ring
        JPanel mid = new JPanel(new GridBagLayout());
        mid.setOpaque(false);
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.weighty = 1;

        Card chartCard = new Card(Color.WHITE, Color.WHITE);
        chartCard.setLayout(new BorderLayout(0, 8));
        chartCard.setBorder(new EmptyBorder(16, 20, 22, 26));
        chartCard.add(sectionTitle("Time by Subject"), BorderLayout.NORTH);
        chartCard.add(chart, BorderLayout.CENTER);
        g.gridx = 0;
        g.weightx = 0.64;
        g.insets = new Insets(0, 0, 0, 12);
        mid.add(chartCard, g);

        Card goalCard = new Card(Color.WHITE, Color.WHITE);
        goalCard.setLayout(new BorderLayout(0, 8));
        goalCard.setBorder(new EmptyBorder(16, 20, 22, 26));
        goalCard.add(sectionTitle("Today's Goal"), BorderLayout.NORTH);
        goalCard.add(goalRing, BorderLayout.CENTER);

        JPanel goalRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        goalRow.setOpaque(false);
        JLabel gl = new JLabel("Daily goal (min):");
        gl.setFont(new Font(FONT, Font.BOLD, 13));
        gl.setForeground(MUTED);
        goalSpinner = new JSpinner(new SpinnerNumberModel(goalMinutes, 10, 1000, 10));
        goalSpinner.setPreferredSize(new Dimension(80, 28));
        goalSpinner.addChangeListener(e -> {
            goalMinutes = (Integer) goalSpinner.getValue();
            saveData();
            refreshStats();
        });
        goalRow.add(gl);
        goalRow.add(goalSpinner);
        goalCard.add(goalRow, BorderLayout.SOUTH);
        g.gridx = 1;
        g.weightx = 0.36;
        g.insets = new Insets(0, 12, 0, 0);
        mid.add(goalCard, g);
        dash.add(mid, BorderLayout.CENTER);

        // bottom: quote banner
        Card quoteCard = new Card(new Color(0x0984E3), new Color(0x6C5CE7));
        quoteCard.setLayout(new BorderLayout());
        quoteCard.setBorder(new EmptyBorder(14, 24, 20, 30));
        quoteLabel.setFont(new Font(FONT, Font.ITALIC | Font.BOLD, 16));
        quoteLabel.setForeground(Color.WHITE);
        quoteCard.add(quoteLabel, BorderLayout.CENTER);
        quoteCard.setPreferredSize(new Dimension(0, 70));
        JPanel south = new JPanel(new BorderLayout(0, 14));
        south.setOpaque(false);
        south.add(buildLearningStrip(), BorderLayout.NORTH);
        south.add(quoteCard, BorderLayout.SOUTH);
        dash.add(south, BorderLayout.SOUTH);
        return dash;
    }

    private JLabel sectionTitle(String s) {
        JLabel l = new JLabel(s);
        l.setFont(new Font(FONT, Font.BOLD, 17));
        l.setForeground(TEXT);
        return l;
    }

    // =====================================================================
    //  Sessions page
    // =====================================================================
    private JPanel buildSessionsPage() {
        JPanel page = new JPanel(new BorderLayout(18, 0));
        page.setOpaque(false);
        page.add(buildForm(), BorderLayout.WEST);
        page.add(buildTableCard(), BorderLayout.CENTER);
        return page;
    }

    private JPanel buildForm() {
        Card card = new Card(Color.WHITE, Color.WHITE);
        card.setLayout(new GridBagLayout());
        card.setBorder(new EmptyBorder(18, 22, 26, 28));
        card.setPreferredSize(new Dimension(330, 0));

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.weightx = 1;
        g.insets = new Insets(3, 0, 3, 0);
        int row = 0;

        g.gridy = row++;
        g.insets = new Insets(0, 0, 10, 0);
        card.add(sectionTitle("Log a Study Session"), g);
        g.insets = new Insets(3, 0, 3, 0);

        formSubject.setEditable(true);
        styleInput(formSubject);
        styleInput(topicField);
        styleInput(dateField);
        styleInput(minutesSpinner);
        styleInput(moodBox);

        row = addField(card, g, row, "Subject", formSubject);
        row = addField(card, g, row, "Topic", topicField);
        row = addField(card, g, row, "Date (yyyy-mm-dd)", dateField);
        row = addField(card, g, row, "Duration (minutes)", minutesSpinner);
        row = addField(card, g, row, "How did it go?", moodBox);

        RoundButton add = new RoundButton("Add Session", PURPLE);
        add.setPreferredSize(new Dimension(100, 44));
        add.addActionListener(e -> addFromForm());
        g.gridy = row++;
        g.insets = new Insets(16, 0, 4, 0);
        card.add(add, g);

        RoundButton clear = new RoundButton("Clear Form", ORANGE);
        clear.setPreferredSize(new Dimension(100, 40));
        clear.addActionListener(e -> {
            topicField.setText("");
            dateField.setText(LocalDate.now().toString());
            minutesSpinner.setValue(45);
            statusLabel.setText(" ");
        });
        g.gridy = row++;
        g.insets = new Insets(4, 0, 4, 0);
        card.add(clear, g);

        statusLabel.setFont(new Font(FONT, Font.BOLD, 13));
        g.gridy = row++;
        card.add(statusLabel, g);

        // push everything up
        g.gridy = row;
        g.weighty = 1;
        g.fill = GridBagConstraints.BOTH;
        JPanel filler = new JPanel();
        filler.setOpaque(false);
        card.add(filler, g);
        return card;
    }

    private int addField(JPanel p, GridBagConstraints g, int row, String label, JComponent comp) {
        JLabel l = new JLabel(label);
        l.setFont(new Font(FONT, Font.BOLD, 12));
        l.setForeground(MUTED);
        g.gridy = row++;
        g.insets = new Insets(8, 0, 2, 0);
        p.add(l, g);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 2, 0);
        p.add(comp, g);
        return row;
    }

    private void styleInput(JComponent c) {
        c.setFont(new Font(FONT, Font.PLAIN, 14));
        c.setPreferredSize(new Dimension(100, 36));
        if (c instanceof JTextField) {
            c.setBorder(new javax.swing.border.CompoundBorder(
                    new LineBorder(new Color(0xDFE4EA), 1, true), new EmptyBorder(4, 8, 4, 8)));
        }
    }

    private JPanel buildTableCard() {
        Card card = new Card(Color.WHITE, Color.WHITE);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(16, 20, 22, 26));

        JPanel top = new JPanel(new BorderLayout(12, 0));
        top.setOpaque(false);
        top.add(sectionTitle("Study History"), BorderLayout.WEST);

        JTextField search = new JTextField();
        styleInput(search);
        search.setToolTipText("Search subject, topic, mood or date");
        top.add(search, BorderLayout.CENTER);

        RoundButton del = new RoundButton("Delete Selected", RED);
        del.setPreferredSize(new Dimension(150, 36));
        del.addActionListener(e -> deleteSelected());
        top.add(del, BorderLayout.EAST);
        card.add(top, BorderLayout.NORTH);

        // table styling
        table.setRowHeight(36);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFont(new Font(FONT, Font.PLAIN, 14));
        table.setSelectionBackground(new Color(0xE0DBFF));
        table.setFillsViewportHeight(true);
        sorter = new TableRowSorter<>(tableModel);
        table.setRowSorter(sorter);

        DefaultTableCellRenderer cell = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel,
                                                           boolean foc, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, sel, false, r, c);
                l.setBorder(new EmptyBorder(0, 12, 0, 12));
                l.setHorizontalAlignment(c == 3 ? SwingConstants.CENTER : SwingConstants.LEFT);
                l.setFont(new Font(FONT, Font.PLAIN, 14));
                l.setBackground(sel ? new Color(0xE0DBFF) : (r % 2 == 0 ? Color.WHITE : new Color(0xF8F9FF)));
                l.setForeground(TEXT);
                if (c == 1) {
                    l.setForeground(subjectColor(String.valueOf(v)));
                    l.setFont(new Font(FONT, Font.BOLD, 14));
                } else if (c == 3) {
                    l.setText(v + " min");
                    l.setFont(new Font(FONT, Font.BOLD, 14));
                    l.setForeground(BLUE);
                } else if (c == 4) {
                    l.setFont(new Font(FONT, Font.BOLD, 13));
                    l.setForeground(moodColor(String.valueOf(v)));
                }
                return l;
            }
        };
        table.setDefaultRenderer(Object.class, cell);
        table.setDefaultRenderer(String.class, cell);
        table.setDefaultRenderer(Integer.class, cell);

        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel,
                                                           boolean foc, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, false, false, r, c);
                l.setOpaque(true);
                l.setBackground(PURPLE);
                l.setForeground(Color.WHITE);
                l.setFont(new Font(FONT, Font.BOLD, 14));
                l.setBorder(new EmptyBorder(0, 12, 0, 12));
                l.setHorizontalAlignment(c == 3 ? SwingConstants.CENTER : SwingConstants.LEFT);
                return l;
            }
        });
        table.getTableHeader().setPreferredSize(new Dimension(0, 40));
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(100);
        table.getColumnModel().getColumn(1).setPreferredWidth(130);
        table.getColumnModel().getColumn(2).setPreferredWidth(220);
        table.getColumnModel().getColumn(3).setPreferredWidth(90);
        table.getColumnModel().getColumn(4).setPreferredWidth(100);

        search.getDocument().addDocumentListener(new DocumentListener() {
            private void apply() {
                String s = search.getText().trim();
                sorter.setRowFilter(s.isEmpty() ? null : RowFilter.regexFilter("(?i)" + Pattern.quote(s)));
            }

            public void insertUpdate(DocumentEvent e) {
                apply();
            }

            public void removeUpdate(DocumentEvent e) {
                apply();
            }

            public void changedUpdate(DocumentEvent e) {
                apply();
            }
        });

        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(new LineBorder(new Color(0xECEFF5)));
        sp.getViewport().setBackground(Color.WHITE);
        card.add(sp, BorderLayout.CENTER);
        return card;
    }

    private void addFromForm() {
        Object item = formSubject.getEditor().getItem();
        String subject = item == null ? "" : item.toString().trim();
        if (subject.isEmpty()) {
            setStatus("Please enter a subject.", RED);
            return;
        }
        LocalDate date;
        try {
            date = LocalDate.parse(dateField.getText().trim());
        } catch (Exception ex) {
            setStatus("Date must look like 2026-10-07.", RED);
            return;
        }
        String topic = topicField.getText().trim();
        if (topic.isEmpty()) topic = "General study";
        int mins = (Integer) minutesSpinner.getValue();
        addSession(new Session(date, clean(subject), clean(topic), mins, (String) moodBox.getSelectedItem()));
        topicField.setText("");
        setStatus("Session added! Keep it up!", GREEN);
    }

    private void setStatus(String msg, Color c) {
        statusLabel.setText(msg);
        statusLabel.setForeground(c);
    }

    private void deleteSelected() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            JOptionPane.showMessageDialog(this, "Select one or more sessions first.");
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, "Delete " + rows.length + " session(s)?",
                "Confirm delete", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        List<Integer> idx = new ArrayList<>();
        for (int r : rows) idx.add(table.convertRowIndexToModel(r));
        Collections.sort(idx, Collections.reverseOrder());
        for (int i : idx) sessions.remove(i);
        saveData();
        refreshAll();
    }

    // =====================================================================
    //  Timer page
    // =====================================================================
    private JPanel buildTimerPage() {
        JPanel page = new JPanel(new GridBagLayout());
        page.setOpaque(false);

        Card card = new Card(Color.WHITE, Color.WHITE);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(20, 30, 28, 36));
        card.setPreferredSize(new Dimension(560, 560));

        // top row: subject + minutes
        JPanel top = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        top.setOpaque(false);
        timerSubject.setEditable(true);
        timerSubject.setPreferredSize(new Dimension(180, 36));
        timerSubject.setFont(new Font(FONT, Font.PLAIN, 14));
        focusSpinner.setPreferredSize(new Dimension(70, 36));
        focusSpinner.setFont(new Font(FONT, Font.PLAIN, 14));
        JLabel a = new JLabel("Subject:");
        a.setFont(new Font(FONT, Font.BOLD, 13));
        a.setForeground(MUTED);
        JLabel b = new JLabel("Minutes:");
        b.setFont(new Font(FONT, Font.BOLD, 13));
        b.setForeground(MUTED);
        top.add(a);
        top.add(timerSubject);
        top.add(b);
        top.add(focusSpinner);
        card.add(top, BorderLayout.NORTH);

        timerRing.setPreferredSize(new Dimension(340, 340));
        timerRing.setColors(PINK, PURPLE);
        card.add(timerRing, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        btns.setOpaque(false);
        startBtn = new RoundButton("Start", GREEN);
        startBtn.setPreferredSize(new Dimension(120, 44));
        RoundButton reset = new RoundButton("Reset", ORANGE);
        reset.setPreferredSize(new Dimension(110, 44));
        RoundButton finish = new RoundButton("Finish & Log", BLUE);
        finish.setPreferredSize(new Dimension(140, 44));
        btns.add(startBtn);
        btns.add(reset);
        btns.add(finish);
        card.add(btns, BorderLayout.SOUTH);

        startBtn.addActionListener(e -> toggleTimer());
        reset.addActionListener(e -> resetTimer());
        finish.addActionListener(e -> finishEarly());
        focusSpinner.addChangeListener(e -> {
            if (!started) {
                total = remaining = (Integer) focusSpinner.getValue() * 60;
                updateTimerRing();
            }
        });

        studyTimer = new javax.swing.Timer(1000, e -> {
            remaining--;
            updateTimerRing();
            if (remaining <= 0) timerDone();
        });
        updateTimerRing();
        page.add(card);
        return page;
    }

    private void toggleTimer() {
        if (!running) {
            if (!started) {
                total = remaining = (Integer) focusSpinner.getValue() * 60;
                started = true;
            }
            running = true;
            studyTimer.start();
            startBtn.setText("Pause");
            startBtn.setBase(ORANGE);
        } else {
            running = false;
            studyTimer.stop();
            startBtn.setText("Resume");
            startBtn.setBase(GREEN);
        }
    }

    private void resetTimer() {
        studyTimer.stop();
        running = false;
        started = false;
        total = remaining = (Integer) focusSpinner.getValue() * 60;
        startBtn.setText("Start");
        startBtn.setBase(GREEN);
        updateTimerRing();
    }

    private void finishEarly() {
        int mins = (total - remaining) / 60;
        if (!started || mins < 1) {
            JOptionPane.showMessageDialog(this, "Study for at least one minute before logging.");
            return;
        }
        logTimerSession(mins);
        resetTimer();
    }

    private void timerDone() {
        studyTimer.stop();
        Toolkit.getDefaultToolkit().beep();
        int mins = total / 60;
        logTimerSession(mins);
        resetTimer();
        JOptionPane.showMessageDialog(this, "Great job! " + mins + " minutes logged.",
                "Focus session complete", JOptionPane.INFORMATION_MESSAGE);
    }

    private void logTimerSession(int mins) {
        Object item = timerSubject.getEditor().getItem();
        String subject = item == null ? "" : item.toString().trim();
        if (subject.isEmpty()) subject = "General";
        addSession(new Session(LocalDate.now(), clean(subject), "Focus timer", mins, "Focused"));
    }

    private void updateTimerRing() {
        timerRing.setProgress(total == 0 ? 0 : (double) remaining / total);
        timerRing.setTexts(String.format("%02d:%02d", Math.max(remaining, 0) / 60, Math.max(remaining, 0) % 60),
                running ? "stay focused!" : (started ? "paused" : "ready"));
    }

    // =====================================================================
    //  Data handling
    // =====================================================================
    private void addSession(Session s) {
        sessions.add(s);
        saveData();
        refreshAll();
    }

    private void refreshAll() {
        tableModel.setRowCount(0);
        for (Session s : sessions) {
            tableModel.addRow(new Object[]{s.date.toString(), s.subject, s.topic, s.minutes, s.mood});
        }
        refreshSubjects();
        refreshStats();
        refreshLearning();   // NEW
    }

    private void refreshSubjects() {
        Set<String> subs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Collections.addAll(subs, "Mathematics", "Physics", "Chemistry", "Programming", "English");
        for (Session s : sessions) subs.add(s.subject);
        fillCombo(formSubject, formSubjectModel, subs);
        fillCombo(timerSubject, timerSubjectModel, subs);
    }

    private void fillCombo(JComboBox<String> box, DefaultComboBoxModel<String> model, Set<String> items) {
        Object keep = box.getEditor().getItem();
        model.removeAllElements();
        for (String s : items) model.addElement(s);
        if (keep != null && !keep.toString().isEmpty()) box.setSelectedItem(keep.toString());
        else if (model.getSize() > 0) box.setSelectedIndex(0);
    }

    private void refreshStats() {
        int totalMin = 0, todayMin = 0;
        Set<String> subjects = new HashSet<>();
        Set<LocalDate> days = new HashSet<>();
        Map<String, Integer> bySubject = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        LocalDate today = LocalDate.now();
        for (Session s : sessions) {
            totalMin += s.minutes;
            if (s.date.equals(today)) todayMin += s.minutes;
            subjects.add(s.subject.toLowerCase());
            days.add(s.date);
            bySubject.merge(s.subject, s.minutes, Integer::sum);
        }
        int streak = 0;
        LocalDate d = days.contains(today) ? today : today.minusDays(1);
        while (days.contains(d)) {
            streak++;
            d = d.minusDays(1);
        }
        statValues[0].setText(String.format("%.1f h", totalMin / 60.0));
        statValues[1].setText(String.valueOf(sessions.size()));
        statValues[2].setText(String.valueOf(subjects.size()));
        statValues[3].setText(streak + (streak == 1 ? " day" : " days"));

        // top 8 subjects, biggest first
        List<Map.Entry<String, Integer>> list = new ArrayList<>(bySubject.entrySet());
        list.sort((x, y) -> y.getValue() - x.getValue());
        Map<String, Integer> top = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(8, list.size()); i++) top.put(list.get(i).getKey(), list.get(i).getValue());
        chart.setData(top);

        double p = goalMinutes == 0 ? 0 : Math.min(1.0, (double) todayMin / goalMinutes);
        goalRing.setColors(p >= 1 ? GREEN : TEAL, p >= 1 ? new Color(0x55EFC4) : BLUE);
        goalRing.setProgress(p);
        goalRing.setTexts((int) Math.round(p * 100) + "%", todayMin + " / " + goalMinutes + " min");
    }

    private void loadData() {
        sessions.clear();
        try (Connection c = Database.getConnection()) {
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT goal_minutes FROM study_goals WHERE username=?")) {
                p.setString(1, username);
                try (ResultSet r = p.executeQuery()) {
                    if (r.next()) goalMinutes = r.getInt(1);
                }
            }
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT study_date, subject, topic, minutes, mood FROM study_sessions WHERE username=? ORDER BY id")) {
                p.setString(1, username);
                try (ResultSet r = p.executeQuery()) {
                    while (r.next()) {
                        sessions.add(new Session(r.getDate("study_date").toLocalDate(),
                                r.getString("subject"), r.getString("topic"),
                                r.getInt("minutes"), r.getString("mood")));
                    }
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Could not load study data from MySQL: " + ex.getMessage());
        }
    }

    private void saveData() {
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO study_goals(username, goal_minutes) VALUES(?, ?) " +
                        "ON DUPLICATE KEY UPDATE goal_minutes=VALUES(goal_minutes)")) {
                    p.setString(1, username);
                    p.setInt(2, goalMinutes);
                    p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement("DELETE FROM study_sessions WHERE username=?")) {
                    p.setString(1, username);
                    p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO study_sessions(username, study_date, subject, topic, minutes, mood) VALUES(?,?,?,?,?,?)")) {
                    for (Session s : sessions) {
                        p.setString(1, username);
                        p.setDate(2, java.sql.Date.valueOf(s.date));
                        p.setString(3, s.subject);
                        p.setString(4, s.topic);
                        p.setInt(5, s.minutes);
                        p.setString(6, s.mood);
                        p.addBatch();
                    }
                    p.executeBatch();
                }
                c.commit();
            } catch (SQLException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Could not save data to MySQL: " + ex.getMessage());
        }
    }

    // =====================================================================
    //  Learning features (NEW) - paste this whole block inside the class
    // =====================================================================
    /** Row of small cards on the dashboard: tests, latest score, average, badges, next achievement. */
    private JPanel buildLearningStrip() {
        JPanel strip = new JPanel(new GridBagLayout());
        strip.setOpaque(false);
        strip.setPreferredSize(new Dimension(0, 86));
        Color[][] gr = {
                {PURPLE, new Color(0xA29BFE)},
                {new Color(0xFF7675), PINK},
                {TEAL, new Color(0x55EFC4)},
                {ORANGE, new Color(0xFECA57)}
        };
        String[] caps = {"Tests Completed", "Latest Score", "Average Score", "Badges Earned"};
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.weighty = 1;
        g.weightx = 1;
        for (int i = 0; i < 4; i++) {
            Card c = new Card(gr[i][0], gr[i][1]);
            c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
            c.setBorder(new EmptyBorder(10, 16, 16, 20));
            learnValues[i] = new JLabel("0");
            learnValues[i].setFont(new Font(FONT, Font.BOLD, 24));
            learnValues[i].setForeground(Color.WHITE);
            JLabel cap = new JLabel(caps[i]);
            cap.setFont(new Font(FONT, Font.BOLD, 12));
            cap.setForeground(new Color(255, 255, 255, 220));
            c.add(learnValues[i]);
            c.add(cap);
            g.gridx = i;
            g.insets = new Insets(0, i == 0 ? 0 : 7, 0, 7);
            strip.add(c, g);
        }
        Card next = new Card(Color.WHITE, Color.WHITE);
        next.setLayout(new BoxLayout(next, BoxLayout.Y_AXIS));
        next.setBorder(new EmptyBorder(8, 16, 14, 20));
        nextLabel.setFont(new Font(FONT, Font.BOLD, 12));
        nextLabel.setForeground(TEXT);
        nextBar.setBorderPainted(false);
        nextBar.setForeground(PURPLE);
        nextBar.setBackground(new Color(0xE9ECF5));
        nextBar.setPreferredSize(new Dimension(100, 8));
        nextBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
        recentLabel.setFont(new Font(FONT, Font.PLAIN, 11));
        recentLabel.setForeground(MUTED);
        nextLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        nextBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        recentLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        next.add(nextLabel);
        next.add(Box.createVerticalStrut(4));
        next.add(nextBar);
        next.add(Box.createVerticalStrut(5));
        next.add(recentLabel);
        g.gridx = 4;
        g.weightx = 2;
        g.insets = new Insets(0, 7, 0, 0);
        strip.add(next, g);
        return strip;
    }

    /** Re-reads test/badge data and updates the dashboard strip and the new pages. */
    void refreshLearning() {
        if (learnValues[0] == null) return;            // dashboard not built yet
        boolean none = learn.attempts.isEmpty();
        learnValues[0].setText(String.valueOf(learn.attempts.size()));
        learnValues[1].setText(none ? "-" : Math.round(learn.latest().pct()) + "%");
        learnValues[2].setText(none ? "-" : Math.round(learn.average()) + "%");
        learnValues[3].setText(learn.earned.size() + " / " + LearningStore.BADGES.length);
        LearningStore.Badge nb = learn.nextBadge();
        if (nb == null) {
            nextLabel.setText("All badges earned - amazing!");
            nextBar.setValue(100);
            nextBar.setToolTipText(null);
        } else {
            nextLabel.setText("Next: " + nb.name);
            nextBar.setValue((int) Math.round(learn.progress(nb) * 100));
            nextBar.setToolTipText(learn.progressText(nb));
        }
        String recent = "Recent: " + learn.recentSummary(2);
        recentLabel.setText(LearningStore.clip(recent, 44));
        recentLabel.setToolTipText(recent);
        if (practicePage != null) practicePage.refreshChoices();
        if (achPage != null) achPage.refresh();
        if (progPage != null) progPage.refresh();
    }

    /** Used by the new pages. */
    List<Session> sessionList() {
        return sessions;
    }

    /** Jumps to the AI Tutor page and sends a question. */
    void openChat(String prompt) {
        showPage("chat", "AI Tutor", 4);
        chatPage.send(prompt);
    }

    private static String clean(String s) {
        return s.replace("\t", " ").replace("\n", " ").replace("\r", " ");
    }

    // =====================================================================
    //  Colour helpers
    // =====================================================================
    static Color subjectColor(String subject) {
        return PALETTE[Math.abs(subject.toLowerCase().hashCode() % PALETTE.length)];
    }

    static Color moodColor(String mood) {
        switch (mood) {
            case "Super":
                return GREEN;
            case "Focused":
                return BLUE;
            case "Okay":
                return ORANGE;
            case "Tired":
                return new Color(0x8E7CC3);
            default:
                return RED;
        }
    }

    static Color mix(Color a, Color b, double t) {
        return new Color(
                (int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    // =====================================================================
    //  Custom components
    // =====================================================================

    /** Panel with a diagonal colour gradient. */
    static class GradientPanel extends JPanel {
        private final Color c1, c2;

        GradientPanel(Color c1, Color c2) {
            this.c1 = c1;
            this.c2 = c2;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setPaint(new GradientPaint(0, 0, c1, getWidth(), getHeight(), c2));
            g2.fillRect(0, 0, getWidth(), getHeight());
        }
    }

    /** Rounded card with a soft shadow and a gradient fill. */
    static class Card extends JPanel {
        private final Color c1, c2;

        Card(Color c1, Color c2) {
            this.c1 = c1;
            this.c2 = c2;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            smooth(g2);
            int w = getWidth(), h = getHeight();
            g2.setColor(new Color(40, 30, 90, 22));
            g2.fill(new RoundRectangle2D.Double(4, 6, w - 8, h - 8, 26, 26));
            g2.setPaint(new GradientPaint(0, 0, c1, w, h, c2));
            g2.fill(new RoundRectangle2D.Double(0, 0, w - 6, h - 6, 26, 26));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Flat rounded button with hover and press effects. */
    static class RoundButton extends JButton {
        private Color base;

        RoundButton(String text, Color base) {
            super(text);
            this.base = base;
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setForeground(Color.WHITE);
            setFont(new Font(FONT, Font.BOLD, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        void setBase(Color c) {
            base = c;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            smooth(g2);
            int a = base.getAlpha();
            Color c = base;
            if (getModel().isPressed()) {
                c = a < 255 ? alpha(base, a + 70) : base.darker();
            } else if (getModel().isRollover()) {
                c = a < 255 ? alpha(base, a + 35) : base.brighter();
            }
            g2.setColor(c);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 18, 18));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Circular progress ring with centred text. */
    static class Ring extends JPanel {
        private double progress = 0;
        private String center = "", sub = "";
        private Color c1 = TEAL, c2 = BLUE;

        Ring() {
            setOpaque(false);
            setPreferredSize(new Dimension(260, 240));
        }

        void setProgress(double p) {
            progress = Math.max(0, Math.min(1, p));
            repaint();
        }

        void setTexts(String center, String sub) {
            this.center = center;
            this.sub = sub;
            repaint();
        }

        void setColors(Color a, Color b) {
            c1 = a;
            c2 = b;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            smooth(g);
            int w = getWidth(), h = getHeight();
            int size = Math.min(w, h) - 40;
            if (size < 40) {
                g.dispose();
                return;
            }
            int x = (w - size) / 2, y = (h - size) / 2;
            float stroke = Math.max(10, size / 14f);
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0xE9ECF5));
            g.draw(new Ellipse2D.Double(x, y, size, size));
            if (progress > 0) {
                g.setPaint(new GradientPaint(x, y, c1, x + size, y + size, c2));
                g.draw(new Arc2D.Double(x, y, size, size, 90, -360 * progress, Arc2D.OPEN));
            }
            g.setColor(TEXT);
            g.setFont(new Font(FONT, Font.BOLD, Math.max(22, size / 5)));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(center, (w - fm.stringWidth(center)) / 2, h / 2 + fm.getAscent() / 3);
            g.setColor(MUTED);
            g.setFont(new Font(FONT, Font.BOLD, 14));
            fm = g.getFontMetrics();
            g.drawString(sub, (w - fm.stringWidth(sub)) / 2, h / 2 + size / 5 + 8);
            g.dispose();
        }
    }

    /** Colourful bar chart of study time per subject. */
    static class BarChart extends JPanel {
        private Map<String, Integer> data = new LinkedHashMap<>();

        BarChart() {
            setOpaque(false);
            setPreferredSize(new Dimension(400, 250));
        }

        void setData(Map<String, Integer> d) {
            data = d;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            smooth(g);
            int w = getWidth(), h = getHeight();
            if (data.isEmpty()) {
                g.setColor(MUTED);
                g.setFont(new Font(FONT, Font.ITALIC, 15));
                String m = "No data yet - add your first study session!";
                g.drawString(m, (w - g.getFontMetrics().stringWidth(m)) / 2, h / 2);
                g.dispose();
                return;
            }
            int left = 46, right = 10, top = 24, bottom = 38;
            int cw = w - left - right, ch = h - top - bottom;
            int max = 1;
            for (int v : data.values()) max = Math.max(max, v);
            double maxH = Math.max(1, Math.ceil(max / 60.0));

            g.setFont(new Font(FONT, Font.PLAIN, 11));
            g.setStroke(new BasicStroke(1f));
            for (int i = 0; i <= 4; i++) {
                int y = top + ch - (int) (ch * i / 4.0);
                g.setColor(new Color(0xECEFF5));
                g.drawLine(left, y, left + cw, y);
                g.setColor(MUTED);
                g.drawString(String.format("%.1fh", maxH * i / 4.0), 4, y + 4);
            }

            int n = data.size();
            int slot = cw / n;
            int bw = Math.min(70, (int) (slot * 0.6));
            int i = 0;
            Shape oldClip = g.getClip();
            for (Map.Entry<String, Integer> e : data.entrySet()) {
                int bh = (int) (ch * (e.getValue() / 60.0) / maxH);
                int x = left + i * slot + (slot - bw) / 2;
                int y = top + ch - bh;
                Color c = subjectColor(e.getKey());
                g.setClip(oldClip);
                g.clipRect(0, top, w, ch);
                g.setPaint(new GradientPaint(x, y, c, x, y + Math.max(bh, 1), mix(c, Color.WHITE, 0.45)));
                g.fill(new RoundRectangle2D.Double(x, y, bw, bh + 14, 14, 14));
                g.setClip(oldClip);

                g.setColor(TEXT);
                g.setFont(new Font(FONT, Font.BOLD, 12));
                String val = String.format("%.1fh", e.getValue() / 60.0);
                g.drawString(val, x + (bw - g.getFontMetrics().stringWidth(val)) / 2, y - 6);

                g.setColor(MUTED);
                g.setFont(new Font(FONT, Font.BOLD, 11));
                String name = e.getKey();
                int maxChars = Math.max(4, slot / 7);
                if (name.length() > maxChars) name = name.substring(0, maxChars - 1) + ".";
                g.drawString(name, x + (bw - g.getFontMetrics().stringWidth(name)) / 2, top + ch + 20);
                i++;
            }
            g.dispose();
        }
    }

    // =====================================================================
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
                // fall back to the default look and feel
            }
            try {
                Database.initialize();
                new LoginFrame().setVisible(true);   // the app starts at the login screen
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(null,
                        "Could not connect to MySQL. Check that MySQL Server is running, " +
                        "the Connector/J JAR is added, and your password is configured.\n\n" + ex.getMessage(),
                        "Database connection error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}


/**
 * Keeps practice-test attempts and earned badges, saves them to
 * study_tracker_learning.txt (same style as study_tracker_data.txt),
 * and works out badge progress.
 */
class LearningStore {

    // ---- Badge rules: change these numbers to reconfigure the badges ----
    static int PASS_PCT = 60, GOOD_PCT = 80, MASTER_PCT = 90, PERFECT_PCT = 100;
    static int STREAK_DAYS = 5, EXPERT_TESTS = 5, EXPERT_AVG = 80;

    static class Attempt {
        final LocalDate date;
        final String subject, topic, difficulty, answers;
        final int total, correct, seconds;

        Attempt(LocalDate date, String subject, String topic, String difficulty,
                int total, int correct, int seconds, String answers) {
            this.date = date;
            this.subject = tidy(subject);
            this.topic = tidy(topic);
            this.difficulty = tidy(difficulty);
            this.total = total;
            this.correct = correct;
            this.seconds = seconds;
            this.answers = answers;
        }

        double pct() {
            return total == 0 ? 0 : 100.0 * correct / total;
        }
    }

    static class Badge {
        final String id, name, icon, desc;
        final Color color;

        Badge(String id, String name, String icon, String desc, Color color) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.desc = desc;
            this.color = color;
        }
    }

    static final Badge[] BADGES = {
            new Badge("first", "First Step", "1st", "Complete your first practice test.", StudyTracker.TEAL),
            new Badge("pass", "Quick Learner", PASS_PCT + "%", "Score " + PASS_PCT + "% or above in a test.", StudyTracker.BLUE),
            new Badge("good", "Knowledge Champion", GOOD_PCT + "%", "Score " + GOOD_PCT + "% or above in a test.", StudyTracker.PURPLE),
            new Badge("master", "Master of the Topic", MASTER_PCT + "%", "Score " + MASTER_PCT + "% or above in a test.", StudyTracker.ORANGE),
            new Badge("perfect", "Perfect Score", "100", "Score " + PERFECT_PCT + "% in a test.", StudyTracker.PINK),
            new Badge("streak", "Consistency Star", STREAK_DAYS + "d", "Take tests on " + STREAK_DAYS + " different days.", StudyTracker.GREEN),
            new Badge("improve", "Improvement Badge", "UP", "Beat your earlier score on the same topic.", new Color(0xF368E0)),
            new Badge("expert", "Subject Expert", "EXP", "Average " + EXPERT_AVG + "%+ over " + EXPERT_TESTS + " tests in one subject.", new Color(0xE1B12C))
    };

    final List<Attempt> attempts = new ArrayList<>();          // oldest first
    final Map<String, LocalDate> earned = new LinkedHashMap<>(); // badge id -> date earned
    private final Path file; // retained only to avoid changing the surrounding project structure
    private final String username;

    LearningStore(Path file, String username) {
        this.file = file;
        this.username = username;
    }

    // ---------- saving / loading ----------
    void load() {
        attempts.clear();
        earned.clear();
        try (Connection c = Database.getConnection()) {
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT test_date, subject, topic, difficulty, total_questions, correct_answers, seconds_taken, answers " +
                    "FROM learning_attempts WHERE username=? ORDER BY id")) {
                p.setString(1, username);
                try (ResultSet r = p.executeQuery()) {
                    while (r.next()) {
                        attempts.add(new Attempt(r.getDate("test_date").toLocalDate(),
                                r.getString("subject"), r.getString("topic"), r.getString("difficulty"),
                                r.getInt("total_questions"), r.getInt("correct_answers"),
                                r.getInt("seconds_taken"), r.getString("answers")));
                    }
                }
            }
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT badge_id, earned_date FROM earned_badges WHERE username=?")) {
                p.setString(1, username);
                try (ResultSet r = p.executeQuery()) {
                    while (r.next()) earned.put(r.getString("badge_id"), r.getDate("earned_date").toLocalDate());
                }
            }
        } catch (SQLException ex) {
            System.err.println("Could not load learning data from MySQL: " + ex.getMessage());
        }
    }

    boolean save() {
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement p = c.prepareStatement("DELETE FROM learning_attempts WHERE username=?")) {
                    p.setString(1, username);
                    p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO learning_attempts(username, test_date, subject, topic, difficulty, total_questions, correct_answers, seconds_taken, answers) VALUES(?,?,?,?,?,?,?,?,?)")) {
                    for (Attempt a : attempts) {
                        p.setString(1, username);
                        p.setDate(2, java.sql.Date.valueOf(a.date));
                        p.setString(3, a.subject);
                        p.setString(4, a.topic);
                        p.setString(5, a.difficulty);
                        p.setInt(6, a.total);
                        p.setInt(7, a.correct);
                        p.setInt(8, a.seconds);
                        p.setString(9, a.answers);
                        p.addBatch();
                    }
                    p.executeBatch();
                }
                try (PreparedStatement p = c.prepareStatement("DELETE FROM earned_badges WHERE username=?")) {
                    p.setString(1, username);
                    p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO earned_badges(username, badge_id, earned_date) VALUES(?,?,?)")) {
                    for (Map.Entry<String, LocalDate> e : earned.entrySet()) {
                        p.setString(1, username);
                        p.setString(2, e.getKey());
                        p.setDate(3, java.sql.Date.valueOf(e.getValue()));
                        p.addBatch();
                    }
                    p.executeBatch();
                }
                c.commit();
                return true;
            } catch (SQLException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            System.err.println("Could not save learning data to MySQL: " + ex.getMessage());
            return false;
        }
    }

    /** Saves a finished test and returns the badges it unlocked (never duplicates). */
    List<Badge> record(Attempt a) {
        attempts.add(a);
        List<Badge> fresh = new ArrayList<>();
        for (Badge b : BADGES) {
            if (!earned.containsKey(b.id) && progress(b) >= 1.0) {
                earned.put(b.id, LocalDate.now());
                fresh.add(b);
            }
        }
        save();
        return fresh;
    }

    // ---------- statistics ----------
    Attempt latest() {
        return attempts.isEmpty() ? null : attempts.get(attempts.size() - 1);
    }

    double average() {
        if (attempts.isEmpty()) return 0;
        double s = 0;
        for (Attempt a : attempts) s += a.pct();
        return s / attempts.size();
    }

    double bestPct() {
        double b = 0;
        for (Attempt a : attempts) b = Math.max(b, a.pct());
        return b;
    }

    int distinctDays() {
        Set<LocalDate> d = new HashSet<>();
        for (Attempt a : attempts) d.add(a.date);
        return d.size();
    }

    private boolean improved() {
        Map<String, Double> lowest = new LinkedHashMap<>();
        for (Attempt a : attempts) {
            String key = a.subject.toLowerCase() + "|" + a.topic.toLowerCase();
            Double low = lowest.get(key);
            if (low != null && a.pct() > low) return true;
            lowest.put(key, low == null ? a.pct() : Math.min(low, a.pct()));
        }
        return false;
    }

    private double expertProgress() {
        Map<String, double[]> bySubject = new LinkedHashMap<>(); // {count, sum}
        for (Attempt a : attempts) {
            double[] v = bySubject.computeIfAbsent(a.subject.toLowerCase(), k -> new double[2]);
            v[0]++;
            v[1] += a.pct();
        }
        double best = 0;
        for (double[] v : bySubject.values()) {
            double p = Math.min(1, v[0] / EXPERT_TESTS) * 0.5 + Math.min(1, (v[1] / v[0]) / EXPERT_AVG) * 0.5;
            best = Math.max(best, p);
        }
        return best;
    }

    /** 0.0 - 1.0; a badge is earned when this reaches 1.0. */
    double progress(Badge b) {
        double best = bestPct();
        switch (b.id) {
            case "first":   return Math.min(1, attempts.size());
            case "pass":    return Math.min(1, best / PASS_PCT);
            case "good":    return Math.min(1, best / GOOD_PCT);
            case "master":  return Math.min(1, best / MASTER_PCT);
            case "perfect": return Math.min(1, best / PERFECT_PCT);
            case "streak":  return Math.min(1, distinctDays() / (double) STREAK_DAYS);
            case "improve": return improved() ? 1 : 0;
            case "expert":  return expertProgress();
            default:        return 0;
        }
    }

    String progressText(Badge b) {
        switch (b.id) {
            case "first":   return attempts.size() + " / 1 tests";
            case "pass": case "good": case "master": case "perfect":
                int target = b.id.equals("pass") ? PASS_PCT : b.id.equals("good") ? GOOD_PCT
                        : b.id.equals("master") ? MASTER_PCT : PERFECT_PCT;
                return "Best score " + Math.round(bestPct()) + "% / " + target + "%";
            case "streak":  return distinctDays() + " / " + STREAK_DAYS + " days";
            case "improve": return "Retake a topic and beat your score";
            default:        return "Keep going - " + EXPERT_TESTS + " tests, " + EXPERT_AVG + "%+ average";
        }
    }

    /** The unearned badge you are closest to, or null if everything is earned. */
    Badge nextBadge() {
        Badge best = null;
        double bp = -1;
        for (Badge b : BADGES) {
            if (earned.containsKey(b.id)) continue;
            double p = progress(b);
            if (p > bp) {
                bp = p;
                best = b;
            }
        }
        return best;
    }

    String recentSummary(int n) {
        if (attempts.isEmpty()) return "No tests yet - try Learn & Practice";
        StringBuilder sb = new StringBuilder();
        for (int i = attempts.size() - 1, k = 0; i >= 0 && k < n; i--, k++) {
            Attempt a = attempts.get(i);
            if (k > 0) sb.append("  |  ");
            sb.append(clip(a.topic, 12)).append(' ').append(Math.round(a.pct())).append('%');
        }
        return sb.toString();
    }

    static String clip(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n - 1) + ".";
    }

    private static String tidy(String s) {
        return s.replace("\t", " ").replace("\n", " ").replace("\r", " ").trim();
    }
}

/**
 * Small AI helper (no extra libraries - uses Java's built-in HttpClient).
 * It talks to Google Gemini, which has a FREE tier (no credit card needed).
 * Get a free key at https://aistudio.google.com/apikey
 * The API key is NEVER written in the source code. It is read from:
 *   1) the environment variable GEMINI_API_KEY, or
 *   2) a file called .study_tracker_key in your home folder.
 */
class AiClient {

    static class AiException extends Exception {
        AiException(String message) {
            super(message);
        }
    }

    // Models are tried in order. If one is not available for your key (404) or is busy (503),
    // the next one is tried. You can force one model by setting the environment variable GEMINI_MODEL.
    static final String[] MODELS = {"gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash", "gemini-2.5-flash-lite"};
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).build();

    static final String NO_KEY_HELP = "The AI is not set up. EITHER install Ollama (offline, free) and run: ollama pull llama3.2:3b "
            + "OR get a free key at https://aistudio.google.com/apikey and save it in a file named .study_tracker_key "
            + "in your home folder (or set GEMINI_API_KEY). Then restart the app.";

    static String apiKey() {
        String k = System.getenv("GEMINI_API_KEY");
        if (k == null || k.isBlank()) {
            try {
                Path p = Paths.get(System.getProperty("user.home"), ".study_tracker_key");
                if (Files.exists(p)) k = Files.readString(p, StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                // treated as "no key"
            }
        }
        return (k == null || k.isBlank()) ? null : k.trim();
    }

    static boolean available() {
        return apiKey() != null || ollamaUp();
    }

    // ---------------- Offline AI (Ollama, runs on your own PC) ----------------
    private static final String OLLAMA = "http://localhost:11434";

    static String ollamaModel() {
        String m = System.getenv("OLLAMA_MODEL");
        return (m == null || m.isBlank()) ? "llama3.2:3b" : m.trim();
    }

    /** True if the Ollama program is running on this computer. */
    static boolean ollamaUp() {
        try {
            HttpRequest r = HttpRequest.newBuilder(URI.create(OLLAMA + "/api/tags"))
                    .timeout(Duration.ofMillis(800)).GET().build();
            return HTTP.send(r, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static String askOllama(String system, List<String[]> msgs, int maxTokens) throws AiException {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"model\":\"").append(esc(ollamaModel())).append("\",\"stream\":false,")
                .append("\"options\":{\"num_predict\":").append(Math.min(maxTokens, 2000)).append("},")
                .append("\"messages\":[{\"role\":\"system\",\"content\":\"").append(esc(system)).append("\"}");
        for (String[] m : msgs) {
            sb.append(",{\"role\":\"").append(m[0].equals("assistant") ? "assistant" : "user")
                    .append("\",\"content\":\"").append(esc(m[1])).append("\"}");
        }
        sb.append("]}");

        HttpRequest req = HttpRequest.newBuilder(URI.create(OLLAMA + "/api/chat"))
                .timeout(Duration.ofMinutes(10))   // CPU-only PCs can be slow
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(sb.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res;
        try {
            res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new AiException("The offline AI took too long. Try a shorter question or a smaller model.");
        } catch (IOException e) {
            throw new AiException("The offline AI (Ollama) is not running. Start the Ollama app and try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException("The request was cancelled.");
        }
        if (res.statusCode() == 404)
            throw new AiException("Offline model '" + ollamaModel() + "' is not downloaded. Open Command Prompt and run: ollama pull " + ollamaModel());
        if (res.statusCode() != 200)
            throw new AiException("The offline AI failed (HTTP " + res.statusCode() + ").");
        String text = textOf(res.body(), "content");
        if (text.isEmpty()) throw new AiException("The offline AI sent an empty answer. Please try again.");
        return text;
    }

    /**
     * msgs = list of {"user"|"assistant", text}; must start with "user". Blocks - call from a SwingWorker.
     * Uses Gemini (online) when a key exists; falls back to Ollama (offline) if Gemini fails or there is no key.
     */
    static String ask(String system, List<String[]> msgs, int maxTokens) throws AiException {
        if (apiKey() == null) {
            if (ollamaUp()) return askOllama(system, msgs, maxTokens);
            throw new AiException(NO_KEY_HELP);
        }
        try {
            return askGemini(system, msgs, maxTokens);
        } catch (AiException e) {
            if (ollamaUp()) return askOllama(system, msgs, maxTokens);
            throw e;
        }
    }

    private static String askGemini(String system, List<String[]> msgs, int maxTokens) throws AiException {
        String key = apiKey();

        StringBuilder sb = new StringBuilder();
        sb.append("{\"systemInstruction\":{\"parts\":[{\"text\":\"").append(esc(system)).append("\"}]},\"contents\":[");
        for (int i = 0; i < msgs.size(); i++) {
            if (i > 0) sb.append(',');
            String role = msgs.get(i)[0].equals("assistant") ? "model" : "user";
            sb.append("{\"role\":\"").append(role).append("\",\"parts\":[{\"text\":\"")
                    .append(esc(msgs.get(i)[1])).append("\"}]}");
        }
        // extra room because some Gemini models use part of the limit for "thinking"
        sb.append("],\"generationConfig\":{\"maxOutputTokens\":").append(Math.max(2048, maxTokens * 2)).append("}}");

        String forced = System.getenv("GEMINI_MODEL");
        String[] models = (forced != null && !forced.isBlank()) ? new String[]{forced.trim()} : MODELS;

        AiException last = null;
        for (String model : models) {
            try {
                return callModel(model, key, sb.toString());
            } catch (ModelUnavailable e) {
                last = new AiException(e.getMessage());   // try the next model
            }
        }
        throw last != null ? last : new AiException("The AI request failed.");
    }

    /** Internal: this model can't be used right now, so ask() moves on to the next one. */
    private static class ModelUnavailable extends AiException {
        ModelUnavailable(String m) {
            super(m);
        }
    }

    private static String callModel(String model, String key, String body) throws AiException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + model + ":generateContent"))
                .timeout(Duration.ofSeconds(90))
                .header("content-type", "application/json")
                .header("x-goog-api-key", key)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> res;
        try {
            res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new AiException("The AI took too long to answer. Please try again.");
        } catch (IOException e) {
            throw new AiException("Network problem - check your internet connection and try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException("The request was cancelled.");
        }

        int code = res.statusCode();
        if (code == 200) {
            String text = textOf(res.body(), "text");
            if (text.isEmpty()) throw new AiException("The AI sent an empty answer. Please try again.");
            return text;
        }
        if (code == 400 && res.body().contains("API key")) throw new AiException("The API key was rejected. Please check it.");
        if (code == 401 || code == 403) throw new AiException("The API key was rejected. Please check it.");
        if (code == 404) throw new ModelUnavailable("The AI model '" + model + "' is not available for your key.");
        if (code == 429) throw new AiException("Too many requests right now (free limit reached). Wait a minute and try again.");
        if (code == 503 || code >= 500) throw new ModelUnavailable("The AI service is busy. Please try again shortly.");
        throw new AiException("The AI request failed (HTTP " + code + ").");
    }

    /** Escapes text so it can sit inside a JSON string. */
    static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"':  b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.toString();
    }

    /** Pulls the text out of the response JSON (every "text":"..." value). */
    static String textOf(String json, String key) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"").matcher(json);
        while (m.find(i)) {
            i = m.end();
            while (i < json.length()) {
                char c = json.charAt(i++);
                if (c == '"') break;
                if (c == '\\' && i < json.length()) {
                    char n = json.charAt(i++);
                    switch (n) {
                        case 'n': out.append('\n'); break;
                        case 't': out.append('\t'); break;
                        case 'r': break;
                        case 'u':
                            if (i + 4 <= json.length()) {
                                out.append((char) Integer.parseInt(json.substring(i, i + 4), 16));
                                i += 4;
                            }
                            break;
                        default: out.append(n);
                    }
                } else {
                    out.append(c);
                }
            }
        }
        return out.toString().trim();
    }
}

/** Makes, checks and (when the AI is offline) supplies multiple-choice questions. */
class QuestionBank {

    static class Q {
        String text, why;
        String[] opt = new String[4];
        int answer = -1;   // 0-3
    }

    private static final Pattern START = Pattern.compile("(?i)^Q\\d*\\s*[:.]\\s*(.*)$");
    private static final Pattern OPTION = Pattern.compile("^([A-D])[).]\\s*(.+)$");
    private static final Pattern ANSWER = Pattern.compile("(?i)^ANSWER\\W*([A-D])");

    /** Asks the AI for n questions; only valid ones are returned. */
    static List<Q> generate(String subject, String topic, String level, int n) throws AiClient.AiException {
        String prompt = "Create exactly " + n + " multiple-choice questions for a college student.\n"
                + "Subject: " + subject + "\nTopic: " + topic + "\nDifficulty: " + level + "\n\n"
                + "Use EXACTLY this plain-text format for every question and write nothing else:\n"
                + "Q: <question>\nA) <option>\nB) <option>\nC) <option>\nD) <option>\n"
                + "ANSWER: <A, B, C or D>\nWHY: <one-sentence explanation>\n\n"
                + "Leave one blank line between questions. Exactly one option must be correct.";
        List<String[]> msgs = new ArrayList<>();
        msgs.add(new String[]{"user", prompt});
        String raw = AiClient.ask("You write accurate exam questions. Follow the requested format strictly.", msgs, 4000);
        List<Q> qs = parse(raw);
        if (qs.isEmpty()) throw new AiClient.AiException("The AI answer could not be read as valid questions.");
        return qs.size() > n ? new ArrayList<>(qs.subList(0, n)) : qs;
    }

    /** Reads the text format and keeps only well-formed questions. */
    static List<Q> parse(String raw) {
        List<Q> out = new ArrayList<>();
        Q cur = null;
        for (String line : raw.split("\\r?\\n")) {
            String s = line.trim().replaceAll("^[*#\\s]+", "");
            Matcher m;
            if ((m = START.matcher(s)).matches()) {
                finish(out, cur);
                cur = new Q();
                cur.text = m.group(1).trim();
            } else if (cur == null) {
                continue;
            } else if ((m = OPTION.matcher(s)).matches()) {
                cur.opt["ABCD".indexOf(m.group(1))] = m.group(2).trim();
            } else if ((m = ANSWER.matcher(s)).find()) {
                cur.answer = "ABCD".indexOf(m.group(1).toUpperCase());
            } else if (s.toUpperCase().startsWith("WHY:")) {
                cur.why = s.substring(4).replace("*", "").trim();
            }
        }
        finish(out, cur);
        return out;
    }

    private static void finish(List<Q> out, Q q) {
        if (q == null || q.text == null || q.text.isEmpty() || q.answer < 0 || q.answer > 3) return;
        Set<String> seen = new HashSet<>();
        boolean keepOrder = false;
        for (String o : q.opt) {
            if (o == null || o.isEmpty() || !seen.add(o.toLowerCase())) return;
            String l = o.toLowerCase();
            if (l.contains("above") || l.contains("none of") || l.contains("both")) keepOrder = true;
        }
        if (q.why == null || q.why.isEmpty()) q.why = "Review your notes on this topic.";
        if (!keepOrder) {                       // mix the answer positions
            String right = q.opt[q.answer];
            List<String> l = new ArrayList<>(Arrays.asList(q.opt));
            Collections.shuffle(l);
            for (int i = 0; i < 4; i++) q.opt[i] = l.get(i);
            q.answer = l.indexOf(right);
        }
        out.add(q);
    }

    // ---------------- offline fallback ----------------
    private static final Map<String, List<Q>> BANK = new LinkedHashMap<>();

    private static Q q(String t, String a, String b, String c, String d, int ans, String why) {
        Q x = new Q();
        x.text = t;
        x.opt = new String[]{a, b, c, d};
        x.answer = ans;
        x.why = why;
        return x;
    }

    private static void add(String key, Q... qs) {
        BANK.put(key, new ArrayList<>(Arrays.asList(qs)));
    }

    static {
        add("program",
                q("Which keyword is used to inherit a class in Java?", "extends", "implements", "inherits", "super", 0, "A class uses 'extends' to inherit from another class."),
                q("What is the size of an int in Java?", "8 bits", "16 bits", "32 bits", "64 bits", 2, "In Java an int is always 32 bits."),
                q("Which loop always runs its body at least once?", "for", "while", "do-while", "for-each", 2, "do-while checks its condition after the body."),
                q("What does JVM stand for?", "Java Variable Machine", "Java Virtual Machine", "Joint Virtual Method", "Java Verified Module", 1, "The JVM runs compiled Java bytecode."),
                q("Which collection does not allow duplicate elements?", "ArrayList", "LinkedList", "HashSet", "Vector", 2, "A Set stores unique elements only."));
        add("math",
                q("What is the derivative of x^2?", "2x", "x", "x^2", "2", 0, "Power rule: d/dx x^n = n x^(n-1)."),
                q("What is the integral of 1/x dx?", "ln|x| + C", "1/x^2 + C", "x + C", "e^x + C", 0, "The antiderivative of 1/x is ln|x|."),
                q("What is the determinant of the 2x2 identity matrix?", "0", "1", "2", "-1", 1, "det = 1*1 - 0*0 = 1."),
                q("What is the value of sin 90 degrees?", "0", "1", "-1", "1/2", 1, "sin 90 degrees equals 1."));
        add("physic",
                q("What is the SI unit of force?", "Joule", "Newton", "Watt", "Pascal", 1, "Force is measured in newtons (N)."),
                q("Newton's second law is written as:", "F = ma", "F = mv", "F = m/a", "F = a/m", 0, "Force equals mass times acceleration."),
                q("The speed of light is approximately:", "3 x 10^8 m/s", "3 x 10^6 m/s", "3 x 10^5 m/s", "3 x 10^10 m/s", 0, "c is about 3 x 10^8 m/s in vacuum."),
                q("Acceleration due to gravity on Earth is about:", "9.8 m/s^2", "1.6 m/s^2", "3.7 m/s^2", "24.8 m/s^2", 0, "g is approximately 9.8 m/s^2."));
        add("chem",
                q("What is the atomic number of carbon?", "4", "6", "8", "12", 1, "Carbon has 6 protons."),
                q("What is the pH of a neutral solution at 25 C?", "0", "7", "14", "1", 1, "Pure water has pH 7."),
                q("Which gas is most abundant in Earth's atmosphere?", "Oxygen", "Nitrogen", "Carbon dioxide", "Argon", 1, "Air is about 78% nitrogen."));
        add("english",
                q("Choose the correct word: 'He ___ to college every day.'", "go", "goes", "going", "gone", 1, "Third person singular takes 'goes'."),
                q("A synonym of 'rapid' is:", "slow", "quick", "weak", "late", 1, "Rapid means fast or quick."),
                q("What is the plural of 'child'?", "childs", "childes", "children", "childrens", 2, "'Children' is an irregular plural."));
    }

    /** General questions for the subject (topic and difficulty are ignored offline). */
    static List<Q> fallback(String subject, int n) {
        String s = subject.toLowerCase();
        for (Map.Entry<String, List<Q>> e : BANK.entrySet()) {
            if (s.contains(e.getKey())) {
                List<Q> copy = new ArrayList<>();
                for (Q x : e.getValue()) {           // copy so shuffling never changes the bank
                    Q c = q(x.text, x.opt[0], x.opt[1], x.opt[2], x.opt[3], x.answer, x.why);
                    copy.add(c);
                }
                Collections.shuffle(copy);
                return new ArrayList<>(copy.subList(0, Math.min(n, copy.size())));
            }
        }
        return new ArrayList<>();
    }
}

/** AI Tutor page: a simple chat that remembers the last few messages. */
class ChatPage extends JPanel {

    private static final String SYSTEM = "You are a friendly study tutor inside a Study Tracker app for college students. "
            + "Explain step by step in simple, beginner-friendly language and include a small example. "
            + "Keep answers under about 250 words unless the student asks for more. "
            + "When asked for practice questions, put the answers at the end. If you are unsure, say so honestly.";

    private final JEditorPane view = new JEditorPane("text/html", "");
    private final JTextField input = new JTextField();
    private final JProgressBar busyBar = new JProgressBar();
    private final JLabel status = new JLabel(" ");
    private final StudyTracker.RoundButton sendBtn = new StudyTracker.RoundButton("Send", StudyTracker.PURPLE);
    private final List<String[]> history = new ArrayList<>();
    private final StringBuilder html = new StringBuilder();
    private boolean busy = false;

    ChatPage() {
        setOpaque(false);
        setLayout(new BorderLayout());

        StudyTracker.Card card = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(16, 20, 22, 26));

        // top: title + quick buttons
        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        JLabel title = new JLabel("Ask your AI Tutor");
        title.setFont(new Font(StudyTracker.FONT, Font.BOLD, 17));
        title.setForeground(StudyTracker.TEXT);
        top.add(title, BorderLayout.NORTH);
        JPanel quick = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        quick.setOpaque(false);
        quick.add(chip("Explain", "Explain simply with an example: ", StudyTracker.PURPLE));
        quick.add(chip("Summary", "Summarise in 5 short points: ", StudyTracker.BLUE));
        quick.add(chip("Definitions", "Give clear definitions of the key terms in: ", StudyTracker.TEAL));
        quick.add(chip("Key points", "List the important points to remember about: ", StudyTracker.GREEN));
        quick.add(chip("Quiz me", "Give 5 practice questions (answers at the end) on: ", StudyTracker.PINK));
        StudyTracker.RoundButton fresh = new StudyTracker.RoundButton("New chat", StudyTracker.ORANGE);
        sizeChip(fresh);
        fresh.addActionListener(e -> newChat());
        quick.add(fresh);
        top.add(quick, BorderLayout.CENTER);
        card.add(top, BorderLayout.NORTH);

        // middle: conversation
        view.setEditable(false);
        view.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        view.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 14));
        view.setBorder(new EmptyBorder(8, 10, 8, 10));
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(new LineBorder(new Color(0xECEFF5)));
        card.add(sp, BorderLayout.CENTER);

        // bottom: input row
        JPanel bottom = new JPanel(new BorderLayout(0, 6));
        bottom.setOpaque(false);
        busyBar.setIndeterminate(true);
        busyBar.setVisible(false);
        busyBar.setPreferredSize(new Dimension(100, 6));
        busyBar.setBorderPainted(false);
        busyBar.setForeground(StudyTracker.PURPLE);
        status.setFont(new Font(StudyTracker.FONT, Font.BOLD, 12));
        status.setForeground(StudyTracker.MUTED);
        JPanel hint = new JPanel(new BorderLayout());
        hint.setOpaque(false);
        hint.add(status, BorderLayout.WEST);
        hint.add(busyBar, BorderLayout.SOUTH);
        bottom.add(hint, BorderLayout.NORTH);

        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        input.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 14));
        input.setPreferredSize(new Dimension(100, 38));
        input.setBorder(new javax.swing.border.CompoundBorder(
                new LineBorder(new Color(0xDFE4EA), 1, true), new EmptyBorder(4, 8, 4, 8)));
        input.addActionListener(e -> send(input.getText()));
        sendBtn.setPreferredSize(new Dimension(90, 38));
        sendBtn.addActionListener(e -> send(input.getText()));
        row.add(input, BorderLayout.CENTER);
        row.add(sendBtn, BorderLayout.EAST);
        bottom.add(row, BorderLayout.CENTER);
        card.add(bottom, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);
        newChat();
    }

    private StudyTracker.RoundButton chip(String label, String prefix, Color c) {
        StudyTracker.RoundButton b = new StudyTracker.RoundButton(label, c);
        sizeChip(b);
        b.addActionListener(e -> {
            String t = input.getText().trim();
            if (t.isEmpty()) {
                input.setText(prefix);
                input.requestFocusInWindow();
            } else {
                send(prefix + t);
            }
        });
        return b;
    }

    private void sizeChip(StudyTracker.RoundButton b) {
        b.setPreferredSize(new Dimension(112, 32));
        b.setMargin(new Insets(0, 4, 0, 4));
        b.setFont(new Font(StudyTracker.FONT, Font.BOLD, 12));
    }

    private void newChat() {
        if (busy) return;
        history.clear();
        html.setLength(0);
        append("Tutor", "Hi! Ask me any doubt from any subject. Type a topic and tap a button above, "
                + "or just write your question.\n"
                + (AiClient.available() ? "" : "\n(AI is not set up yet. " + AiClient.NO_KEY_HELP + ")"));
    }

    /** Sends a question (also used by other pages). */
    void send(String text) {
        text = text == null ? "" : text.trim();
        if (busy || text.isEmpty()) return;
        append("You", text);
        input.setText("");
        if (!AiClient.available()) {
            append("Tutor", AiClient.NO_KEY_HELP);
            return;
        }
        history.add(new String[]{"user", text});
        setBusy(true);
        final List<String[]> snapshot = new ArrayList<>(history);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return AiClient.ask(SYSTEM, snapshot, 1200);
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    String answer = get();
                    history.add(new String[]{"assistant", answer});
                    while (history.size() > 12) {       // keep the last 6 exchanges
                        history.remove(0);
                        history.remove(0);
                    }
                    append("Tutor", answer);
                } catch (Exception ex) {
                    history.remove(history.size() - 1);   // so the chat can continue cleanly
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    append("Tutor", "Sorry - " + (c.getMessage() != null ? c.getMessage() : "something went wrong."));
                }
            }
        }.execute();
    }

    private void setBusy(boolean b) {
        busy = b;
        busyBar.setVisible(b);
        status.setText(b ? "Tutor is thinking..." : " ");
        sendBtn.setEnabled(!b);
        input.setEnabled(!b);
        if (!b) input.requestFocusInWindow();
    }

    private void append(String who, String text) {
        String body = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>")
                .replaceAll("`([^`]+)`", "<code>$1</code>")
                .replaceAll("(?m)^\\s*[-*]\\s+", "&bull; ")
                .replace("\n", "<br>");
        String color = who.equals("You") ? "#6C5CE7" : "#00B8B0";
        html.append("<p style='margin-top:6px;margin-bottom:6px'><b><font color='").append(color).append("'>")
                .append(who).append("</font></b><br>").append(body).append("</p>");
        view.setText("<html><body style='font-family:SansSerif;font-size:14px'>" + html + "</body></html>");
        view.setCaretPosition(view.getDocument().getLength());
    }
}

/** Learn & Practice: pick topic -> study notes -> timed/untimed test -> score, review, badges. */
class PracticePage extends JPanel {

    private static final String FONT = StudyTracker.FONT;
    private final StudyTracker app;
    private final LearningStore store;
    private final CardLayout cl = new CardLayout();
    private boolean updating = false;
    private boolean isTestScreenShowing = false;

    // ----- setup screen -----
    private final DefaultComboBoxModel<String> subjectModel = new DefaultComboBoxModel<>();
    private final DefaultComboBoxModel<String> topicModel = new DefaultComboBoxModel<>();
    private final JComboBox<String> subjectBox = new JComboBox<>(subjectModel);
    private final JComboBox<String> topicBox = new JComboBox<>(topicModel);
    private final JComboBox<String> levelBox = new JComboBox<>(new String[]{"Beginner", "Intermediate", "Advanced"});
    private final JSpinner countSpinner = new JSpinner(new SpinnerNumberModel(5, 3, 20, 1));
    private final JCheckBox timedBox = new JCheckBox("Timed test");
    private final JSpinner minutesSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 120, 1));
    private final JTextArea notes = new JTextArea();
    private final JLabel setupStatus = new JLabel(" ");
    private final JProgressBar setupBusy = new JProgressBar();
    private final StudyTracker.RoundButton startBtn = new StudyTracker.RoundButton("Start Practice Test", StudyTracker.GREEN);
    private final StudyTracker.RoundButton notesBtn = new StudyTracker.RoundButton("Generate Notes (AI)", StudyTracker.PURPLE);

    // ----- test screen -----
    private List<QuestionBank.Q> qs = new ArrayList<>();
    private int[] chosen = new int[0];
    private int cur, secondsLeft;
    private boolean timed;
    private long startMs;
    private String tSubject = "", tTopic = "", tLevel = "";
    private final JLabel qHeader = new JLabel();
    private final JLabel timerLabel = new JLabel();
    private final JProgressBar qProgress = new JProgressBar(0, 1);
    private final JTextArea qText = new JTextArea();
    private final JRadioButton[] opts = new JRadioButton[4];
    private final ButtonGroup group = new ButtonGroup();
    private final StudyTracker.RoundButton prevBtn = new StudyTracker.RoundButton("Previous", StudyTracker.BLUE);
    private final StudyTracker.RoundButton nextBtn = new StudyTracker.RoundButton("Next", StudyTracker.PURPLE);
    private final javax.swing.Timer clock = new javax.swing.Timer(1000, e -> tick());

    // ----- result screen -----
    private final JLabel scoreLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel pctLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel detailLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel badgeLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JEditorPane review = new JEditorPane("text/html", "");
    private final JCheckBox onlyWrong = new JCheckBox("Show only incorrect answers");

    PracticePage(StudyTracker app, LearningStore store) {
        this.app = app;
        this.store = store;
        setOpaque(false);
        setLayout(cl);
        add(buildSetup(), "setup");
        add(buildTest(), "test");
        add(buildResult(), "result");
        refreshChoices();
    }

    /** True while a test is open (used to warn before logout). */
    boolean testInProgress() {
        return !qs.isEmpty() && isTestScreenShowing;
    }

    /** Stops the test countdown (used on logout). */
    void stopClock() {
        clock.stop();
    }

    // =================================================================
    //  Setup screen
    // =================================================================
    private JPanel buildSetup() {
        JPanel page = new JPanel(new BorderLayout(18, 0));
        page.setOpaque(false);

        StudyTracker.Card form = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        form.setLayout(new GridBagLayout());
        form.setBorder(new EmptyBorder(18, 22, 26, 28));
        form.setPreferredSize(new Dimension(340, 0));
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.weightx = 1;
        int row = 0;
        g.gridy = row++;
        g.insets = new Insets(0, 0, 6, 0);
        form.add(title("1. Choose subject and topic"), g);

        subjectBox.setEditable(true);
        topicBox.setEditable(true);
        style(subjectBox);
        style(topicBox);
        style(levelBox);
        style(countSpinner);
        row = field(form, g, row, "Subject", subjectBox);
        row = field(form, g, row, "Topic / lesson", topicBox);
        row = field(form, g, row, "Difficulty", levelBox);
        row = field(form, g, row, "Number of questions", countSpinner);

        JPanel timer = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        timer.setOpaque(false);
        timedBox.setOpaque(false);
        timedBox.setFont(new Font(FONT, Font.BOLD, 13));
        style(minutesSpinner);
        minutesSpinner.setPreferredSize(new Dimension(70, 36));
        minutesSpinner.setEnabled(false);
        JLabel min = new JLabel("minutes");
        min.setFont(new Font(FONT, Font.PLAIN, 13));
        min.setForeground(StudyTracker.MUTED);
        timedBox.addActionListener(e -> minutesSpinner.setEnabled(timedBox.isSelected()));
        timer.add(timedBox);
        timer.add(minutesSpinner);
        timer.add(min);
        row = field(form, g, row, "Timer (optional)", timer);

        startBtn.setPreferredSize(new Dimension(100, 44));
        startBtn.addActionListener(e -> startTest());
        g.gridy = row++;
        g.insets = new Insets(16, 0, 4, 0);
        form.add(startBtn, g);

        setupStatus.setFont(new Font(FONT, Font.BOLD, 12));
        g.gridy = row++;
        g.insets = new Insets(2, 0, 2, 0);
        form.add(setupStatus, g);
        setupBusy.setIndeterminate(true);
        setupBusy.setVisible(false);
        setupBusy.setBorderPainted(false);
        setupBusy.setForeground(StudyTracker.PURPLE);
        setupBusy.setPreferredSize(new Dimension(100, 6));
        g.gridy = row++;
        form.add(setupBusy, g);

        g.gridy = row;
        g.weighty = 1;
        g.fill = GridBagConstraints.BOTH;
        JPanel filler = new JPanel();
        filler.setOpaque(false);
        form.add(filler, g);

        // right side: study notes
        StudyTracker.Card side = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        side.setLayout(new BorderLayout(0, 10));
        side.setBorder(new EmptyBorder(16, 20, 22, 26));
        JPanel head = new JPanel(new BorderLayout(10, 0));
        head.setOpaque(false);
        head.add(title("2. Study the topic"), BorderLayout.WEST);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        notesBtn.setPreferredSize(new Dimension(170, 34));
        notesBtn.addActionListener(e -> generateNotes());
        StudyTracker.RoundButton ask = new StudyTracker.RoundButton("Ask AI Tutor", StudyTracker.BLUE);
        ask.setPreferredSize(new Dimension(130, 34));
        ask.addActionListener(e -> askTutor());
        btns.add(notesBtn);
        btns.add(ask);
        head.add(btns, BorderLayout.EAST);
        side.add(head, BorderLayout.NORTH);

        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        notes.setFont(new Font(FONT, Font.PLAIN, 14));
        notes.setMargin(new Insets(10, 12, 10, 12));
        notes.setText("How it works:\n\n"
                + "1. Choose a subject and a topic on the left.\n"
                + "2. Study here: tap 'Generate Notes (AI)', or tap 'Ask AI Tutor' for a chat. "
                + "You can also type or paste your own notes in this box.\n"
                + "3. When you feel ready, press 'Start Practice Test'.\n\n"
                + "Every finished test updates your dashboard, progress and badges.");
        JScrollPane sp = new JScrollPane(notes);
        sp.setBorder(new LineBorder(new Color(0xECEFF5)));
        side.add(sp, BorderLayout.CENTER);

        page.add(form, BorderLayout.WEST);
        page.add(side, BorderLayout.CENTER);

        subjectBox.addActionListener(e -> {
            if (updating) return;
            topicBox.setSelectedItem("");
            refreshTopics();
        });
        return page;
    }

    private void generateNotes() {
        final String sub = subject(), top = topic();
        if (sub.isEmpty() || top.isEmpty()) {
            status("Choose a subject and a topic first.", StudyTracker.RED);
            return;
        }
        if (!AiClient.available()) {
            notes.setText(AiClient.NO_KEY_HELP + "\n\nYou can still type your own notes here and take the test.");
            return;
        }
        final String level = (String) levelBox.getSelectedItem();
        busy(true, "Writing notes...");
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                List<String[]> m = new ArrayList<>();
                m.add(new String[]{"user", "Write concise, beginner-friendly study notes on '" + top + "' (subject: " + sub
                        + ") for a " + level.toLowerCase() + " level college student: a short definition, key points, "
                        + "one worked example and 3 common mistakes. Under 300 words. Plain text only, no markdown symbols."});
                return AiClient.ask("You are a clear and friendly tutor.", m, 1200);
            }

            @Override
            protected void done() {
                busy(false, " ");
                try {
                    notes.setText(get());
                    notes.setCaretPosition(0);
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    status(c.getMessage() != null ? c.getMessage() : "Could not create notes.", StudyTracker.RED);
                }
            }
        }.execute();
    }

    private void askTutor() {
        String sub = subject(), top = topic();
        if (sub.isEmpty() || top.isEmpty()) {
            status("Choose a subject and a topic first.", StudyTracker.RED);
            return;
        }
        app.openChat("Teach me the topic '" + top + "' in " + sub + " for a "
                + String.valueOf(levelBox.getSelectedItem()).toLowerCase() + " student, with simple examples.");
    }

    private void startTest() {
        final String sub = subject(), top = topic();
        if (sub.isEmpty() || top.isEmpty()) {
            status("Choose a subject and a topic first.", StudyTracker.RED);
            return;
        }
        final int n = (Integer) countSpinner.getValue();
        final String level = (String) levelBox.getSelectedItem();
        busy(true, "Preparing your questions...");
        new SwingWorker<Object[], Void>() {
            @Override
            protected Object[] doInBackground() {
                List<QuestionBank.Q> list = null;
                String note = "";
                if (AiClient.available()) {
                    try {
                        list = QuestionBank.generate(sub, top, level, n);
                        if (list.size() < n) note = "Only " + list.size() + " valid questions were created.";
                    } catch (AiClient.AiException e) {
                        note = e.getMessage() + " Using the offline question bank.";
                    }
                } else {
                    note = "No API key set - using the offline question bank.";
                }
                if (list == null || list.isEmpty()) {
                    list = QuestionBank.fallback(sub, n);
                    if (!list.isEmpty()) note += " (general " + sub + " questions)";
                }
                return new Object[]{list, note};
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                busy(false, " ");
                try {
                    Object[] r = get();
                    List<QuestionBank.Q> list = (List<QuestionBank.Q>) r[0];
                    String note = (String) r[1];
                    if (list.isEmpty()) {
                        JOptionPane.showMessageDialog(PracticePage.this,
                                "No questions are available for this subject while the AI is offline.\n"
                                        + (note.isEmpty() ? "" : note + "\n")
                                        + "Set up the AI (Ollama or a free Gemini key) to practise any topic.",
                                "Cannot start test", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    status(note, StudyTracker.ORANGE);
                    begin(list, sub, top, level);
                } catch (Exception ex) {
                    status("Could not prepare the test. Please try again.", StudyTracker.RED);
                }
            }
        }.execute();
    }

    // =================================================================
    //  Test screen
    // =================================================================
    private JPanel buildTest() {
        JPanel page = new JPanel(new GridBagLayout());
        page.setOpaque(false);
        StudyTracker.Card card = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        card.setLayout(new BorderLayout(0, 12));
        card.setBorder(new EmptyBorder(20, 30, 28, 36));
        card.setPreferredSize(new Dimension(700, 520));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        qHeader.setFont(new Font(FONT, Font.BOLD, 15));
        qHeader.setForeground(StudyTracker.PURPLE);
        timerLabel.setFont(new Font(FONT, Font.BOLD, 15));
        timerLabel.setForeground(StudyTracker.BLUE);
        line.add(qHeader, BorderLayout.WEST);
        line.add(timerLabel, BorderLayout.EAST);
        top.add(line, BorderLayout.NORTH);
        qProgress.setPreferredSize(new Dimension(100, 8));
        qProgress.setBorderPainted(false);
        qProgress.setForeground(StudyTracker.PURPLE);
        qProgress.setBackground(new Color(0xE9ECF5));
        top.add(qProgress, BorderLayout.SOUTH);
        card.add(top, BorderLayout.NORTH);

        JPanel mid = new JPanel();
        mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        qText.setLineWrap(true);
        qText.setWrapStyleWord(true);
        qText.setEditable(false);
        qText.setOpaque(false);
        qText.setFont(new Font(FONT, Font.BOLD, 18));
        qText.setForeground(StudyTracker.TEXT);
        qText.setAlignmentX(Component.LEFT_ALIGNMENT);
        mid.add(qText);
        mid.add(Box.createVerticalStrut(14));
        for (int i = 0; i < 4; i++) {
            opts[i] = new JRadioButton();
            opts[i].setOpaque(false);
            opts[i].setFont(new Font(FONT, Font.PLAIN, 15));
            opts[i].setBorder(new EmptyBorder(8, 6, 8, 6));
            opts[i].setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            opts[i].setAlignmentX(Component.LEFT_ALIGNMENT);
            group.add(opts[i]);
            mid.add(opts[i]);
        }
        mid.add(Box.createVerticalGlue());
        card.add(mid, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btns.setOpaque(false);
        StudyTracker.RoundButton quit = new StudyTracker.RoundButton("Quit", StudyTracker.ORANGE);
        StudyTracker.RoundButton submit = new StudyTracker.RoundButton("Submit Test", StudyTracker.GREEN);
        for (StudyTracker.RoundButton b : new StudyTracker.RoundButton[]{quit, prevBtn, nextBtn, submit}) {
            b.setPreferredSize(new Dimension(b == submit ? 130 : 100, 42));
            btns.add(b);
        }
        card.add(btns, BorderLayout.SOUTH);

        prevBtn.addActionListener(e -> move(-1));
        nextBtn.addActionListener(e -> move(1));
        submit.addActionListener(e -> finishTest(false));
        quit.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, "Quit this test? Your answers will not be saved.",
                    "Quit test", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                clock.stop();
                isTestScreenShowing = false;
                cl.show(this, "setup");
            }
        });
        page.add(card);
        return page;
    }

    private void begin(List<QuestionBank.Q> list, String sub, String top, String level) {
        qs = list;
        chosen = new int[list.size()];
        Arrays.fill(chosen, -1);
        cur = 0;
        tSubject = sub;
        tTopic = top;
        tLevel = level;
        timed = timedBox.isSelected();
        secondsLeft = (Integer) minutesSpinner.getValue() * 60;
        startMs = System.currentTimeMillis();
        qProgress.setMaximum(list.size());
        updateTimerLabel();
        showQuestion();
        cl.show(this, "test");
        isTestScreenShowing = true;
        if (timed) clock.restart();
        else clock.stop();
    }

    private void showQuestion() {
        QuestionBank.Q q = qs.get(cur);
        qHeader.setText("Question " + (cur + 1) + " of " + qs.size() + "   -   " + tTopic);
        qProgress.setValue(cur + 1);
        qText.setText(q.text);
        group.clearSelection();
        for (int i = 0; i < 4; i++) {
            opts[i].setText("<html><body style='width:560px'>" + (char) ('A' + i) + ".  " + esc(q.opt[i]) + "</body></html>");
        }
        if (chosen[cur] >= 0) opts[chosen[cur]].setSelected(true);
        prevBtn.setEnabled(cur > 0);
        nextBtn.setEnabled(cur < qs.size() - 1);
    }

    private void saveChoice() {
        if (qs.isEmpty()) return;
        chosen[cur] = -1;
        for (int i = 0; i < 4; i++) if (opts[i].isSelected()) chosen[cur] = i;
    }

    private void move(int d) {
        saveChoice();
        cur = Math.max(0, Math.min(qs.size() - 1, cur + d));
        showQuestion();
    }

    private void tick() {
        secondsLeft--;
        updateTimerLabel();
        if (secondsLeft <= 0) {
            finishTest(true);
            JOptionPane.showMessageDialog(this, "Time is up - your test was submitted automatically.");
        }
    }

    private void updateTimerLabel() {
        if (!timed) {
            timerLabel.setText("Untimed");
            timerLabel.setForeground(StudyTracker.MUTED);
            return;
        }
        int s = Math.max(0, secondsLeft);
        timerLabel.setText(String.format("Time left %02d:%02d", s / 60, s % 60));
        timerLabel.setForeground(s <= 30 ? StudyTracker.RED : StudyTracker.BLUE);
    }

    private void finishTest(boolean auto) {
        saveChoice();
        if (!auto) {
            int blank = 0;
            for (int c : chosen) if (c < 0) blank++;
            if (blank > 0 && JOptionPane.showConfirmDialog(this, blank + " question(s) are unanswered. Submit anyway?",
                    "Submit test", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        }
        clock.stop();
        isTestScreenShowing = false;
        int correct = 0;
        StringBuilder ans = new StringBuilder();
        for (int i = 0; i < qs.size(); i++) {
            if (chosen[i] == qs.get(i).answer) correct++;
            ans.append(chosen[i] < 0 ? '-' : (char) ('A' + chosen[i]));
        }
        int secs = (int) ((System.currentTimeMillis() - startMs) / 1000);
        LearningStore.Attempt a = new LearningStore.Attempt(LocalDate.now(), tSubject, tTopic, tLevel,
                qs.size(), correct, secs, ans.toString());
        List<LearningStore.Badge> fresh = store.record(a);
        showResult(a, fresh);
        app.refreshLearning();
    }

    // =================================================================
    //  Result screen
    // =================================================================
    private JPanel buildResult() {
        StudyTracker.Card card = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(16, 24, 22, 30));

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        scoreLabel.setFont(new Font(FONT, Font.BOLD, 40));
        scoreLabel.setForeground(StudyTracker.PURPLE);
        pctLabel.setFont(new Font(FONT, Font.BOLD, 18));
        pctLabel.setForeground(StudyTracker.TEXT);
        detailLabel.setFont(new Font(FONT, Font.PLAIN, 13));
        detailLabel.setForeground(StudyTracker.MUTED);
        badgeLabel.setFont(new Font(FONT, Font.BOLD, 14));
        badgeLabel.setForeground(StudyTracker.ORANGE);
        for (JLabel l : new JLabel[]{scoreLabel, pctLabel, detailLabel, badgeLabel}) {
            l.setAlignmentX(Component.CENTER_ALIGNMENT);
            l.setMaximumSize(new Dimension(Integer.MAX_VALUE, l.getPreferredSize().height + 6));
            head.add(l);
        }
        card.add(head, BorderLayout.NORTH);

        review.setEditable(false);
        review.setBorder(new EmptyBorder(8, 10, 8, 10));
        JScrollPane sp = new JScrollPane(review);
        sp.setBorder(new LineBorder(new Color(0xECEFF5)));
        card.add(sp, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        bottom.setOpaque(false);
        onlyWrong.setOpaque(false);
        onlyWrong.setFont(new Font(FONT, Font.BOLD, 13));
        onlyWrong.addActionListener(e -> renderReview());
        StudyTracker.RoundButton retake = new StudyTracker.RoundButton("Retake Test", StudyTracker.GREEN);
        StudyTracker.RoundButton again = new StudyTracker.RoundButton("New Topic", StudyTracker.ORANGE);
        StudyTracker.RoundButton help = new StudyTracker.RoundButton("Explain Mistakes", StudyTracker.BLUE);
        retake.setPreferredSize(new Dimension(120, 40));
        again.setPreferredSize(new Dimension(120, 40));
        help.setPreferredSize(new Dimension(160, 40));
        retake.addActionListener(e -> {
            cl.show(this, "setup");
            startTest();
        });
        again.addActionListener(e -> cl.show(this, "setup"));
        help.addActionListener(e -> explainMistakes());
        bottom.add(onlyWrong);
        bottom.add(retake);
        bottom.add(again);
        bottom.add(help);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private void showResult(LearningStore.Attempt a, List<LearningStore.Badge> fresh) {
        double pct = a.pct();
        int wrong = 0, blank = 0;
        for (int i = 0; i < qs.size(); i++) {
            if (chosen[i] < 0) blank++;
            else if (chosen[i] != qs.get(i).answer) wrong++;
        }
        scoreLabel.setText(a.correct + " / " + a.total);
        pctLabel.setText(Math.round(pct) + "%  -  " + cheer(pct));
        detailLabel.setText("Correct: " + a.correct + "     Incorrect: " + wrong + "     Unanswered: " + blank
                + "     Time: " + a.seconds / 60 + "m " + a.seconds % 60 + "s");
        if (fresh.isEmpty()) {
            badgeLabel.setText(" ");
        } else {
            StringBuilder sb = new StringBuilder("New badge unlocked: ");
            for (int i = 0; i < fresh.size(); i++) sb.append(i > 0 ? ", " : "").append(fresh.get(i).name);
            badgeLabel.setText(sb.toString());
        }
        onlyWrong.setSelected(false);
        renderReview();
        cl.show(this, "result");
    }

    private static String cheer(double pct) {
        if (pct >= 90) return "Outstanding!";
        if (pct >= 80) return "Excellent work!";
        if (pct >= 60) return "Good job - keep going!";
        return "Good effort! Read the explanations and try again.";
    }

    private void renderReview() {
        StringBuilder h = new StringBuilder("<html><body style='font-family:SansSerif;font-size:13px'>");
        boolean any = false;
        for (int i = 0; i < qs.size(); i++) {
            QuestionBank.Q q = qs.get(i);
            boolean ok = chosen[i] == q.answer;
            if (onlyWrong.isSelected() && ok) continue;
            any = true;
            h.append("<p><b>Q").append(i + 1).append(". ").append(esc(q.text)).append("</b><br>");
            if (chosen[i] < 0) {
                h.append("Your answer: <font color='#EE5253'>not answered</font>");
            } else {
                h.append("Your answer: <font color='").append(ok ? "#10AC84" : "#EE5253").append("'>")
                        .append((char) ('A' + chosen[i])).append(") ").append(esc(q.opt[chosen[i]])).append("</font>");
            }
            if (!ok) {
                h.append("<br>Correct answer: <font color='#10AC84'><b>").append((char) ('A' + q.answer))
                        .append(") ").append(esc(q.opt[q.answer])).append("</b></font>");
            }
            h.append("<br><i>").append(esc(q.why)).append("</i></p>");
        }
        if (!any) h.append("<p><b>Perfect - nothing to review!</b></p>");
        review.setText(h.append("</body></html>").toString());
        review.setCaretPosition(0);
    }

    private void explainMistakes() {
        StringBuilder sb = new StringBuilder("I got these questions wrong in " + tTopic + " (" + tSubject
                + "). Please explain each one simply:\n");
        int n = 0;
        for (int i = 0; i < qs.size(); i++) {
            if (chosen[i] != qs.get(i).answer) {
                n++;
                sb.append(n).append(". ").append(qs.get(i).text)
                        .append(" (correct answer: ").append(qs.get(i).opt[qs.get(i).answer]).append(")\n");
            }
        }
        if (n == 0) {
            JOptionPane.showMessageDialog(this, "You got everything right - nothing to explain!");
            return;
        }
        app.openChat(sb.toString());
    }

    // =================================================================
    //  Choices (subjects / topics) and small helpers
    // =================================================================
    /** Called by the app whenever sessions or tests change. */
    void refreshChoices() {
        updating = true;
        Object keep = subjectBox.getEditor().getItem();
        Set<String> subs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        subs.addAll(Arrays.asList("Mathematics", "Physics", "Chemistry", "Programming", "English"));
        for (StudyTracker.Session s : app.sessionList()) subs.add(s.subject);
        for (LearningStore.Attempt a : store.attempts) subs.add(a.subject);
        subjectModel.removeAllElements();
        for (String s : subs) subjectModel.addElement(s);
        if (keep != null && !keep.toString().trim().isEmpty()) subjectBox.setSelectedItem(keep.toString());
        else subjectBox.setSelectedIndex(0);
        updating = false;
        refreshTopics();
    }

    private void refreshTopics() {
        updating = true;
        Object keep = topicBox.getEditor().getItem();
        String sub = subject();
        Set<String> tops = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (StudyTracker.Session s : app.sessionList()) {
            if (s.subject.equalsIgnoreCase(sub) && !s.topic.equals("Focus timer") && !s.topic.equals("General study")) {
                tops.add(s.topic);
            }
        }
        for (LearningStore.Attempt a : store.attempts) if (a.subject.equalsIgnoreCase(sub)) tops.add(a.topic);
        topicModel.removeAllElements();
        for (String t : tops) topicModel.addElement(t);
        topicBox.setSelectedItem(keep == null ? "" : keep.toString());
        updating = false;
    }

    private String subject() {
        Object o = subjectBox.getEditor().getItem();
        return o == null ? "" : o.toString().trim();
    }

    private String topic() {
        Object o = topicBox.getEditor().getItem();
        return o == null ? "" : o.toString().trim();
    }

    private void status(String msg, Color c) {
        setupStatus.setText("<html>" + esc(msg) + "</html>");
        setupStatus.setForeground(c);
    }

    private void busy(boolean b, String msg) {
        setupBusy.setVisible(b);
        startBtn.setEnabled(!b);
        notesBtn.setEnabled(!b);
        status(b ? msg : " ", StudyTracker.MUTED);
    }

    private JLabel title(String s) {
        JLabel l = new JLabel(s);
        l.setFont(new Font(FONT, Font.BOLD, 17));
        l.setForeground(StudyTracker.TEXT);
        return l;
    }

    private int field(JPanel p, GridBagConstraints g, int row, String label, JComponent comp) {
        JLabel l = new JLabel(label);
        l.setFont(new Font(FONT, Font.BOLD, 12));
        l.setForeground(StudyTracker.MUTED);
        g.gridy = row++;
        g.insets = new Insets(8, 0, 2, 0);
        p.add(l, g);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 2, 0);
        p.add(comp, g);
        return row;
    }

    private void style(JComponent c) {
        c.setFont(new Font(FONT, Font.PLAIN, 14));
        c.setPreferredSize(new Dimension(100, 36));
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

/** Badge wall: earned badges with dates, locked badges with requirements and progress bars. */
class AchievementsPage extends JPanel {

    private final LearningStore store;
    private final JPanel grid = new JPanel(new GridLayout(0, 2, 16, 16));
    private final JLabel summary = new JLabel(" ");
    private final JLabel nextLabel = new JLabel(" ");
    private final JProgressBar nextBar = new JProgressBar(0, 100);
    private float t = 1f;   // 0 -> 1 animation value (icons pop in, bars fill)
    private final javax.swing.Timer anim = new javax.swing.Timer(25, e -> {
        t = Math.min(1f, t + 0.07f);
        repaint();
        if (t >= 1f) ((javax.swing.Timer) e.getSource()).stop();
    });

    AchievementsPage(LearningStore store) {
        this.store = store;
        setOpaque(false);
        setLayout(new BorderLayout(0, 16));

        StudyTracker.Card head = new StudyTracker.Card(StudyTracker.PURPLE, StudyTracker.PINK);
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        head.setBorder(new EmptyBorder(12, 22, 20, 28));
        head.setPreferredSize(new Dimension(0, 100));
        summary.setFont(new Font(StudyTracker.FONT, Font.BOLD, 20));
        summary.setForeground(Color.WHITE);
        nextLabel.setFont(new Font(StudyTracker.FONT, Font.BOLD, 13));
        nextLabel.setForeground(new Color(255, 255, 255, 230));
        nextBar.setBorderPainted(false);
        nextBar.setForeground(Color.WHITE);
        nextBar.setBackground(StudyTracker.mix(StudyTracker.PURPLE, Color.BLACK, 0.15));
        nextBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 10));
        nextBar.setPreferredSize(new Dimension(100, 10));
        for (JComponent c : new JComponent[]{summary, nextLabel, nextBar}) c.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.add(summary);
        head.add(Box.createVerticalStrut(2));
        head.add(nextLabel);
        head.add(Box.createVerticalStrut(6));
        head.add(nextBar);
        add(head, BorderLayout.NORTH);

        grid.setOpaque(false);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(grid, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(wrap);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        add(sp, BorderLayout.CENTER);

        // replay the small animation each time the page is opened
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) startAnim();
        });
        refresh();
    }

    private void startAnim() {
        t = 0f;
        anim.restart();
    }

    void refresh() {
        grid.removeAll();
        for (LearningStore.Badge b : LearningStore.BADGES) grid.add(new Tile(b));
        summary.setText("Badges earned: " + store.earned.size() + " / " + LearningStore.BADGES.length);
        LearningStore.Badge nb = store.nextBadge();
        if (nb == null) {
            nextLabel.setText("Amazing! You have unlocked every badge.");
            nextBar.setValue(100);
        } else {
            nextLabel.setText("Next up: " + nb.name + "  -  " + store.progressText(nb));
            nextBar.setValue((int) Math.round(store.progress(nb) * 100));
        }
        grid.revalidate();
        grid.repaint();
        startAnim();
    }

    private static String fit(FontMetrics fm, String s, int max) {
        if (fm.stringWidth(s) <= max) return s;
        while (s.length() > 1 && fm.stringWidth(s + "...") > max) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    /** One badge card. */
    private class Tile extends StudyTracker.Card {
        private final LearningStore.Badge b;

        Tile(LearningStore.Badge b) {
            super(Color.WHITE, Color.WHITE);
            this.b = b;
            setPreferredSize(new Dimension(300, 104));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);                 // white rounded card with shadow
            Graphics2D g = (Graphics2D) g0.create();
            StudyTracker.smooth(g);
            boolean got = store.earned.containsKey(b.id);
            double p = Math.min(1, store.progress(b));
            int w = getWidth() - 6;

            // icon
            double d = 64 * (0.75 + 0.25 * t);
            double cx = 52, cy = 48;
            Ellipse2D circle = new Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d);
            if (got) {
                g.setPaint(new GradientPaint(0, (float) (cy - d / 2), b.color, 0, (float) (cy + d / 2),
                        StudyTracker.mix(b.color, Color.WHITE, 0.45)));
            } else {
                g.setColor(new Color(0xE4E8EF));
            }
            g.fill(circle);
            g.setFont(new Font(StudyTracker.FONT, Font.BOLD, 16));
            g.setColor(got ? Color.WHITE : StudyTracker.MUTED);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(b.icon, (int) (cx - fm.stringWidth(b.icon) / 2.0), (int) (cy + fm.getAscent() / 2.8));

            // texts
            int x = 100, max = w - x - 14;
            g.setFont(new Font(StudyTracker.FONT, Font.BOLD, 15));
            g.setColor(got ? StudyTracker.TEXT : StudyTracker.MUTED);
            g.drawString(fit(g.getFontMetrics(), b.name, max), x, 30);
            g.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 12));
            g.setColor(StudyTracker.MUTED);
            g.drawString(fit(g.getFontMetrics(), b.desc, max), x, 50);
            g.setFont(new Font(StudyTracker.FONT, Font.BOLD, 12));
            if (got) {
                g.setColor(StudyTracker.GREEN);
                g.drawString("Earned on " + store.earned.get(b.id), x, 72);
            } else {
                g.setColor(StudyTracker.BLUE);
                g.drawString("Locked - " + fit(g.getFontMetrics(), store.progressText(b), max - 60), x, 72);
                g.setColor(new Color(0xE9ECF5));
                g.fill(new RoundRectangle2D.Double(x, 80, max, 8, 8, 8));
                g.setColor(b.color);
                g.fill(new RoundRectangle2D.Double(x, 80, Math.max(0, max * p * t), 8, 8, 8));
            }
            g.dispose();
        }
    }
}

/** Subject-wise progress: study time, tests, best/average scores and what to practise next. */
class ProgressPage extends JPanel {

    private static class Row {
        String subject, topic;
        int minutes, tests, best = -1;
        double sum;

        int avg() {
            return tests == 0 ? -1 : (int) Math.round(sum / tests);
        }
    }

    private final StudyTracker app;
    private final LearningStore store;
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Subject", "Topic", "Study (min)", "Tests", "Best", "Average", "Status"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return (c >= 2 && c <= 5) ? Integer.class : String.class;
        }
    };
    private final JTable table = new JTable(model);
    private final JLabel summary = new JLabel(" ");
    private final JLabel advice = new JLabel(" ");

    ProgressPage(StudyTracker app, LearningStore store) {
        this.app = app;
        this.store = store;
        setOpaque(false);
        setLayout(new BorderLayout());

        StudyTracker.Card card = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(16, 20, 22, 26));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Subject-wise Progress");
        title.setFont(new Font(StudyTracker.FONT, Font.BOLD, 17));
        title.setForeground(StudyTracker.TEXT);
        summary.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 13));
        summary.setForeground(StudyTracker.MUTED);
        for (JComponent c : new JComponent[]{title, summary}) c.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(title);
        top.add(Box.createVerticalStrut(4));
        top.add(summary);
        card.add(top, BorderLayout.NORTH);

        table.setRowHeight(34);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0, 38));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, false, false, r, c);
                l.setOpaque(true);
                l.setBackground(StudyTracker.PURPLE);
                l.setForeground(Color.WHITE);
                l.setFont(new Font(StudyTracker.FONT, Font.BOLD, 13));
                l.setBorder(new EmptyBorder(0, 10, 0, 10));
                return l;
            }
        });
        DefaultTableCellRenderer plain = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, sel, false, r, c);
                l.setBorder(new EmptyBorder(0, 10, 0, 10));
                l.setFont(new Font(StudyTracker.FONT, c == 0 ? Font.BOLD : Font.PLAIN, 13));
                l.setForeground(c == 0 ? StudyTracker.subjectColor(String.valueOf(v)) : StudyTracker.TEXT);
                l.setBackground(sel ? new Color(0xE0DBFF) : (r % 2 == 0 ? Color.WHITE : new Color(0xF8F9FF)));
                return l;
            }
        };
        table.setDefaultRenderer(String.class, plain);
        table.setDefaultRenderer(Integer.class, plain);
        TableCellRenderer pct = new TableCellRenderer() {
            private final JProgressBar bar = new JProgressBar(0, 100);
            private final JLabel none = new JLabel("-", SwingConstants.CENTER);

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
                int n = (Integer) v;
                if (n < 0) {
                    none.setOpaque(true);
                    none.setBackground(r % 2 == 0 ? Color.WHITE : new Color(0xF8F9FF));
                    return none;
                }
                bar.setValue(n);
                bar.setStringPainted(true);
                bar.setString(n + "%");
                bar.setBorder(new EmptyBorder(8, 8, 8, 8));
                bar.setForeground(n >= 80 ? StudyTracker.GREEN : n >= 60 ? StudyTracker.BLUE : StudyTracker.ORANGE);
                return bar;
            }
        };
        table.getColumnModel().getColumn(4).setCellRenderer(pct);
        table.getColumnModel().getColumn(5).setCellRenderer(pct);
        int[] widths = {110, 190, 90, 60, 100, 100, 150};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);

        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(new LineBorder(new Color(0xECEFF5)));
        sp.getViewport().setBackground(Color.WHITE);
        card.add(sp, BorderLayout.CENTER);

        advice.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 13));
        advice.setForeground(StudyTracker.TEXT);
        advice.setBorder(new EmptyBorder(4, 0, 0, 0));
        card.add(advice, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);
        refresh();
    }

    void refresh() {
        Map<String, Row> rows = new TreeMap<>();
        for (StudyTracker.Session s : app.sessionList()) {
            Row r = row(rows, s.subject, s.topic);
            r.minutes += s.minutes;
        }
        for (LearningStore.Attempt a : store.attempts) {
            Row r = row(rows, a.subject, a.topic);
            r.tests++;
            r.sum += a.pct();
            r.best = Math.max(r.best, (int) Math.round(a.pct()));
        }

        model.setRowCount(0);
        int completed = 0;
        Map<String, double[]> bySubject = new TreeMap<>(String.CASE_INSENSITIVE_ORDER); // {minutes, sum, tests}
        List<Row> weak = new ArrayList<>(), untested = new ArrayList<>();
        for (Row r : rows.values()) {
            String status;
            if (r.tests == 0) {
                status = "Not tested yet";
                if (r.minutes > 0 && !r.topic.equals("(general)")) untested.add(r);
            } else if (r.avg() >= LearningStore.GOOD_PCT) {
                status = "Strong";
            } else if (r.avg() >= LearningStore.PASS_PCT) {
                status = "Good - keep going";
            } else {
                status = "Needs practice";
                weak.add(r);
            }
            if (r.tests > 0 && r.best >= LearningStore.PASS_PCT) completed++;
            model.addRow(new Object[]{r.subject, r.topic, r.minutes, r.tests, r.best, r.avg(), status});
            double[] v = bySubject.computeIfAbsent(r.subject, k -> new double[3]);
            v[0] += r.minutes;
            v[1] += r.sum;
            v[2] += r.tests;
        }

        StringBuilder sb = new StringBuilder("<html>Topics studied: <b>" + rows.size() + "</b>  |  Topics completed (best "
                + LearningStore.PASS_PCT + "%+): <b>" + completed + "</b>  |  Tests taken: <b>" + store.attempts.size() + "</b><br>");
        for (Map.Entry<String, double[]> e : bySubject.entrySet()) {
            double[] v = e.getValue();
            sb.append(e.getKey()).append(": ").append(String.format("%.1f h", v[0] / 60.0));
            sb.append(v[2] > 0 ? ", avg " + Math.round(v[1] / v[2]) + "%" : ", no tests");
            sb.append("&nbsp;&nbsp; ");
        }
        summary.setText(sb.append("</html>").toString());

        weak.sort((x, y) -> x.avg() - y.avg());
        StringBuilder tips = new StringBuilder("<html><b>Recommended next:</b> ");
        int shown = 0;
        for (Row r : weak) {
            if (shown++ < 3) tips.append("practise <b>").append(r.topic).append("</b> (").append(r.subject)
                    .append(", avg ").append(r.avg()).append("%); ");
        }
        for (Row r : untested) {
            if (shown++ < 3) tips.append("take a test on <b>").append(r.topic).append("</b> (").append(r.subject).append("); ");
        }
        if (shown == 0) tips.append("keep studying and try a test on a new topic - you are doing well!");
        advice.setText(tips.append("</html>").toString());
    }

    private Row row(Map<String, Row> rows, String subject, String topic) {
        String t = (topic.equals("Focus timer") || topic.equals("General study")) ? "(general)" : topic;
        String key = subject.toLowerCase() + "|" + t.toLowerCase();
        Row r = rows.get(key);
        if (r == null) {
            r = new Row();
            r.subject = subject;
            r.topic = t;
            rows.put(key, r);
        }
        return r;
    }
}


/**
 * Keeps the list of registered users and gives every user a private data folder.
 *
 * Files (all inside  ~/.study_tracker/ ):
 *   users.txt                    one line per user:  key \t displayName \t salt \t passwordHash
 *   user_<name>/                 that user's own study_tracker_data.txt and study_tracker_learning.txt
 *
 * Passwords are NEVER stored. Only a salted PBKDF2 hash is saved.
 */
/**
 * MySQL connection and schema setup for StudyTracker.
 * Configure MYSQL_USER and STUDYTRACKER_DB_PASSWORD environment variables.
 */
class Database {
    private static final String URL = "jdbc:mysql://localhost:3306/study_tracker?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
    private static final String USER = System.getenv().getOrDefault("MYSQL_USER", "root");
    private static final String PASSWORD = System.getenv().getOrDefault("STUDYTRACKER_DB_PASSWORD", "");

    static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    static void initialize() throws SQLException {
        try (Connection c = DriverManager.getConnection(
                "jdbc:mysql://localhost:3306/?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true",
                USER, PASSWORD);
             Statement s = c.createStatement()) {
            s.executeUpdate("CREATE DATABASE IF NOT EXISTS study_tracker");
        }
        try (Connection c = getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS users (" +
                    "username VARCHAR(20) PRIMARY KEY, display_name VARCHAR(20) NOT NULL, " +
                    "salt VARCHAR(100) NOT NULL, password_hash VARCHAR(100) NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS study_goals (" +
                    "username VARCHAR(20) PRIMARY KEY, goal_minutes INT NOT NULL DEFAULT 120, " +
                    "FOREIGN KEY(username) REFERENCES users(username) ON DELETE CASCADE)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS study_sessions (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(20) NOT NULL, " +
                    "study_date DATE NOT NULL, subject VARCHAR(255) NOT NULL, topic TEXT, " +
                    "minutes INT NOT NULL, mood VARCHAR(40), INDEX(username), " +
                    "FOREIGN KEY(username) REFERENCES users(username) ON DELETE CASCADE)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS learning_attempts (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(20) NOT NULL, " +
                    "test_date DATE NOT NULL, subject VARCHAR(255), topic TEXT, difficulty VARCHAR(80), " +
                    "total_questions INT NOT NULL, correct_answers INT NOT NULL, seconds_taken INT NOT NULL, " +
                    "answers LONGTEXT, INDEX(username), " +
                    "FOREIGN KEY(username) REFERENCES users(username) ON DELETE CASCADE)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS earned_badges (" +
                    "username VARCHAR(20) NOT NULL, badge_id VARCHAR(40) NOT NULL, earned_date DATE NOT NULL, " +
                    "PRIMARY KEY(username, badge_id), " +
                    "FOREIGN KEY(username) REFERENCES users(username) ON DELETE CASCADE)");
        }
    }
}

class UserStore {

    static class AuthException extends Exception {
        AuthException(String message) { super(message); }
    }

    static final int MIN_PASSWORD = 6;
    private static final Pattern NAME_OK = Pattern.compile("[A-Za-z0-9_]{3,20}");
    private static final SecureRandom RNG = new SecureRandom();

    static synchronized String register(String name, char[] password) throws AuthException {
        name = name == null ? "" : name.trim();
        if (!NAME_OK.matcher(name).matches())
            throw new AuthException("Name must be 3-20 characters: letters, digits or _ only.");
        if (password.length < MIN_PASSWORD)
            throw new AuthException("Password must be at least " + MIN_PASSWORD + " characters.");

        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        try (Connection c = Database.getConnection();
             PreparedStatement p = c.prepareStatement(
                     "INSERT INTO users(username, display_name, salt, password_hash) VALUES(?,?,?,?)")) {
            p.setString(1, name.toLowerCase());
            p.setString(2, name);
            p.setString(3, b64(salt));
            p.setString(4, b64(hash(password, salt)));
            p.executeUpdate();
            return name;
        } catch (SQLException ex) {
            if (ex.getErrorCode() == 1062)
                throw new AuthException("That name is already taken. Please choose another.");
            throw new AuthException("Could not save the account to MySQL: " + ex.getMessage());
        }
    }

    static synchronized String login(String name, char[] password) throws AuthException {
        name = name == null ? "" : name.trim();
        if (name.isEmpty() || password.length == 0)
            throw new AuthException("Enter your name and password.");

        try (Connection c = Database.getConnection();
             PreparedStatement p = c.prepareStatement(
                     "SELECT display_name, salt, password_hash FROM users WHERE username=?")) {
            p.setString(1, name.toLowerCase());
            try (ResultSet r = p.executeQuery()) {
                if (!r.next())
                    throw new AuthException("No account with that name. Use the Register tab first.");
                byte[] salt = Base64.getDecoder().decode(r.getString("salt"));
                byte[] expected = Base64.getDecoder().decode(r.getString("password_hash"));
                if (!MessageDigest.isEqual(expected, hash(password, salt)))
                    throw new AuthException("Wrong password. Please try again.");
                return r.getString("display_name");
            }
        } catch (SQLException ex) {
            throw new AuthException("Could not access MySQL: " + ex.getMessage());
        }
    }

    // The app no longer stores user data in private text-file folders.
    static Path dirFor(String name) {
        return Paths.get(System.getProperty("user.home"), ".study_tracker");
    }

    private static byte[] hash(char[] password, byte[] salt) throws AuthException {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, 65536, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new AuthException("Password security is not available on this Java version.");
        }
    }

    private static String b64(byte[] b) {
        return Base64.getEncoder().encodeToString(b);
    }
}

/** Colourful Login / Register window shown when the app starts and after logout. */
class LoginFrame extends JFrame {

    private boolean registerMode = false;
    private final JTextField nameField = new JTextField();
    private final JPasswordField passField = new JPasswordField();
    private final JPasswordField confirmField = new JPasswordField();
    private final JCheckBox showPass = new JCheckBox("Show password");
    private final JLabel heading = new JLabel();
    private final JLabel sub = new JLabel();
    private final JLabel confirmLabel = new JLabel("Confirm password");
    private final JLabel status = new JLabel(" ");
    private final StudyTracker.RoundButton loginTab = new StudyTracker.RoundButton("Login", StudyTracker.PURPLE);
    private final StudyTracker.RoundButton registerTab = new StudyTracker.RoundButton("Register", StudyTracker.MUTED);
    private final StudyTracker.RoundButton submit = new StudyTracker.RoundButton("Login", StudyTracker.GREEN);

    LoginFrame() {
        super("Study Tracker - Login");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(900, 620);
        setMinimumSize(new Dimension(780, 600));
        setLocationRelativeTo(null);

        JPanel root = new StudyTracker.GradientPanel(StudyTracker.SIDEBAR, StudyTracker.PURPLE);
        root.setLayout(new GridBagLayout());

        StudyTracker.Card card = new StudyTracker.Card(Color.WHITE, Color.WHITE);
        card.setLayout(new GridBagLayout());
        card.setBorder(new EmptyBorder(24, 34, 34, 40));
        card.setPreferredSize(new Dimension(430, 540));

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;

        JLabel logo = new JLabel("StudyTracker", SwingConstants.CENTER);
        logo.setFont(new Font(StudyTracker.FONT, Font.BOLD, 26));
        logo.setForeground(StudyTracker.PURPLE);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 12, 0);
        card.add(logo, g);

        JPanel tabs = new JPanel(new GridLayout(1, 2, 8, 0));
        tabs.setOpaque(false);
        loginTab.setPreferredSize(new Dimension(100, 38));
        registerTab.setPreferredSize(new Dimension(100, 38));
        loginTab.addActionListener(e -> setMode(false));
        registerTab.addActionListener(e -> setMode(true));
        tabs.add(loginTab);
        tabs.add(registerTab);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 14, 0);
        card.add(tabs, g);

        heading.setFont(new Font(StudyTracker.FONT, Font.BOLD, 20));
        heading.setForeground(StudyTracker.TEXT);
        sub.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 12));
        sub.setForeground(StudyTracker.MUTED);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 2, 0);
        card.add(heading, g);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 6, 0);
        card.add(sub, g);

        row = field(card, g, row, new JLabel("Name"), nameField);
        row = field(card, g, row, new JLabel("Password"), passField);
        row = field(card, g, row, confirmLabel, confirmField);

        showPass.setOpaque(false);
        showPass.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 12));
        showPass.addActionListener(e -> {
            char c = showPass.isSelected() ? (char) 0 : '•';
            passField.setEchoChar(c);
            confirmField.setEchoChar(c);
        });
        g.gridy = row++;
        g.insets = new Insets(6, 0, 0, 0);
        card.add(showPass, g);

        submit.setPreferredSize(new Dimension(100, 44));
        submit.addActionListener(e -> submit());
        g.gridy = row++;
        g.insets = new Insets(16, 0, 4, 0);
        card.add(submit, g);

        status.setFont(new Font(StudyTracker.FONT, Font.BOLD, 12));
        g.gridy = row++;
        g.insets = new Insets(4, 0, 0, 0);
        card.add(status, g);

        g.gridy = row;
        g.weighty = 1;
        g.fill = GridBagConstraints.BOTH;
        JPanel filler = new JPanel();
        filler.setOpaque(false);
        card.add(filler, g);

        // pressing Enter in any box submits
        nameField.addActionListener(e -> submit());
        passField.addActionListener(e -> submit());
        confirmField.addActionListener(e -> submit());

        root.add(card);
        setContentPane(root);
        setMode(false);
        getRootPane().setDefaultButton(submit);
    }

    private int field(JPanel p, GridBagConstraints g, int row, JLabel label, JComponent comp) {
        label.setFont(new Font(StudyTracker.FONT, Font.BOLD, 12));
        label.setForeground(StudyTracker.MUTED);
        comp.setFont(new Font(StudyTracker.FONT, Font.PLAIN, 14));
        comp.setPreferredSize(new Dimension(100, 38));
        comp.setBorder(new javax.swing.border.CompoundBorder(
                new LineBorder(new Color(0xDFE4EA), 1, true), new EmptyBorder(4, 8, 4, 8)));
        g.gridy = row++;
        g.insets = new Insets(8, 0, 2, 0);
        p.add(label, g);
        g.gridy = row++;
        g.insets = new Insets(0, 0, 2, 0);
        p.add(comp, g);
        return row;
    }

    private void setMode(boolean register) {
        registerMode = register;
        loginTab.setBase(register ? StudyTracker.MUTED : StudyTracker.PURPLE);
        registerTab.setBase(register ? StudyTracker.PURPLE : StudyTracker.MUTED);
        heading.setText(register ? "Create your account" : "Welcome back!");
        sub.setText(register ? "Every account gets its own private, empty study data."
                : "Log in to open your own study data.");
        confirmLabel.setVisible(register);
        confirmField.setVisible(register);
        submit.setText(register ? "Register" : "Login");
        passField.setText("");
        confirmField.setText("");
        status.setText(" ");
        getContentPane().revalidate();
        getContentPane().repaint();
    }

    private void setStatus(String msg, Color c) {
        status.setText("<html>" + msg.replace("&", "&amp;").replace("<", "&lt;") + "</html>");
        status.setForeground(c);
    }

    private void submit() {
        String name = nameField.getText().trim();
        char[] pw = passField.getPassword();
        try {
            String display;
            if (registerMode) {
                char[] again = confirmField.getPassword();
                boolean same = Arrays.equals(pw, again);
                Arrays.fill(again, '\0');
                if (!same) throw new UserStore.AuthException("The two passwords do not match.");
                display = UserStore.register(name, pw);
            } else {
                display = UserStore.login(name, pw);
            }
            dispose();
            new StudyTracker(display).setVisible(true);   // opens that user's own data
        } catch (UserStore.AuthException ex) {
            setStatus(ex.getMessage(), StudyTracker.RED);
        } finally {
            Arrays.fill(pw, '\0');
        }
    }
}