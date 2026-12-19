package com.aiu.os.rrrace.ui;

import com.aiu.os.rrrace.environment.TrackFeature;
import com.aiu.os.rrrace.environment.WeatherCondition;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.model.CarStatus;
import com.aiu.os.rrrace.sync.RaceSnapshot;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * High-contrast dark-themed Java2D racing track animation panel.
 * Clearly displays lanes, boost/obstacle zones, dynamic weather effects,
 * active Round-Robin turn glow, and car status badges.
 * Owned by: Hassan Yasser (24100535)
 */
public class TrackPanel extends JPanel {
    private static final Color BG_DARK = new Color(15, 23, 42);
    private static final Color ASPHALT_A = new Color(30, 41, 59);
    private static final Color ASPHALT_B = new Color(26, 36, 53);
    private static final Color LINE_COLOR = new Color(100, 116, 139, 130);
    private static final Color BOOST_BG = new Color(16, 185, 129, 48);
    private static final Color BOOST_BORDER = new Color(52, 211, 153, 175);
    private static final Color OBSTACLE_BG = new Color(245, 158, 11, 48);
    private static final Color OBSTACLE_BORDER = new Color(251, 191, 36, 175);

    private RaceSnapshot snapshot;

    public TrackPanel() {
        setBackground(BG_DARK);
        setPreferredSize(new Dimension(780, 430));
    }

    public void setSnapshot(RaceSnapshot snapshot) {
        this.snapshot = snapshot;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            g2.setColor(BG_DARK);
            g2.fillRect(0, 0, w, h);

            if (snapshot == null || snapshot.getCars().isEmpty()) {
                drawPlaceholder(g2, w, h);
                return;
            }

            int padLeft = 148;
            int padRight = 56;
            int padTop = 44;
            int padBottom = 38;

            int trackX = padLeft;
            int trackW = Math.max(200, w - padLeft - padRight);
            int trackY = padTop;
            int trackH = Math.max(180, h - padTop - padBottom);

            List<Car> cars = snapshot.getCars();
            int laneCount = cars.size();
            double laneH = (double) trackH / laneCount;

            // Header labels above track
            drawTrackRuler(g2, trackX, trackY - 22, trackW, snapshot.getFinishLineDistance());

            // Draw road surface & lanes
            for (int i = 0; i < laneCount; i++) {
                int ly = (int) Math.round(trackY + i * laneH);
                int lh = (int) Math.round((i + 1) * laneH) - (int) Math.round(i * laneH);

                g2.setColor(i % 2 == 0 ? ASPHALT_A : ASPHALT_B);
                g2.fillRect(trackX, ly, trackW, lh);

                // Active RR lane highlight
                if (i == snapshot.getActiveCarIndex() && snapshot.isRaceRunning()) {
                    g2.setColor(new Color(56, 189, 248, 36));
                    g2.fillRect(trackX, ly, trackW, lh);
                }

                // Dashed lane divider
                if (i > 0) {
                    g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
                            0, new float[]{10f, 8f}, 0));
                    g2.setColor(LINE_COLOR);
                    g2.drawLine(trackX, ly, trackX + trackW, ly);
                }
            }

            // Track outer frame
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(new Color(71, 85, 105));
            g2.drawRect(trackX, trackY, trackW, trackH);

            // Draw Bonus Track Features (Boost Zones & Obstacle Zones)
            if (snapshot.isBonusEnabled()) {
                drawTrackFeatures(g2, trackX, trackY, trackW, trackH, snapshot.getFinishLineDistance());
            }

            // Start line
            g2.setStroke(new BasicStroke(3f));
            g2.setColor(new Color(226, 232, 240));
            g2.drawLine(trackX, trackY, trackX, trackY + trackH);

            // Checkered Finish line
            drawCheckeredLine(g2, trackX + trackW, trackY, trackH);

            // Draw each car + left lane label
            for (int i = 0; i < laneCount; i++) {
                Car car = cars.get(i);
                int ly = (int) Math.round(trackY + i * laneH);
                int lh = (int) Math.round((i + 1) * laneH) - (int) Math.round(i * laneH);
                int centerY = ly + lh / 2;

                boolean isActive = (i == snapshot.getActiveCarIndex() && snapshot.isRaceRunning());
                drawLaneLabel(g2, 12, ly, padLeft - 20, lh, car, isActive);
                drawCar(g2, trackX, trackW, centerY, lh, car, snapshot.getFinishLineDistance(), isActive);
            }

            // Dynamic Weather Overlay (bonus)
            if (snapshot.isBonusEnabled()) {
                drawWeatherOverlay(g2, trackX, trackY, trackW, trackH, snapshot.getCurrentWeather(),
                        snapshot.getCurrentTurn() * 17 + snapshot.getWeatherVersion() * 31);
            }

            // Footer legend
            drawLegend(g2, trackX, trackY + trackH + 22);
        } finally {
            g2.dispose();
        }
    }

    private void drawPlaceholder(Graphics2D g2, int w, int h) {
        g2.setColor(new Color(148, 163, 184));
        g2.setFont(new Font("SansSerif", Font.BOLD, 16));
        String msg = "Configure the race below and press Start Race";
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(msg, (w - fm.stringWidth(msg)) / 2, h / 2);
    }

    private void drawTrackRuler(Graphics2D g2, int trackX, int y, int trackW, double finishDist) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        g2.setColor(new Color(148, 163, 184));
        int ticks = 4;
        for (int i = 0; i <= ticks; i++) {
            int tx = trackX + (int) Math.round((double) i / ticks * trackW);
            String lbl = String.format("%.0f", finishDist * i / ticks);
            if (i == 0) {
                lbl = "START (0)";
            } else if (i == ticks) {
                lbl = "FINISH (" + String.format("%.0f", finishDist) + ")";
            }
            FontMetrics fm = g2.getFontMetrics();
            int drawX = (i == 0) ? tx : (i == ticks ? tx - fm.stringWidth(lbl) + 28 : tx - fm.stringWidth(lbl) / 2);
            g2.drawString(lbl, drawX, y + 10);
        }
    }

    private void drawTrackFeatures(Graphics2D g2, int trackX, int trackY, int trackW, int trackH, double finishDist) {
        for (TrackFeature feature : snapshot.getTrackFeatures()) {
            int fx1 = trackX + (int) Math.round((feature.getStartPos() / finishDist) * trackW);
            int fx2 = trackX + (int) Math.round((feature.getEndPos() / finishDist) * trackW);
            int fw = Math.max(12, fx2 - fx1);

            boolean isBoost = feature.getType() == TrackFeature.Type.BOOST_ZONE;
            g2.setColor(isBoost ? BOOST_BG : OBSTACLE_BG);
            g2.fillRect(fx1, trackY + 1, fw, trackH - 2);

            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
                    0, new float[]{5f, 4f}, 0));
            g2.setColor(isBoost ? BOOST_BORDER : OBSTACLE_BORDER);
            g2.drawRect(fx1, trackY + 1, fw, trackH - 2);

            // Feature badge label at top
            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            FontMetrics fm = g2.getFontMetrics();
            String badge = (isBoost ? ">> " : "! ") + feature.getLabel();
            int bx = fx1 + (fw - fm.stringWidth(badge)) / 2;
            g2.setColor(isBoost ? new Color(110, 231, 183) : new Color(253, 224, 71));
            g2.drawString(badge, bx, trackY + 14);
        }
    }

    private void drawCheckeredLine(Graphics2D g2, int x, int y, int h) {
        int sq = 8;
        int cols = 2;
        int rows = (int) Math.ceil((double) h / sq);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                boolean white = (r + c) % 2 == 0;
                g2.setColor(white ? Color.WHITE : new Color(15, 23, 42));
                int sh = Math.min(sq, y + h - (y + r * sq));
                g2.fillRect(x - sq + c * sq, y + r * sq, sq, sh);
            }
        }
    }

    private void drawLaneLabel(Graphics2D g2, int x, int ly, int lw, int lh, Car car, boolean isActive) {
        Color carColor = parseColor(car.getColorHex());
        if (isActive) {
            g2.setColor(new Color(56, 189, 248, 45));
            g2.fillRoundRect(x, ly + 4, lw, lh - 8, 8, 8);
            g2.setStroke(new BasicStroke(1.5f));
            g2.setColor(new Color(56, 189, 248));
            g2.drawRoundRect(x, ly + 4, lw, lh - 8, 8, 8);
        }

        // Color dot
        int midY = ly + lh / 2;
        g2.setColor(carColor);
        g2.fillOval(x + 8, midY - 11, 10, 10);

        // Car name
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        g2.drawString(car.getName(), x + 23, midY - 2);

        // Status & rank sublabel
        g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g2.setColor(statusColor(car.getStatus()));
        String sub = car.getStatus().name() + " | T=" + car.getTurnsTaken();
        if (car.getFinishRank() > 0) {
            sub = "FINISHED #" + car.getFinishRank() + " | T=" + car.getTurnsTaken();
        }
        g2.drawString(sub, x + 23, midY + 13);
    }

    private void drawCar(Graphics2D g2, int trackX, int trackW, int centerY, int laneH,
                         Car car, double finishDist, boolean isActive) {
        int carW = 46;
        int carH = Math.min(28, Math.max(20, laneH - 22));
        double ratio = Math.max(0.0, Math.min(1.0, car.getPosition() / finishDist));
        int x = trackX + (int) Math.round(ratio * (trackW - carW));
        int y = centerY - carH / 2;

        Color bodyColor = parseColor(car.getColorHex());

        // Active Round-Robin turn glow
        if (isActive) {
            g2.setColor(new Color(56, 189, 248, 95));
            g2.fill(new RoundRectangle2D.Float(x - 5, y - 5, carW + 10, carH + 10, 14, 14));
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(new Color(125, 211, 252));
            g2.draw(new RoundRectangle2D.Float(x - 5, y - 5, carW + 10, carH + 10, 14, 14));
        }

        // Wheels
        g2.setColor(new Color(15, 23, 42));
        g2.fillRoundRect(x + 7, y - 3, 11, 5, 3, 3);
        g2.fillRoundRect(x + carW - 18, y - 3, 11, 5, 3, 3);
        g2.fillRoundRect(x + 7, y + carH - 2, 11, 5, 3, 3);
        g2.fillRoundRect(x + carW - 18, y + carH - 2, 11, 5, 3, 3);

        // Car body gradient
        GradientPaint gp = new GradientPaint(x, y, bodyColor.brighter(), x, y + carH, bodyColor.darker());
        g2.setPaint(gp);
        g2.fill(new RoundRectangle2D.Float(x, y, carW, carH, 10, 10));
        g2.setPaint(null);

        // Windshield
        g2.setColor(new Color(224, 242, 254, 210));
        g2.fillRoundRect(x + carW - 19, y + 4, 10, carH - 8, 4, 4);

        // Car ID badge
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        String idText = "C" + car.getId();
        g2.drawString(idText, x + 7, centerY + 4);

        // Blocked / Boost / Position floating badge
        String posLabel = String.format("%.1f", car.getPosition());
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        if (car.getStatus() == CarStatus.BLOCKED) {
            g2.setColor(new Color(251, 191, 36));
            g2.drawString("BLK " + posLabel, x, y - 7);
        } else if (car.getFinishRank() > 0) {
            g2.setColor(new Color(52, 211, 153));
            String rankBadge = car.getFinishRank() == 1 ? "#1 WIN!" : "#" + car.getFinishRank() + " DONE";
            g2.drawString(rankBadge, x - 2, y - 7);
        } else {
            g2.setColor(new Color(226, 232, 240));
            g2.drawString(posLabel, x + carW + 6, centerY + 4);
        }
    }

    private void drawWeatherOverlay(Graphics2D g2, int x, int y, int w, int h,
                                    WeatherCondition weather, int seed) {
        if (weather == WeatherCondition.RAIN) {
            g2.setColor(new Color(147, 197, 253, 85));
            g2.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < 42; i++) {
                int rx = x + Math.abs((seed * 73 + i * 97) % w);
                int ry = y + Math.abs((seed * 41 + i * 53) % h);
                g2.drawLine(rx, ry, rx - 6, ry + 14);
            }
            g2.setColor(new Color(59, 130, 246, 22));
            g2.fillRect(x, y, w, h);
        } else if (weather == WeatherCondition.FOG) {
            g2.setColor(new Color(203, 213, 225, 42));
            g2.fillRect(x, y, w, h);
        }
    }

    private void drawLegend(Graphics2D g2, int x, int y) {
        g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
        int cx = x;

        g2.setColor(new Color(56, 189, 248));
        g2.fillRoundRect(cx, y - 9, 12, 10, 3, 3);
        g2.setColor(new Color(203, 213, 225));
        g2.drawString("Active RR Turn", cx + 17, y);
        cx += 118;

        g2.setColor(new Color(52, 211, 153));
        g2.fillRoundRect(cx, y - 9, 12, 10, 3, 3);
        g2.setColor(new Color(203, 213, 225));
        g2.drawString("Boost Zone", cx + 17, y);
        cx += 102;

        g2.setColor(new Color(251, 191, 36));
        g2.fillRoundRect(cx, y - 9, 12, 10, 3, 3);
        g2.setColor(new Color(203, 213, 225));
        g2.drawString("Obstacle Zone", cx + 17, y);
        cx += 116;

        g2.setColor(new Color(147, 197, 253));
        g2.drawString("Weather Overlay: "
                + (snapshot.isBonusEnabled() ? snapshot.getCurrentWeather().getDisplayName() : "Disabled"),
                cx, y);
    }

    private static Color parseColor(String hex) {
        try {
            return Color.decode(hex);
        } catch (Exception e) {
            return new Color(59, 130, 246);
        }
    }

    private static Color statusColor(CarStatus status) {
        return switch (status) {
            case RUNNING -> new Color(56, 189, 248);
            case FINISHED -> new Color(52, 211, 153);
            case BLOCKED -> new Color(251, 191, 36);
            case WAITING -> new Color(148, 163, 184);
        };
    }
}
