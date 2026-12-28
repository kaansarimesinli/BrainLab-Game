package panels;

import components.Button;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

public class HowToPlayPanel extends JPanel {

    private static final int TICK_MS = 16;
    private static final int HUD_HEIGHT = 28;
    private static final int STAGE_PAD = 14;

    private static final String[] MAMBO_DEMO_MAP = {
            "Cx. C S",
            "       ",
            "S . S .",
            "       ",
            ".=C . S",
            "       ",
            "S S C ."
    };

    private static final String[] ATOMS_DEMO_MAP = {
            "3.2..",
            ".....",
            "2...2",
            ".....",
            "..2.3"
    };

    private static final String[] PIPES_DEMO_MAP = {
            "S2 PC .. T4",
            ".. P3 PA PD",
            ".. .. .. P5",
            ".. .. .. T1"
    };

    private static final int[][] PIPES_DEMO_START = {
            {2, 3, 0, 4},
            {0, 9, 5, 7},
            {0, 0, 0, 10},
            {0, 0, 0, 1}
    };

    private final String gameName;
    private final Runnable onComplete;
    private final Button okButton = new Button("OK", 24);
    private final VideoCanvas videoCanvas = new VideoCanvas();
    private final Timer videoTimer = new Timer(TICK_MS, e -> onTick());

    private BoardPanel demoBoard;
    private List<Step> steps = new ArrayList<>();
    private int totalDurationMs = 7000;
    private int elapsedMs;
    private int stepIndex;
    private int stepElapsedMs;
    private boolean stepStarted;
    private boolean stepActionFired;
    private boolean stepReleased;
    private boolean unlocked;

    private double cursorX = 80;
    private double cursorY = 80;
    private double moveStartX;
    private double moveStartY;
    private double moveEndX;
    private double moveEndY;
    private boolean cursorPressed;
    private int pressedButton = MouseEvent.BUTTON1;
    private final List<ClickRipple> ripples = new ArrayList<>();

    public HowToPlayPanel(String gameName, Runnable onComplete) {
        this.gameName = gameName;
        this.onComplete = onComplete;
        init();
        resetPlayback();
    }

    private void init() {
        setLayout(new BorderLayout(0, 12));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(2, 24, 2, 24));

        JPanel southPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 2));
        southPanel.setOpaque(false);

        okButton.setPreferredSize(new Dimension(180, 48));
        okButton.setBg(new Color(44, 50, 64));
        okButton.setEnabled(false);
        okButton.addActionListener(e -> {
            if (!unlocked) return;
            stop();
            onComplete.run();
        });
        southPanel.add(okButton);

        add(videoCanvas, BorderLayout.CENTER);
        add(southPanel, BorderLayout.SOUTH);
    }

    public void start() {
        unlocked = false;
        okButton.setEnabled(false);
        okButton.setBg(new Color(44, 50, 64));
        okButton.setText("OK");
        resetPlayback();
        videoTimer.restart();
        repaint();
    }

    public void stop() {
        videoTimer.stop();
    }

    public boolean isUnlocked() {
        return unlocked;
    }

    public int getDurationMs() {
        return totalDurationMs;
    }

    // PACKAGE-TESTABLE STEPPING
    void advance(int deltaMs) {
        int remaining = Math.max(0, deltaMs);
        while (remaining > 0) {
            int dt = Math.min(remaining, TICK_MS);
            stepSimulation(dt);
            remaining -= dt;
        }
        videoCanvas.repaint();
    }

    private void onTick() {
        stepSimulation(TICK_MS);
        videoCanvas.repaint();
    }

    private void resetPlayback() {
        syncBoardBounds();
        demoBoard = createDemoBoard();
        syncBoardBounds();
        steps = buildSteps();

        totalDurationMs = 0;
        for (Step s : steps) {
            totalDurationMs += s.durationMs;
        }
        elapsedMs = 0;
        stepIndex = 0;
        stepElapsedMs = 0;
        stepStarted = false;
        stepActionFired = false;
        stepReleased = false;
        cursorPressed = false;
        ripples.clear();

        Point start = initialCursorPos();
        cursorX = start.x;
        cursorY = start.y;
    }

    private BoardPanel createDemoBoard() {
        BoardPanel board;
        if ("mambo".equals(gameName)) {
            board = new MamboBoard(MAMBO_DEMO_MAP, () -> {});
        } else if ("atoms".equals(gameName)) {
            board = new AtomsBoard(ATOMS_DEMO_MAP, () -> {});
        } else {
            board = new PipesBoard(PIPES_DEMO_MAP, PIPES_DEMO_START, () -> {});
        }
        board.setDoubleBuffered(false);
        return board;
    }

    private void syncBoardBounds() {
        int w = videoCanvas.getWidth();
        int h = videoCanvas.getHeight();
        int stageW = (w > 80) ? (w - STAGE_PAD * 2) : 640;
        int stageH = (h > 80) ? (h - STAGE_PAD * 2 - HUD_HEIGHT) : 390;
        if (demoBoard != null && (demoBoard.getWidth() != stageW || demoBoard.getHeight() != stageH)) {
            demoBoard.setBounds(0, 0, stageW, stageH);
            if (stepIndex == 0 && !stepActionFired) {
                Point start = initialCursorPos();
                cursorX = start.x;
                cursorY = start.y;
            }
        }
    }

    private Point initialCursorPos() {
        int w = demoBoard.getWidth();
        int h = demoBoard.getHeight();
        if ("mambo".equals(gameName)) {
            return new Point(w / 2 - 140, h / 2 + 120);
        }
        if ("atoms".equals(gameName)) {
            return new Point(w / 2 - 150, h / 2 + 95);
        }
        return new Point(w / 2 - 145, h / 2 - 110);
    }

    private List<Step> buildSteps() {
        List<Step> list = new ArrayList<>();
        if ("mambo".equals(gameName)) {
            MamboBoard mb = (MamboBoard) demoBoard;
            list.add(Step.waitStep(750));
            // (0,1) next to Cx. -> 1st click places Circle (red 'x' error), 2nd click fixes to Square
            list.add(Step.move(() -> mb.cellCenter(0, 1), 460, 0.17, 3, -2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 1100));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 600));
            // (2,0) next to .=C -> 1 click places Circle
            list.add(Step.move(() -> mb.cellCenter(2, 0), 500, -0.19, -3, 2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 650));
            // (2,2) -> 1st click places 3rd Circle in a row (red 3-in-a-row error), 2nd click fixes to Square
            list.add(Step.move(() -> mb.cellCenter(2, 2), 450, 0.15, 2, 3));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 1150));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 600));
            // (1,1), (1,3), (3,3) -> finish the board
            list.add(Step.move(() -> mb.cellCenter(1, 1), 430, -0.16, -2, -3));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 520));
            list.add(Step.move(() -> mb.cellCenter(1, 3), 450, 0.14, 3, -2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 520));
            list.add(Step.move(() -> mb.cellCenter(3, 3), 440, -0.16, -2, 2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 2200));
        } else if ("atoms".equals(gameName)) {
            AtomsBoard ab = (AtomsBoard) demoBoard;
            list.add(Step.waitStep(750));
            // Drag 0 -> 1 (single bond)
            list.add(Step.move(() -> ab.atomCenter(0), 460, 0.15, -2, 2));
            list.add(Step.drag(() -> ab.atomCenter(1), 480, -0.13, 90, 100, 550));
            // Click 1 -> click 0 (shows yellow selection ring + double bond, atom 1 turns green)
            list.add(Step.click(MouseEvent.BUTTON1, 85, 420));
            list.add(Step.move(() -> ab.atomCenter(0), 430, 0.18, 2, -2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 650));
            // Drag 0 -> 2 (atom 0 turns green)
            list.add(Step.drag(() -> ab.atomCenter(2), 460, -0.15, 80, 90, 580));
            // Drag 2 -> 3 (atom 2 turns green)
            list.add(Step.drag(() -> ab.atomCenter(3), 540, 0.13, 80, 90, 650));
            // Try dragging 1 -> 4 across 2-3 (blocked crossing!)
            list.add(Step.move(() -> ab.atomCenter(1), 480, -0.19, 1, 2));
            list.add(Step.drag(() -> ab.atomCenter(4), 560, 0.11, 90, 160, 850));
            // Drag 3 -> 5 (atom 3 turns green)
            list.add(Step.move(() -> ab.atomCenter(3), 470, 0.16, -2, -1));
            list.add(Step.drag(() -> ab.atomCenter(5), 460, -0.14, 80, 90, 550));
            // Double bond 5 -> 4 -> 5 (solves board!)
            list.add(Step.drag(() -> ab.atomCenter(4), 450, 0.15, 80, 90, 480));
            list.add(Step.drag(() -> ab.atomCenter(5), 450, -0.15, 80, 90, 2200));
        } else {
            PipesBoard pb = (PipesBoard) demoBoard;
            list.add(Step.waitStep(750));
            // (0,1): 2 left clicks (3 -> 6 -> 12), water enters
            list.add(Step.move(() -> pb.cellCenter(0, 1), 460, 0.16, 2, -2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 460));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 700));
            // (1,1): 1 left click (9 -> 3), water flows
            list.add(Step.move(() -> pb.cellCenter(1, 1), 420, -0.18, -3, 2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 700));
            // (1,2): 1 left click (5 -> 10), water flows
            list.add(Step.move(() -> pb.cellCenter(1, 2), 410, 0.16, 2, 2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 700));
            // (1,3): 2 left clicks (7 -> 14 -> 13), water enters T-junction then fills top target flask!
            list.add(Step.move(() -> pb.cellCenter(1, 3), 430, -0.16, -2, -2));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 550));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 780));
            // (2,3): 1 left click (10 -> 5), water fills bottom target flask & solves!
            list.add(Step.move(() -> pb.cellCenter(2, 3), 420, 0.17, 2, 1));
            list.add(Step.click(MouseEvent.BUTTON1, 85, 2200));
        }
        return list;
    }

    private void stepSimulation(int dt) {
        syncBoardBounds();
        updateRipples(dt);

        if (steps.isEmpty()) return;

        elapsedMs += dt;
        stepElapsedMs += dt;

        while (stepIndex < steps.size()) {
            Step step = steps.get(stepIndex);
            if (!stepStarted) {
                beginStep(step);
            }
            updateStep(step);

            if (stepElapsedMs >= step.durationMs) {
                finishStep(step);
                int overflow = stepElapsedMs - step.durationMs;
                stepIndex++;
                stepElapsedMs = overflow;
                stepStarted = false;
                stepActionFired = false;
                stepReleased = false;
            } else {
                break;
            }
        }

        if (stepIndex >= steps.size() || elapsedMs >= totalDurationMs) {
            if (!unlocked) {
                unlocked = true;
                okButton.setEnabled(true);
                okButton.setBg(new Color(67, 160, 71));
            }
            resetPlayback();
        }
    }

    private void beginStep(Step step) {
        stepStarted = true;
        stepActionFired = false;
        stepReleased = false;
        if (step.type == StepType.MOVE || step.type == StepType.DRAG) {
            moveStartX = cursorX;
            moveStartY = cursorY;
            Point target = step.target.get();
            moveEndX = target.x + step.offsetX;
            moveEndY = target.y + step.offsetY;
        }
    }

    private void updateStep(Step step) {
        if (step.type == StepType.MOVE) {
            double u = Math.min(1.0, (double) stepElapsedMs / step.durationMs);
            evaluateHumanCurve(u, step.curveSign);
        } else if (step.type == StepType.CLICK) {
            if (!stepActionFired) {
                stepActionFired = true;
                cursorPressed = true;
                pressedButton = step.button;
                spawnRipple(cursorX, cursorY, step.button);
                dispatchMouse(MouseEvent.MOUSE_PRESSED, step.button);
            }
            if (!stepReleased && stepElapsedMs >= step.holdMs) {
                stepReleased = true;
                cursorPressed = false;
                dispatchMouse(MouseEvent.MOUSE_RELEASED, step.button);
            }
        } else if (step.type == StepType.DRAG) {
            if (!stepActionFired) {
                stepActionFired = true;
                cursorPressed = true;
                pressedButton = MouseEvent.BUTTON1;
                spawnRipple(cursorX, cursorY, MouseEvent.BUTTON1);
                dispatchMouse(MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1);
            }
            int moveStart = step.holdMs;
            int moveEnd = step.holdMs + step.moveMs;
            if (stepElapsedMs >= moveStart && !stepReleased) {
                double u = Math.min(1.0, (double) (stepElapsedMs - moveStart) / Math.max(1, step.moveMs));
                evaluateHumanCurve(u, step.curveSign);
                dispatchMouse(MouseEvent.MOUSE_DRAGGED, MouseEvent.BUTTON1);
            }
            if (!stepReleased && stepElapsedMs >= moveEnd + step.releaseDelayMs) {
                stepReleased = true;
                cursorPressed = false;
                spawnRipple(cursorX, cursorY, MouseEvent.BUTTON1);
                dispatchMouse(MouseEvent.MOUSE_RELEASED, MouseEvent.BUTTON1);
            }
        }
    }

    private void finishStep(Step step) {
        if (step.type == StepType.MOVE) {
            cursorX = moveEndX;
            cursorY = moveEndY;
        } else if (step.type == StepType.CLICK && !stepReleased) {
            stepReleased = true;
            cursorPressed = false;
            dispatchMouse(MouseEvent.MOUSE_RELEASED, step.button);
        } else if (step.type == StepType.DRAG && !stepReleased) {
            cursorX = moveEndX;
            cursorY = moveEndY;
            dispatchMouse(MouseEvent.MOUSE_DRAGGED, MouseEvent.BUTTON1);
            stepReleased = true;
            cursorPressed = false;
            spawnRipple(cursorX, cursorY, MouseEvent.BUTTON1);
            dispatchMouse(MouseEvent.MOUSE_RELEASED, MouseEvent.BUTTON1);
        }
    }

    // HUMAN-LIKE CURVED TRAJECTORY: MINIMUM-JERK EASING + ASYMMETRIC WRIST ARC + SUBTLE OVERSHOOT
    private void evaluateHumanCurve(double u, double curveSign) {
        double s = u * u * u * (10.0 - 15.0 * u + 6.0 * u * u);

        double dx = moveEndX - moveStartX;
        double dy = moveEndY - moveStartY;
        double dist = Math.hypot(dx, dy);
        if (dist < 1.0) {
            cursorX = moveEndX;
            cursorY = moveEndY;
            return;
        }

        double nx = -dy / dist;
        double ny = dx / dist;
        double arc = Math.max(-36.0, Math.min(36.0, dist * curveSign));
        double ctrlX = moveStartX + dx * 0.56 + nx * arc;
        double ctrlY = moveStartY + dy * 0.56 + ny * arc;

        double inv = 1.0 - s;
        double bx = inv * inv * moveStartX + 2.0 * inv * s * ctrlX + s * s * moveEndX;
        double by = inv * inv * moveStartY + 2.0 * inv * s * ctrlY + s * s * moveEndY;

        // TINY WRIST OVERSHOOT ON LONGER SWEEPS THAT SETTLES SMOOTHLY AT u = 1
        if (dist > 85.0) {
            double overshoot = Math.sin(u * Math.PI) * u * u * (1.0 - u) * Math.min(10.0, dist * 0.045);
            bx += (dx / dist) * overshoot;
            by += (dy / dist) * overshoot;
        }

        cursorX = bx;
        cursorY = by;
    }

    private void dispatchMouse(int eventId, int button) {
        if (demoBoard == null) return;
        int modifiers = 0;
        if (eventId == MouseEvent.MOUSE_PRESSED || eventId == MouseEvent.MOUSE_DRAGGED) {
            modifiers = (button == MouseEvent.BUTTON3)
                    ? MouseEvent.BUTTON3_DOWN_MASK
                    : MouseEvent.BUTTON1_DOWN_MASK;
        }
        int btn = (eventId == MouseEvent.MOUSE_DRAGGED) ? MouseEvent.NOBUTTON : button;
        int clickCount = (eventId == MouseEvent.MOUSE_DRAGGED) ? 0 : 1;
        MouseEvent ev = new MouseEvent(
                demoBoard,
                eventId,
                System.currentTimeMillis(),
                modifiers,
                (int) Math.round(cursorX),
                (int) Math.round(cursorY),
                clickCount,
                false,
                btn
        );
        demoBoard.dispatchEvent(ev);
    }

    private void spawnRipple(double x, double y, int button) {
        ripples.add(new ClickRipple(x, y, button == MouseEvent.BUTTON3));
    }

    private void updateRipples(int dt) {
        Iterator<ClickRipple> it = ripples.iterator();
        while (it.hasNext()) {
            ClickRipple r = it.next();
            r.ageMs += dt;
            if (r.ageMs >= ClickRipple.LIFETIME_MS) {
                it.remove();
            }
        }
    }

    private class VideoCanvas extends JComponent {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                g.dispose();
                return;
            }

            syncBoardBounds();

            // CLEAN DARK FRAME MATCHING THE APP THEME
            g.setColor(new Color(37, 44, 58));
            g.fill(new RoundRectangle2D.Double(0, 0, w, h, 20, 20));
            g.setColor(new Color(23, 26, 33));
            g.fill(new RoundRectangle2D.Double(4, 4, w - 8, h - 8, 17, 17));

            // REAL GAME BOARD RENDERED 1:1 DIRECTLY (AVOIDS SHARED DOUBLE-BUFFER GHOSTING / WHITE BG)
            int sx = STAGE_PAD;
            int sy = STAGE_PAD;
            if (demoBoard != null) {
                Graphics2D bg = (Graphics2D) g.create(sx, sy, demoBoard.getWidth(), demoBoard.getHeight());
                demoBoard.paintBoard(bg);
                bg.dispose();
            }

            // CLICK RIPPLES OVER BOARD
            for (ClickRipple ripple : ripples) {
                drawRipple(g, sx + ripple.x, sy + ripple.y, ripple);
            }

            // HUMAN CURSOR
            drawCursor(g, sx + cursorX, sy + cursorY);

            // MINIMAL SEEK BAR AT BOTTOM OF PLAYER
            int barX = 22;
            int barY = h - 18;
            int timeWidth = 92;
            int barW = Math.max(40, w - barX * 2 - timeWidth);
            double progress = Math.min(1.0, (double) elapsedMs / Math.max(1, totalDurationMs));

            g.setColor(new Color(37, 44, 58));
            g.fill(new RoundRectangle2D.Double(barX, barY, barW, 6, 6, 6));
            g.setColor(unlocked ? new Color(67, 160, 71) : new Color(108, 140, 255));
            g.fill(new RoundRectangle2D.Double(barX, barY, Math.max(6, barW * progress), 6, 6, 6));

            g.setFont(new Font("Comic Sans MS", Font.BOLD, 12));
            g.setColor(new Color(140, 146, 165));
            String ts = String.format("00:%02d / 00:%02d", elapsedMs / 1000, (totalDurationMs + 500) / 1000);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(ts, w - barX - fm.stringWidth(ts), barY + 7);

            g.dispose();
        }
    }

    private void drawRipple(Graphics2D g, double x, double y, ClickRipple ripple) {
        double p = Math.min(1.0, (double) ripple.ageMs / ClickRipple.LIFETIME_MS);
        double eased = 1.0 - Math.pow(1.0 - p, 3);
        double radius = 6.0 + 24.0 * eased;
        int alpha = (int) (235 * (1.0 - p));

        Color ringColor = ripple.rightClick
                ? new Color(255, 214, 102, Math.max(0, alpha))
                : new Color(215, 228, 255, Math.max(0, alpha));

        g.setStroke(new BasicStroke(2.8f));
        g.setColor(ringColor);
        g.draw(new Ellipse2D.Double(x - radius, y - radius, radius * 2, radius * 2));

        // SUBTLE INNER FLASH AT MOMENT OF PRESS
        if (p < 0.40) {
            int dotAlpha = (int) (175 * (1.0 - p / 0.40));
            g.setColor(ripple.rightClick
                    ? new Color(255, 214, 102, Math.max(0, dotAlpha))
                    : new Color(241, 243, 248, Math.max(0, dotAlpha)));
            g.fill(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
        }

        // SMALL RIGHT-CLICK HINT BADGE SO RIGHT-CLICK ROTATION IS CLEAR
        if (ripple.rightClick) {
            int badgeAlpha = (int) (220 * (1.0 - p));
            double lift = 14.0 + 14.0 * eased;
            g.setFont(new Font("Comic Sans MS", Font.BOLD, 11));
            FontMetrics fm = g.getFontMetrics();
            String label = "Right Click";
            int tw = fm.stringWidth(label);
            int bx = (int) Math.round(x - tw / 2.0 - 6);
            int by = (int) Math.round(y - lift - 14);
            g.setColor(new Color(23, 26, 33, Math.max(0, badgeAlpha)));
            g.fill(new RoundRectangle2D.Double(bx, by, tw + 12, 18, 8, 8));
            g.setColor(new Color(255, 214, 102, Math.max(0, badgeAlpha)));
            g.drawString(label, bx + 6, by + 13);
        }
    }

    private void drawCursor(Graphics2D g0, double x, double y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.translate(x, y);

        if (cursorPressed) {
            // CONTACT DOT UNDER POINTER TIP WHILE PRESSED
            g.setColor(pressedButton == MouseEvent.BUTTON3
                    ? new Color(255, 214, 102, 170)
                    : new Color(108, 140, 255, 170));
            g.fill(new Ellipse2D.Double(-5.5, -5.5, 11, 11));
            g.translate(1.2, 1.5);
            g.scale(0.90, 0.90);
        }

        Path2D arrow = new Path2D.Double();
        arrow.moveTo(0, 0);
        arrow.lineTo(0, 19);
        arrow.lineTo(5.2, 14.5);
        arrow.lineTo(9.2, 22);
        arrow.lineTo(12.2, 20.5);
        arrow.lineTo(8.2, 13.2);
        arrow.lineTo(14.5, 13.2);
        arrow.closePath();

        // SOFT DROP SHADOW
        Graphics2D shadow = (Graphics2D) g.create();
        shadow.translate(2.0, 3.0);
        shadow.setColor(new Color(0, 0, 0, 95));
        shadow.fill(arrow);
        shadow.dispose();

        // POINTER BODY
        g.setColor(new Color(241, 243, 248));
        g.fill(arrow);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(13, 14, 17));
        g.draw(arrow);

        g.dispose();
    }

    private enum StepType {
        WAIT, MOVE, CLICK, DRAG
    }

    private static class Step {
        final StepType type;
        final Supplier<Point> target;
        final int durationMs;
        final int holdMs;
        final int moveMs;
        final int releaseDelayMs;
        final int button;
        final double curveSign;
        final int offsetX;
        final int offsetY;

        private Step(StepType type, Supplier<Point> target, int durationMs, int holdMs, int moveMs,
                     int releaseDelayMs, int button, double curveSign, int offsetX, int offsetY) {
            this.type = type;
            this.target = target;
            this.durationMs = durationMs;
            this.holdMs = holdMs;
            this.moveMs = moveMs;
            this.releaseDelayMs = releaseDelayMs;
            this.button = button;
            this.curveSign = curveSign;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
        }

        static Step waitStep(int ms) {
            return new Step(StepType.WAIT, null, ms, 0, 0, 0, 0, 0, 0, 0);
        }

        static Step move(Supplier<Point> target, int ms, double curveSign, int offsetX, int offsetY) {
            return new Step(StepType.MOVE, target, ms, 0, ms, 0, 0, curveSign, offsetX, offsetY);
        }

        static Step click(int button, int holdMs, int afterWaitMs) {
            return new Step(StepType.CLICK, null, holdMs + afterWaitMs, holdMs, 0, 0, button, 0, 0, 0);
        }

        static Step drag(Supplier<Point> toTarget, int moveMs, double curveSign,
                         int holdBeforeMs, int holdEndMs, int afterWaitMs) {
            int total = holdBeforeMs + moveMs + holdEndMs + afterWaitMs;
            return new Step(StepType.DRAG, toTarget, total, holdBeforeMs, moveMs, holdEndMs,
                    MouseEvent.BUTTON1, curveSign, 0, 0);
        }
    }

    private static class ClickRipple {
        static final int LIFETIME_MS = 560;
        final double x;
        final double y;
        final boolean rightClick;
        int ageMs;

        ClickRipple(double x, double y, boolean rightClick) {
            this.x = x;
            this.y = y;
            this.rightClick = rightClick;
        }
    }
}
