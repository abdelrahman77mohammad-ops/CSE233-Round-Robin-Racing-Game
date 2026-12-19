package com.aiu.os.rrrace.ui;

import com.aiu.os.rrrace.config.RaceConfig;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.model.CarStatus;
import com.aiu.os.rrrace.sync.RaceSnapshot;
import com.aiu.os.rrrace.sync.TurnRecord;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Main Swing dashboard for the Round-Robin Racing Game.
 * All UI updates happen strictly on the EDT from immutable RaceSnapshot objects.
 * Owned by: Hassan Yasser (24100535)
 */
public class RaceFrame extends JFrame {
    public interface RaceActionListener {
        void onStartRequested(RaceConfig config);
        void onPauseToggleRequested();
        void onStopRequested();
        void onResetRequested(RaceConfig config);
        void onRunTestsRequested();
    }

    private static final Color BG_APP = new Color(11, 18, 32);
    private static final Color BG_CARD = new Color(20, 30, 48);
    private static final Color BORDER_SUBTLE = new Color(51, 65, 85);
    private static final Color TEXT_PRIMARY = new Color(241, 245, 249);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);
    private static final Color ACCENT_BLUE = new Color(56, 189, 248);
    private static final Color ACCENT_GREEN = new Color(52, 211, 153);
    private static final Color ACCENT_AMBER = new Color(251, 191, 36);
    private static final Color ACCENT_RED = new Color(248, 113, 113);

    private final RaceActionListener actionListener;
    private final TrackPanel trackPanel;

    // Metric labels
    private final JLabel lblCycle = createMetricValue("0");
    private final JLabel lblTurn = createMetricValue("0");
    private final JLabel lblActive = createMetricValue("Idle");
    private final JLabel lblQuantum = createMetricValue("3 steps");
    private final JLabel lblWeather = createMetricValue("Clear Sky");
    private final JLabel lblThread = createMetricValue("main");
    private final JLabel lblWinnerBanner = new JLabel(" ");

    // Timeline strip
    private final JPanel timelineStrip = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));

    // Right side table & log
    private final DefaultTableModel tableModel;
    private final JTable carTable;
    private final JTextArea logArea;

    // Bottom controls
    private final JSpinner spinCars;
    private final JSpinner spinDistance;
    private final JSpinner spinQuantum;
    private final JSpinner spinDelay;
    private final JCheckBox chkBonus;
    private final JCheckBox chkStopWinner;
    private final JButton btnStart;
    private final JButton btnPause;
    private final JButton btnStop;
    private final JButton btnReset;
    private final JButton btnTests;

    private boolean isPausedState = false;

    public RaceFrame(RaceActionListener actionListener) {
        super("AIU CSE233 - Round-Robin Racing Game (OS Multi-Threading Simulator)");
        this.actionListener = actionListener;
        this.trackPanel = new TrackPanel();

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 820);
        setMinimumSize(new Dimension(1100, 720));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(10, 12, 10, 12));
        setContentPane(root);

        // TOP HEADER
        root.add(buildHeaderPanel(), BorderLayout.NORTH);

        // CENTER: Track + Round-Robin Timeline
        JPanel centerPanel = new JPanel(new BorderLayout(8, 8));
        centerPanel.setBackground(BG_APP);
        centerPanel.add(wrapCard("LIVE RACE TRACK", trackPanel), BorderLayout.CENTER);
        centerPanel.add(buildTimelinePanel(), BorderLayout.SOUTH);
        root.add(centerPanel, BorderLayout.CENTER);

        // RIGHT: Live Car Table + Scheduler/Event Log
        String[] cols = {"ID", "Car", "Pos", "Status", "Turns", "Rank"};
        this.tableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        this.carTable = createStyledTable(tableModel);

        this.logArea = new JTextArea();
        this.logArea.setEditable(false);
        this.logArea.setBackground(new Color(15, 23, 42));
        this.logArea.setForeground(new Color(203, 213, 225));
        this.logArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        this.logArea.setLineWrap(true);
        this.logArea.setWrapStyleWord(true);
        this.logArea.setBorder(new EmptyBorder(6, 6, 6, 6));

        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setPreferredSize(new Dimension(410, 0));
        rightPanel.setBackground(BG_APP);

        JScrollPane tableScroll = new JScrollPane(carTable);
        styleScrollPane(tableScroll);
        tableScroll.setPreferredSize(new Dimension(390, 200));
        rightPanel.add(wrapCard("CAR THREADS & STATUS", tableScroll), BorderLayout.NORTH);

        JScrollPane logScroll = new JScrollPane(logArea);
        styleScrollPane(logScroll);
        rightPanel.add(wrapCard("SCHEDULER & SYNCHRONIZATION LOG", logScroll), BorderLayout.CENTER);

        root.add(rightPanel, BorderLayout.EAST);

        // BOTTOM CONTROLS
        spinCars = createSpinner(5, 3, 6, 1);
        spinDistance = createSpinner(100, 40, 250, 10);
        spinQuantum = createSpinner(3, 1, 10, 1);
        spinDelay = createSpinner(90, 10, 300, 10);
        chkBonus = createCheckBox("Bonus: Weather / Boosts / Obstacles / Events", true);
        chkStopWinner = createCheckBox("Stop on 1st Winner", false);

        btnStart = createButton("Start Race", new Color(16, 185, 129));
        btnPause = createButton("Pause", new Color(245, 158, 11));
        btnStop = createButton("Stop", new Color(239, 68, 68));
        btnReset = createButton("Reset", new Color(71, 85, 105));
        btnTests = createButton("Run 7 Tests", new Color(56, 189, 248));

        btnPause.setEnabled(false);
        btnStop.setEnabled(false);

        wireActions();
        root.add(buildControlPanel(), BorderLayout.SOUTH);

        // Render initial grid immediately
        showInitialConfig(buildConfigFromControls());
    }

    private JPanel buildHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout(12, 6));
        header.setBackground(BG_CARD);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(10, 14, 10, 14)
        ));

        JPanel titleBox = new JPanel();
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));
        titleBox.setBackground(BG_CARD);
        JLabel title = new JLabel("ROUND-ROBIN RACING GAME");
        title.setForeground(TEXT_PRIMARY);
        title.setFont(new Font("SansSerif", Font.BOLD, 18));
        JLabel subtitle = new JLabel("CSE233 Operating Systems | Mutex + Condition Variables (No Busy Waiting)");
        subtitle.setForeground(TEXT_MUTED);
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 11));
        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(2));
        titleBox.add(subtitle);

        lblWinnerBanner.setForeground(ACCENT_GREEN);
        lblWinnerBanner.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblWinnerBanner.setHorizontalAlignment(SwingConstants.RIGHT);

        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setBackground(BG_CARD);
        topRow.add(titleBox, BorderLayout.WEST);
        topRow.add(lblWinnerBanner, BorderLayout.EAST);

        JPanel metrics = new JPanel(new GridLayout(1, 6, 10, 0));
        metrics.setBackground(BG_CARD);
        metrics.add(createMetricTile("CYCLE", lblCycle));
        metrics.add(createMetricTile("TURN", lblTurn));
        metrics.add(createMetricTile("ACTIVE CAR", lblActive));
        metrics.add(createMetricTile("QUANTUM", lblQuantum));
        metrics.add(createMetricTile("WEATHER", lblWeather));
        metrics.add(createMetricTile("SCHEDULER", lblThread));

        header.add(topRow, BorderLayout.NORTH);
        header.add(metrics, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildTimelinePanel() {
        timelineStrip.setBackground(new Color(15, 23, 42));
        JScrollPane scroll = new JScrollPane(timelineStrip,
                JScrollPane.VERTICAL_SCROLLBAR_NEVER,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setPreferredSize(new Dimension(760, 48));
        styleScrollPane(scroll);
        return wrapCard("ROUND-ROBIN TURN ORDER TIMELINE (CYCLIC HISTORY)", scroll);
    }

    private JPanel buildControlPanel() {
        JPanel controls = new JPanel(new BorderLayout(8, 6));
        controls.setBackground(BG_CARD);
        controls.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(8, 12, 8, 12)
        ));

        JPanel paramsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 2));
        paramsRow.setBackground(BG_CARD);
        paramsRow.add(createLabeledField("Cars:", spinCars));
        paramsRow.add(createLabeledField("Distance:", spinDistance));
        paramsRow.add(createLabeledField("Quantum (steps):", spinQuantum));
        paramsRow.add(createLabeledField("Step Delay (ms):", spinDelay));
        paramsRow.add(chkBonus);
        paramsRow.add(chkStopWinner);

        JPanel buttonsRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        buttonsRow.setBackground(BG_CARD);
        buttonsRow.add(btnStart);
        buttonsRow.add(btnPause);
        buttonsRow.add(btnStop);
        buttonsRow.add(btnReset);
        buttonsRow.add(btnTests);

        controls.add(paramsRow, BorderLayout.NORTH);
        controls.add(buttonsRow, BorderLayout.SOUTH);
        return controls;
    }

    private void wireActions() {
        btnStart.addActionListener(e -> {
            setControlsRunning(true);
            isPausedState = false;
            btnPause.setText("Pause");
            if (actionListener != null) {
                actionListener.onStartRequested(buildConfigFromControls());
            }
        });

        btnPause.addActionListener(e -> {
            isPausedState = !isPausedState;
            btnPause.setText(isPausedState ? "Resume" : "Pause");
            if (actionListener != null) {
                actionListener.onPauseToggleRequested();
            }
        });

        btnStop.addActionListener(e -> {
            btnStop.setEnabled(false);
            btnPause.setEnabled(false);
            if (actionListener != null) {
                actionListener.onStopRequested();
            }
        });

        btnReset.addActionListener(e -> {
            RaceConfig cfg = buildConfigFromControls();
            showInitialConfig(cfg);
            if (actionListener != null) {
                actionListener.onResetRequested(cfg);
            }
        });

        btnTests.addActionListener(e -> {
            if (actionListener != null) {
                actionListener.onRunTestsRequested();
            }
        });
    }

    public RaceConfig buildConfigFromControls() {
        int count = (Integer) spinCars.getValue();
        double distance = ((Integer) spinDistance.getValue()).doubleValue();
        int quantum = (Integer) spinQuantum.getValue();
        long delay = ((Integer) spinDelay.getValue()).longValue();
        boolean bonus = chkBonus.isSelected();
        boolean stopFirst = chkStopWinner.isSelected();

        return new RaceConfig(
                RaceConfig.createDefaultCars(count),
                distance,
                quantum,
                delay,
                stopFirst,
                bonus,
                2000L,
                null
        );
    }

    public void showInitialConfig(RaceConfig config) {
        List<Car> previewCars = config.instantiateCars();
        RaceSnapshot preview = new RaceSnapshot(
                previewCars,
                -1,
                0,
                0,
                config.getFinishLineDistance(),
                config.getTimeQuantumSteps(),
                com.aiu.os.rrrace.environment.WeatherCondition.CLEAR,
                1,
                false,
                false,
                false,
                null,
                new ArrayList<>(),
                List.of("Ready. Quantum = " + config.describeQuantum()
                        + ". Press 'Start Race' to launch Car Threads."),
                new ArrayList<>(),
                new com.aiu.os.rrrace.environment.TrackEnvironment(
                        config.isBonusEnabled(), config.getFinishLineDistance(), 2026L).getFeatures(),
                config.isBonusEnabled(),
                "main"
        );
        applySnapshot(preview);
    }

    public void updateSnapshotAsync(RaceSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> applySnapshot(snapshot));
    }

    public void applySnapshot(RaceSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        trackPanel.setSnapshot(snapshot);

        lblCycle.setText(String.valueOf(snapshot.getCurrentCycle()));
        lblTurn.setText(String.valueOf(snapshot.getCurrentTurn()));
        lblQuantum.setText(snapshot.getTimeQuantumSteps() + " step(s)");
        lblThread.setText(snapshot.getSchedulerThreadName());

        if (snapshot.isBonusEnabled()) {
            lblWeather.setText(snapshot.getCurrentWeather().getDisplayName());
            lblWeather.setToolTipText(snapshot.getCurrentWeather().getEffectDescription());
        } else {
            lblWeather.setText("Disabled");
            lblWeather.setToolTipText("Bonus weather disabled");
        }

        Car active = snapshot.getActiveCar();
        if (active != null) {
            lblActive.setText("C" + active.getId() + " " + active.getName());
            lblActive.setForeground(ACCENT_BLUE);
        } else if (snapshot.isRaceCompleted()) {
            lblActive.setText("Complete (" + snapshot.getFinishedCarCount() + "/" + snapshot.getCars().size() + ")");
            lblActive.setForeground(ACCENT_GREEN);
        } else {
            lblActive.setText("Idle");
            lblActive.setForeground(TEXT_PRIMARY);
        }

        if (snapshot.getWinnerName() != null) {
            lblWinnerBanner.setText("WINNER: " + snapshot.getWinnerName());
        } else if (snapshot.isRacePaused()) {
            lblWinnerBanner.setText("PAUSED");
            lblWinnerBanner.setForeground(ACCENT_AMBER);
        } else {
            lblWinnerBanner.setText(" ");
            lblWinnerBanner.setForeground(ACCENT_GREEN);
        }

        // Update Car Table
        tableModel.setRowCount(0);
        for (Car c : snapshot.getCars()) {
            tableModel.addRow(new Object[]{
                    "C" + c.getId(),
                    c.getName(),
                    String.format("%.1f", c.getPosition()),
                    c.getStatus().name(),
                    c.getTurnsTaken(),
                    c.getFinishRank() > 0 ? "#" + c.getFinishRank() : "-"
            });
        }

        // Update Turn Timeline (last 10 turns so all fit cleanly without clipping)
        timelineStrip.removeAll();
        List<TurnRecord> history = snapshot.getTurnHistory();
        int start = Math.max(0, history.size() - 9);
        for (int i = start; i < history.size(); i++) {
            TurnRecord tr = history.get(i);
            JLabel chip = new JLabel("C" + tr.getCarId() + " (cy" + tr.getCycleNumber() + ")");
            chip.setToolTipText(tr.toFormattedLine());
            chip.setOpaque(true);
            chip.setFont(new Font("SansSerif", Font.BOLD, 10));
            chip.setForeground(Color.WHITE);
            chip.setBackground(parseColor(tr.getColorHex()).darker());
            chip.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(parseColor(tr.getColorHex()), 1),
                    new EmptyBorder(3, 7, 3, 7)
            ));
            timelineStrip.add(chip);
            if (i < history.size() - 1) {
                JLabel arrow = new JLabel("->");
                arrow.setForeground(TEXT_MUTED);
                arrow.setFont(new Font("SansSerif", Font.PLAIN, 10));
                timelineStrip.add(arrow);
            }
        }
        timelineStrip.revalidate();
        timelineStrip.doLayout();
        timelineStrip.repaint();

        // Update Log Area
        StringBuilder sb = new StringBuilder();
        for (String line : snapshot.getRecentLogs()) {
            sb.append(line).append('\n');
        }
        logArea.setText(sb.toString());
        logArea.setCaretPosition(logArea.getDocument().getLength());

        // Sync button state on finish/stop
        if (!snapshot.isRaceRunning()) {
            setControlsRunning(false);
            isPausedState = false;
            btnPause.setText("Pause");
        }
    }

    public void setControlsRunning(boolean running) {
        spinCars.setEnabled(!running);
        spinDistance.setEnabled(!running);
        spinQuantum.setEnabled(!running);
        spinDelay.setEnabled(!running);
        chkBonus.setEnabled(!running);
        chkStopWinner.setEnabled(!running);
        btnStart.setEnabled(!running);
        btnReset.setEnabled(!running);
        btnTests.setEnabled(!running);
        btnPause.setEnabled(running);
        btnStop.setEnabled(running);
    }

    public void showTestSummaryDialog(String summary) {
        SwingUtilities.invokeLater(() -> {
            JTextArea area = new JTextArea(summary, 22, 72);
            area.setEditable(false);
            area.setFont(new Font("Monospaced", Font.PLAIN, 11));
            area.setBackground(new Color(15, 23, 42));
            area.setForeground(TEXT_PRIMARY);
            JOptionPane.showMessageDialog(this, new JScrollPane(area),
                    "Automated Test Suite Results (CSE233)", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    /** Captures the full live RaceFrame content pane to a PNG file (must run on EDT). */
    public void captureScreenshot(Path outputPath) throws IOException {
        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }
        JComponent content = (JComponent) getContentPane();
        content.doLayout();
        validate();
        int w = Math.max(content.getWidth(), 1280);
        int h = Math.max(content.getHeight(), 820);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        content.printAll(g2);
        g2.dispose();
        ImageIO.write(img, "png", outputPath.toFile());
    }

    private JPanel wrapCard(String titleText, JComponent content) {
        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.setBackground(BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(8, 8, 8, 8)
        ));
        JLabel title = new JLabel(titleText);
        title.setForeground(TEXT_MUTED);
        title.setFont(new Font("SansSerif", Font.BOLD, 11));
        card.add(title, BorderLayout.NORTH);
        card.add(content, BorderLayout.CENTER);
        return card;
    }

    private JPanel createMetricTile(String label, JLabel valueLabel) {
        JPanel tile = new JPanel();
        tile.setLayout(new BoxLayout(tile, BoxLayout.Y_AXIS));
        tile.setBackground(new Color(15, 23, 42));
        tile.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(39, 53, 74), 1),
                new EmptyBorder(5, 10, 5, 10)
        ));
        JLabel lbl = new JLabel(label);
        lbl.setForeground(TEXT_MUTED);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 9));
        tile.add(lbl);
        tile.add(valueLabel);
        return tile;
    }

    private JLabel createMetricValue(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setForeground(TEXT_PRIMARY);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 13));
        return lbl;
    }

    private JPanel createLabeledField(String labelText, JComponent field) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        p.setBackground(BG_CARD);
        JLabel lbl = new JLabel(labelText);
        lbl.setForeground(TEXT_PRIMARY);
        lbl.setFont(new Font("SansSerif", Font.PLAIN, 12));
        p.add(lbl);
        p.add(field);
        return p;
    }

    private JSpinner createSpinner(int val, int min, int max, int step) {
        JSpinner sp = new JSpinner(new SpinnerNumberModel(val, min, max, step));
        sp.setPreferredSize(new Dimension(62, 26));
        return sp;
    }

    private JCheckBox createCheckBox(String text, boolean selected) {
        JCheckBox cb = new JCheckBox(text, selected);
        cb.setBackground(BG_CARD);
        cb.setForeground(TEXT_PRIMARY);
        cb.setFont(new Font("SansSerif", Font.PLAIN, 12));
        return cb;
    }

    private JButton createButton(String text, Color bg) {
        JButton btn = new JButton(text);
        btn.setBackground(bg);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setFont(new Font("SansSerif", Font.BOLD, 12));
        btn.setBorder(new EmptyBorder(6, 12, 6, 12));
        return btn;
    }

    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setBackground(new Color(15, 23, 42));
        table.setForeground(TEXT_PRIMARY);
        table.setGridColor(new Color(39, 53, 74));
        table.setRowHeight(24);
        table.setFont(new Font("SansSerif", Font.PLAIN, 11));
        table.getTableHeader().setBackground(new Color(30, 41, 59));
        table.getTableHeader().setForeground(TEXT_PRIMARY);
        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 11));

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public java.awt.Component getTableCellRendererComponent(
                    JTable t, Object value, boolean isSelected, boolean hasFocus, int row, int col) {
                super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, col);
                setBackground(row % 2 == 0 ? new Color(15, 23, 42) : new Color(22, 32, 50));
                String text = value == null ? "" : value.toString();
                if (col == 3) {
                    if (CarStatus.RUNNING.name().equals(text)) {
                        setForeground(ACCENT_BLUE);
                    } else if (CarStatus.FINISHED.name().equals(text)) {
                        setForeground(ACCENT_GREEN);
                    } else if (CarStatus.BLOCKED.name().equals(text)) {
                        setForeground(ACCENT_AMBER);
                    } else {
                        setForeground(TEXT_MUTED);
                    }
                } else if (col == 5 && text.startsWith("#")) {
                    setForeground(ACCENT_GREEN);
                } else {
                    setForeground(TEXT_PRIMARY);
                }
                setHorizontalAlignment(col == 1 ? SwingConstants.LEFT : SwingConstants.CENTER);
                return this;
            }
        });

        table.getColumnModel().getColumn(0).setPreferredWidth(38);
        table.getColumnModel().getColumn(1).setPreferredWidth(105);
        table.getColumnModel().getColumn(2).setPreferredWidth(54);
        table.getColumnModel().getColumn(3).setPreferredWidth(76);
        table.getColumnModel().getColumn(4).setPreferredWidth(46);
        table.getColumnModel().getColumn(5).setPreferredWidth(48);
        return table;
    }

    private void styleScrollPane(JScrollPane scroll) {
        scroll.getViewport().setBackground(new Color(15, 23, 42));
        scroll.setBorder(BorderFactory.createLineBorder(new Color(39, 53, 74), 1));
    }

    private static Color parseColor(String hex) {
        try {
            return Color.decode(hex);
        } catch (Exception e) {
            return new Color(59, 130, 246);
        }
    }
}
