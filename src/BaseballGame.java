import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.Random;

/**
 * BaseballGame - Swing 기반 타이밍 타격 야구 게임.
 *
 * 규칙 요약
 *  - 투수가 자동으로 공을 던집니다. 공이 홈플레이트 근처에 올 때 Space 로 스윙하세요.
 *  - 타이밍과 코스 정확도에 따라 헛스윙 / 파울 / 인플레이 아웃 / 안타 / 홈런이 결정됩니다.
 *  - 스윙하지 않은 공은 스트라이크존 통과 여부로 스트라이크/볼이 판정됩니다.
 *  - 3스트라이크 = 삼진 아웃, 4볼 = 볼넷(출루), 3아웃 = 이닝 종료.
 *  - 9이닝 동안 득점한 총점이 최종 점수입니다. 게임오버 후 R 로 재시작.
 *
 * 실행:  javac BaseballGame.java  &&  java BaseballGame
 */
public class BaseballGame extends JFrame {

    public BaseballGame() {
        setTitle("타이밍 야구 - Timing Baseball");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setResizable(false);
        add(new GamePanel());
        pack();
        setLocationRelativeTo(null);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new BaseballGame().setVisible(true));
    }
}

/**
 * 게임 로직과 렌더링을 모두 담당하는 패널.
 * 60FPS 타이머로 갱신하며, 키 입력(Space=스윙, R=재시작)을 처리한다.
 */
class GamePanel extends JPanel implements ActionListener, KeyListener {

    // ---- 화면/레이아웃 상수 ----
    static final int W = 720, H = 760;
    static final int MOUND_X = W / 2, MOUND_Y = 170;   // 투수가 공을 놓는 위치
    static final int PLATE_X = W / 2, PLATE_Y = 600;    // 홈플레이트(타격 지점)
    static final int ZONE_HALF = 78;                    // 스트라이크존 가로 반폭
    static final int CONTACT_WINDOW = 42;               // 타이밍 허용 오차(픽셀)

    // ---- 게임 단계 ----
    enum Phase { READY, PITCHING, RESULT, GAMEOVER }
    Phase phase = Phase.READY;

    // ---- 공 상태 ----
    double ballX, ballY;       // 현재 위치
    double pitchTargetX;       // 플레이트에서의 목표 가로 위치
    double speed;              // 프레임당 낙하 속도
    boolean ballInZone;        // 목표가 스트라이크존 안인지
    boolean swung;             // 이번 투구에 스윙했는지

    // ---- 스윙 애니메이션 ----
    int swingAnim = 0;         // 남은 프레임 수(0이면 비활성)

    // ---- 카운트/스코어 ----
    int strikes, balls, outs;
    int inning = 1;
    int score = 0;
    boolean[] base = new boolean[4]; // base[1..3] = 1·2·3루 주자 여부

    // ---- 결과 표시 ----
    String resultText = "";
    Color resultColor = Color.WHITE;
    int resultTimer = 0;       // 결과 화면 유지 프레임
    int readyTimer = 0;        // 다음 투구까지 대기 프레임

    final Random rng = new Random();
    final Timer timer;

    GamePanel() {
        setPreferredSize(new Dimension(W, H));
        setBackground(new Color(28, 32, 38));
        setFocusable(true);
        addKeyListener(this);
        // 마우스 클릭으로도 스윙 가능 + 클릭 시 포커스 확보
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                swing();
            }
        });
        timer = new Timer(1000 / 60, this);
        timer.start();
        readyTimer = 60; // 시작 1초 뒤 첫 투구
    }

    @Override
    public void addNotify() {
        super.addNotify();
        requestFocusInWindow(); // 패널이 화면에 붙을 때 키 입력 포커스 확보
    }

    // =====================================================================
    //  게임 루프
    // =====================================================================
    @Override
    public void actionPerformed(ActionEvent e) {
        update();
        repaint();
    }

    void update() {
        if (swingAnim > 0) swingAnim--;

        switch (phase) {
            case READY:
                if (--readyTimer <= 0) startPitch();
                break;

            case PITCHING:
                ballY += speed;
                double progress = (ballY - MOUND_Y) / (PLATE_Y - MOUND_Y);
                // 살짝 휘어 들어오도록 가로 위치 보간
                ballX = MOUND_X + (pitchTargetX - MOUND_X) * easeIn(clamp(progress, 0, 1));
                // 스윙 없이 플레이트를 충분히 지나치면 판정
                if (ballY > PLATE_Y + CONTACT_WINDOW + 6 && !swung) {
                    if (ballInZone) registerStrike("스트라이크!", new Color(255, 196, 64));
                    else registerBall();
                }
                break;

            case RESULT:
                if (--resultTimer <= 0) {
                    if (inning > 9) phase = Phase.GAMEOVER;
                    else { phase = Phase.READY; readyTimer = 36; }
                }
                break;

            case GAMEOVER:
                break;
        }
    }

    // =====================================================================
    //  투구 시작
    // =====================================================================
    void startPitch() {
        phase = Phase.PITCHING;
        swung = false;
        ballY = MOUND_Y;
        ballX = MOUND_X;
        // 약 65% 확률로 스트라이크존을 향하도록
        if (rng.nextDouble() < 0.65) {
            pitchTargetX = PLATE_X + (rng.nextDouble() * 2 - 1) * (ZONE_HALF - 12);
            ballInZone = true;
        } else {
            int dir = rng.nextBoolean() ? 1 : -1;
            pitchTargetX = PLATE_X + dir * (ZONE_HALF + 18 + rng.nextInt(40));
            ballInZone = false;
        }
        speed = 6.2 + rng.nextDouble() * 3.4; // 구속 변화
    }

    // =====================================================================
    //  스윙 처리
    // =====================================================================
    void swing() {
        if (phase != Phase.PITCHING || swung) return;
        swung = true;
        swingAnim = 9;

        double timingError = Math.abs(ballY - PLATE_Y);
        if (timingError > CONTACT_WINDOW) {
            registerStrike("헛스윙!", new Color(255, 110, 110));
            return;
        }

        // 컨택 품질 계산: 타이밍 70% + 코스 30% + 약간의 운
        double timingQ = 1.0 - timingError / CONTACT_WINDOW;
        double locErr = Math.abs(pitchTargetX - PLATE_X);
        double locQ = clamp(1.0 - locErr / (ZONE_HALF + 40), 0, 1);
        double quality = 0.7 * timingQ + 0.3 * locQ + (rng.nextDouble() - 0.5) * 0.08;
        quality = clamp(quality, 0, 1);

        if (quality > 0.88) {
            registerHomeRun();
        } else if (quality > 0.68) {
            int bases = quality > 0.82 ? 2 : 1;          // 2루타 또는 안타
            if (quality > 0.86 && rng.nextDouble() < 0.3) bases = 3; // 가끔 3루타
            registerHit(bases);
        } else if (quality > 0.45) {
            registerFoul();
        } else {
            registerInPlayOut();
        }
    }

    // =====================================================================
    //  판정 헬퍼
    // =====================================================================
    void registerStrike(String text, Color c) {
        strikes++;
        if (strikes >= 3) {
            showResult("삼진 아웃!", new Color(255, 110, 110));
            addOut();
            newBatter();
        } else {
            showResult(text, c);
            toResult();
        }
    }

    void registerBall() {
        balls++;
        if (balls >= 4) {
            int r = walkAdvance();
            showResult(r > 0 ? "볼넷! " + r + "점" : "볼넷 출루!", new Color(120, 200, 255));
            newBatter();
        } else {
            showResult("볼", new Color(120, 200, 255));
            toResult();
        }
    }

    void registerFoul() {
        if (strikes < 2) strikes++; // 2스트라이크에서는 파울로 아웃되지 않음
        showResult("파울", new Color(220, 220, 220));
        toResult();
    }

    void registerInPlayOut() {
        String[] kinds = {"땅볼 아웃", "뜬공 아웃", "직선타 아웃"};
        showResult(kinds[rng.nextInt(kinds.length)], new Color(200, 200, 200));
        addOut();
        newBatter();
    }

    void registerHit(int bases) {
        int runs = advanceRunners(bases);
        String name = bases == 1 ? "안타!" : bases == 2 ? "2루타!" : "3루타!";
        showResult(runs > 0 ? name + " " + runs + "점" : name, new Color(120, 255, 150));
        newBatter();
    }

    void registerHomeRun() {
        int runs = advanceRunners(4);
        showResult("홈런!! " + runs + "점", new Color(255, 215, 90));
        newBatter();
    }

    /** 안타/홈런 시 주자 진루. bases=4 는 홈런(타자 포함 전원 득점). 득점 수 반환. */
    int advanceRunners(int bases) {
        boolean[] nb = new boolean[4];
        int runs = 0;
        for (int pos = 3; pos >= 1; pos--) {
            if (base[pos]) {
                int np = pos + bases;
                if (np > 3) runs++;
                else nb[np] = true;
            }
        }
        if (bases >= 4) runs++;        // 홈런 타자 득점
        else nb[bases] = true;         // 타자 출루(1~3루)
        base = nb;
        score += runs;
        return runs;
    }

    /** 볼넷 시 강제 진루 처리. 득점 수 반환. */
    int walkAdvance() {
        boolean r1 = base[1], r2 = base[2], r3 = base[3];
        int runs = 0;
        if (r1 && r2 && r3) runs++;            // 만루 → 밀어내기 득점
        base[3] = (r1 && r2) ? true : r3;      // 2루 주자 강제 진루
        base[2] = r1 ? true : r2;              // 1루 주자 강제 진루
        base[1] = true;                        // 타자 1루
        score += runs;
        return runs;
    }

    void addOut() {
        outs++;
        if (outs >= 3) {
            outs = 0;
            base = new boolean[4];
            inning++;
        }
    }

    void newBatter() {
        strikes = 0;
        balls = 0;
        toResult();
    }

    void toResult() {
        phase = Phase.RESULT;
        resultTimer = 66; // 약 1.1초
    }

    void showResult(String text, Color c) {
        resultText = text;
        resultColor = c;
    }

    void restart() {
        strikes = balls = outs = 0;
        inning = 1;
        score = 0;
        base = new boolean[4];
        resultText = "";
        phase = Phase.READY;
        readyTimer = 48;
    }

    // =====================================================================
    //  렌더링
    // =====================================================================
    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        drawField(g);
        drawStrikeZone(g);
        drawBatter(g);
        if (phase == Phase.PITCHING || (phase == Phase.RESULT && ballY > MOUND_Y)) drawBall(g);
        drawScoreboard(g);
        drawResult(g);
        drawHint(g);
    }

    void drawField(Graphics2D g) {
        // 잔디
        g.setColor(new Color(34, 110, 56));
        g.fillRect(0, 90, W, H - 90);
        // 외야 라인(부채꼴 느낌)
        g.setColor(new Color(30, 98, 50));
        g.fillOval(-160, 40, W + 320, 360);

        // 내야 흙 다이아몬드
        int cx = PLATE_X, cy = PLATE_Y - 6, d = 150;
        Path2D dia = new Path2D.Double();
        dia.moveTo(cx, cy);                 // 홈
        dia.lineTo(cx + d, cy - d);         // 1루
        dia.lineTo(cx, cy - 2 * d);         // 2루
        dia.lineTo(cx - d, cy - d);         // 3루
        dia.closePath();
        g.setColor(new Color(178, 132, 86));
        g.fill(dia);
        g.setColor(new Color(150, 108, 66));
        g.setStroke(new BasicStroke(3));
        g.draw(dia);

        // 베이스
        drawBase(g, cx + d, cy - d, base[1]);       // 1루
        drawBase(g, cx, cy - 2 * d, base[2]);       // 2루
        drawBase(g, cx - d, cy - d, base[3]);       // 3루
        // 홈플레이트
        g.setColor(Color.WHITE);
        g.fill(new Rectangle(cx - 9, cy - 9, 18, 18));

        // 투수 마운드
        g.setColor(new Color(178, 132, 86));
        g.fillOval(MOUND_X - 34, MOUND_Y - 24, 68, 48);
        g.setColor(new Color(225, 225, 225));
        g.fillRect(MOUND_X - 16, MOUND_Y - 2, 32, 6);
    }

    void drawBase(Graphics2D g, int x, int y, boolean runner) {
        AffineTransform old = g.getTransform();
        g.translate(x, y);
        g.rotate(Math.PI / 4);
        g.setColor(Color.WHITE);
        g.fillRect(-11, -11, 22, 22);
        g.setTransform(old);
        if (runner) {
            g.setColor(new Color(255, 90, 90));
            g.fillOval(x - 9, y - 9, 18, 18);
        }
    }

    void drawStrikeZone(Graphics2D g) {
        int x = PLATE_X - ZONE_HALF, y = PLATE_Y - 96, w = ZONE_HALF * 2, h = 92;
        g.setColor(new Color(255, 255, 255, 60));
        g.setStroke(new BasicStroke(2));
        g.drawRect(x, y, w, h);
        // 컨택 라인(스윙 타이밍의 중심)
        g.setColor(new Color(255, 255, 255, 110));
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                0, new float[]{6, 6}, 0));
        g.drawLine(PLATE_X - ZONE_HALF - 8, PLATE_Y, PLATE_X + ZONE_HALF + 8, PLATE_Y);
    }

    void drawBatter(Graphics2D g) {
        int bx = PLATE_X - ZONE_HALF - 40, by = PLATE_Y - 30;
        // 몸
        g.setColor(new Color(40, 60, 120));
        g.fillRoundRect(bx - 10, by - 36, 22, 50, 10, 10);
        // 머리
        g.setColor(new Color(235, 200, 165));
        g.fillOval(bx - 9, by - 58, 20, 20);
        // 헬멧
        g.setColor(new Color(30, 45, 95));
        g.fillArc(bx - 11, by - 60, 24, 20, 20, 160);

        // 배트(스윙 애니메이션)
        g.setColor(new Color(190, 140, 80));
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double a;
        if (swingAnim > 0) a = -Math.PI / 2 + (9 - swingAnim) / 9.0 * (Math.PI * 1.05);
        else a = -Math.PI / 2.2;
        int px = bx + 6, py = by - 20;
        int ex = px + (int) (Math.cos(a) * 58);
        int ey = py + (int) (Math.sin(a) * 58);
        g.drawLine(px, py, ex, ey);
    }

    void drawBall(Graphics2D g) {
        // 다가올수록 커지는 효과
        double progress = clamp((ballY - MOUND_Y) / (PLATE_Y - MOUND_Y), 0, 1);
        int r = (int) (7 + progress * 8);
        g.setColor(new Color(0, 0, 0, 60));
        g.fillOval((int) ballX - r + 3, (int) ballY - r + 5, r * 2, r * 2);
        g.setColor(Color.WHITE);
        g.fillOval((int) ballX - r, (int) ballY - r, r * 2, r * 2);
        g.setColor(new Color(200, 60, 60));
        g.setStroke(new BasicStroke(1.5f));
        g.drawArc((int) ballX - r + 2, (int) ballY - r, r * 2 - 4, r * 2, 60, 120);
        g.drawArc((int) ballX - r + 2, (int) ballY - r, r * 2 - 4, r * 2, 240, 120);
    }

    void drawScoreboard(Graphics2D g) {
        g.setColor(new Color(18, 22, 28));
        g.fillRect(0, 0, W, 90);
        g.setColor(new Color(60, 70, 80));
        g.fillRect(0, 88, W, 2);

        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.setColor(Color.WHITE);
        String inn = inning > 9 ? "경기 종료" : inning + "회";
        g.drawString(inn, 24, 38);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.setColor(new Color(255, 215, 90));
        g.drawString("득점 " + score, 24, 74);

        // S / B / O 표시등
        drawCount(g, 300, 28, "S", strikes, 3, new Color(255, 196, 64));
        drawCount(g, 300, 50, "B", balls, 4, new Color(120, 200, 255));
        drawCount(g, 300, 72, "O", outs, 3, new Color(255, 110, 110));
    }

    void drawCount(Graphics2D g, int x, int y, String label, int n, int max, Color on) {
        g.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.setColor(Color.WHITE);
        g.drawString(label, x, y + 5);
        for (int i = 0; i < max; i++) {
            g.setColor(i < n ? on : new Color(70, 78, 88));
            g.fillOval(x + 24 + i * 22, y - 9, 15, 15);
        }
    }

    void drawResult(Graphics2D g) {
        if ((phase == Phase.RESULT || (phase == Phase.READY && readyTimer > 12))
                && !resultText.isEmpty()) {
            g.setFont(new Font("SansSerif", Font.BOLD, 46));
            FontMetrics fm = g.getFontMetrics();
            int tw = fm.stringWidth(resultText);
            int x = (W - tw) / 2, y = 340;
            g.setColor(new Color(0, 0, 0, 150));
            g.fillRoundRect(x - 26, y - 48, tw + 52, 72, 18, 18);
            g.setColor(resultColor);
            g.drawString(resultText, x, y);
        }
    }

    void drawHint(Graphics2D g) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 16));
        if (phase == Phase.GAMEOVER) {
            g.setFont(new Font("SansSerif", Font.BOLD, 44));
            String s = "경기 종료!";
            FontMetrics fm = g.getFontMetrics();
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(0, 300, W, 160);
            g.setColor(Color.WHITE);
            g.drawString(s, (W - fm.stringWidth(s)) / 2, 360);
            g.setFont(new Font("SansSerif", Font.BOLD, 30));
            String s2 = "최종 득점 " + score + "점";
            fm = g.getFontMetrics();
            g.setColor(new Color(255, 215, 90));
            g.drawString(s2, (W - fm.stringWidth(s2)) / 2, 408);
            g.setFont(new Font("SansSerif", Font.PLAIN, 18));
            String s3 = "R 키로 다시 시작";
            fm = g.getFontMetrics();
            g.setColor(new Color(210, 210, 210));
            g.drawString(s3, (W - fm.stringWidth(s3)) / 2, 444);
        } else {
            g.setColor(new Color(210, 210, 210));
            g.drawString("Space: 스윙    R: 재시작", 24, H - 20);
        }
    }

    // =====================================================================
    //  입력
    // =====================================================================
    @Override public void keyPressed(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.VK_SPACE) swing();
        else if (k == KeyEvent.VK_R) restart();
    }
    @Override public void keyReleased(KeyEvent e) {}
    @Override public void keyTyped(KeyEvent e) {}

    // ---- 유틸 ----
    static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
    static double easeIn(double t) { return t * t; }
}
