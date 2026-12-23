package com.gamecenter.app.tetris;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * 现代 Guideline 俄罗斯方块纯 Java 核心引擎（零 Android 依赖，100% 可单测）。
 *
 * <p>完整实现：
 * <ul>
 *   <li>7-Bag 公平随机生成器（支持固定 Random 种子以便确定性测试）</li>
 *   <li>标准 SRS 顺时针/逆时针 5-tap Wall Kick（J/L/S/T/Z 与 I 独立偏移表）</li>
 *   <li>Hold 暂存槽（每回合限用一次）与 4+ 预览队列</li>
 *   <li>幽灵落点（Ghost Piece）计算</li>
 *   <li>Guideline Lock Delay（500ms）与最多 15 次移动/旋转重置上限（防无限拖延）</li>
 *   <li>T-Spin（三角判定）、Tetris（4 行）、Back-to-Back（1.5×）、Combo、Perfect Clear 与软/硬降加分</li>
 * </ul>
 */
public class TetrisEngine {

    public static final int COLS = 10;
    public static final int ROWS = 20;

    public static final int PIECE_I = 0;
    public static final int PIECE_O = 1;
    public static final int PIECE_T = 2;
    public static final int PIECE_L = 3;
    public static final int PIECE_J = 4;
    public static final int PIECE_S = 5;
    public static final int PIECE_Z = 6;
    public static final int PIECE_COUNT = 7;

    public static final int NEXT_PREVIEW_SIZE = 4;
    public static final long LOCK_DELAY_MS = 500L;
    public static final int MAX_LOCK_RESETS = 15;

    public static final int SOFT_DROP_POINTS_PER_CELL = 1;
    public static final int HARD_DROP_POINTS_PER_CELL = 2;

    /** 单/双/三/四行基础分（未乘等级）。 */
    private static final int[] LINE_BASE_SCORES = {0, 100, 300, 500, 800};
    /** T-Spin 0/1/2/3 行基础分（未乘等级）。 */
    private static final int[] TSPIN_BASE_SCORES = {400, 800, 1200, 1600};

    /**
     * 7 种方块的 4 个旋转态（[piece][rot][blockIndex][col, row]），基于 SRS 坐标。
     */
    private static final int[][][][] SHAPES = {
            // I
            {
                    {{0, 1}, {1, 1}, {2, 1}, {3, 1}},
                    {{2, 0}, {2, 1}, {2, 2}, {2, 3}},
                    {{0, 2}, {1, 2}, {2, 2}, {3, 2}},
                    {{1, 0}, {1, 1}, {1, 2}, {1, 3}}
            },
            // O
            {
                    {{1, 0}, {2, 0}, {1, 1}, {2, 1}},
                    {{1, 0}, {2, 0}, {1, 1}, {2, 1}},
                    {{1, 0}, {2, 0}, {1, 1}, {2, 1}},
                    {{1, 0}, {2, 0}, {1, 1}, {2, 1}}
            },
            // T
            {
                    {{1, 0}, {0, 1}, {1, 1}, {2, 1}},
                    {{1, 0}, {1, 1}, {2, 1}, {1, 2}},
                    {{0, 1}, {1, 1}, {2, 1}, {1, 2}},
                    {{1, 0}, {0, 1}, {1, 1}, {1, 2}}
            },
            // L
            {
                    {{2, 0}, {0, 1}, {1, 1}, {2, 1}},
                    {{1, 0}, {1, 1}, {1, 2}, {2, 2}},
                    {{0, 1}, {1, 1}, {2, 1}, {0, 2}},
                    {{0, 0}, {1, 0}, {1, 1}, {1, 2}}
            },
            // J
            {
                    {{0, 0}, {0, 1}, {1, 1}, {2, 1}},
                    {{1, 0}, {2, 0}, {1, 1}, {1, 2}},
                    {{0, 1}, {1, 1}, {2, 1}, {2, 2}},
                    {{1, 0}, {1, 1}, {0, 2}, {1, 2}}
            },
            // S
            {
                    {{1, 0}, {2, 0}, {0, 1}, {1, 1}},
                    {{1, 0}, {1, 1}, {2, 1}, {2, 2}},
                    {{1, 1}, {2, 1}, {0, 2}, {1, 2}},
                    {{0, 0}, {0, 1}, {1, 1}, {1, 2}}
            },
            // Z
            {
                    {{0, 0}, {1, 0}, {1, 1}, {2, 1}},
                    {{2, 0}, {1, 1}, {2, 1}, {1, 2}},
                    {{0, 1}, {1, 1}, {1, 2}, {2, 2}},
                    {{1, 0}, {0, 1}, {1, 1}, {0, 2}}
            }
    };

    /**
     * J/L/S/T/Z 标准 SRS 踢墙表（y 向下为正，故由数学坐标 y 向上取反得到屏幕坐标）。
     * 索引顺序：0:0->1, 1:1->0, 2:1->2, 3:2->1, 4:2->3, 5:3->2, 6:3->0, 7:0->3。
     */
    private static final int[][][] JLSTZ_KICKS = {
            {{0, 0}, {-1, 0}, {-1, -1}, {0, 2}, {-1, 2}}, // 0 -> 1
            {{0, 0}, {1, 0}, {1, 1}, {0, -2}, {1, -2}},   // 1 -> 0
            {{0, 0}, {1, 0}, {1, 1}, {0, -2}, {1, -2}},   // 1 -> 2
            {{0, 0}, {-1, 0}, {-1, -1}, {0, 2}, {-1, 2}}, // 2 -> 1
            {{0, 0}, {1, 0}, {1, -1}, {0, 2}, {1, 2}},    // 2 -> 3
            {{0, 0}, {-1, 0}, {-1, 1}, {0, -2}, {-1, -2}},// 3 -> 2
            {{0, 0}, {-1, 0}, {-1, 1}, {0, -2}, {-1, -2}},// 3 -> 0
            {{0, 0}, {1, 0}, {1, -1}, {0, 2}, {1, 2}}     // 0 -> 3
    };

    /** I 块标准 SRS 踢墙表（同上 8 组状态转换）。 */
    private static final int[][][] I_KICKS = {
            {{0, 0}, {-2, 0}, {1, 0}, {-2, 1}, {1, -2}},  // 0 -> 1
            {{0, 0}, {2, 0}, {-1, 0}, {2, -1}, {-1, 2}},  // 1 -> 0
            {{0, 0}, {-1, 0}, {2, 0}, {-1, -2}, {2, 1}},  // 1 -> 2
            {{0, 0}, {1, 0}, {-2, 0}, {1, 2}, {-2, -1}},  // 2 -> 1
            {{0, 0}, {2, 0}, {-1, 0}, {2, -1}, {-1, 2}},  // 2 -> 3
            {{0, 0}, {-2, 0}, {1, 0}, {-2, 1}, {1, -2}},  // 3 -> 2
            {{0, 0}, {1, 0}, {-2, 0}, {1, 2}, {-2, -1}},  // 3 -> 0
            {{0, 0}, {-1, 0}, {2, 0}, {-1, -2}, {2, 1}}   // 0 -> 3
    };

    /** 每次锁块结算结果。 */
    public static final class LockResult {
        public final int linesCleared;
        public final boolean tSpin;
        public final boolean backToBack;
        public final boolean perfectClear;
        public final int comboCount;
        public final int scoreDelta;
        public final boolean gameOver;

        public LockResult(int linesCleared, boolean tSpin, boolean backToBack,
                          boolean perfectClear, int comboCount, int scoreDelta, boolean gameOver) {
            this.linesCleared = linesCleared;
            this.tSpin = tSpin;
            this.backToBack = backToBack;
            this.perfectClear = perfectClear;
            this.comboCount = comboCount;
            this.scoreDelta = scoreDelta;
            this.gameOver = gameOver;
        }
    }

    private final Random random;
    private final int[][] board = new int[ROWS][COLS];
    private final Deque<Integer> bag = new ArrayDeque<>();
    private final Deque<Integer> nextQueue = new ArrayDeque<>();

    private int currentPiece = -1;
    private int currentRotation = 0;
    private int pieceX = 3;
    private int pieceY = 0;

    private int holdPiece = -1;
    private boolean holdUsedThisTurn = false;
    private boolean lastActionWasRotation = false;

    private int score = 0;
    private int lines = 0;
    private int level = 1;
    private int combo = 0;
    private boolean backToBackActive = false;
    private boolean gameOver = false;

    // Guideline Lock Delay 状态
    private boolean grounded = false;
    private long lockElapsedMs = 0L;
    private int lockResetCount = 0;

    public TetrisEngine() {
        this(new Random());
    }

    public TetrisEngine(Random random) {
        this.random = random;
        reset();
    }

    public void reset() {
        for (int r = 0; r < ROWS; r++) {
            Arrays.fill(board[r], 0);
        }
        bag.clear();
        nextQueue.clear();
        holdPiece = -1;
        holdUsedThisTurn = false;
        lastActionWasRotation = false;
        score = 0;
        lines = 0;
        level = 1;
        combo = 0;
        backToBackActive = false;
        gameOver = false;
        resetLockTimer();

        for (int i = 0; i < NEXT_PREVIEW_SIZE + 1; i++) {
            nextQueue.addLast(drawFromBag());
        }
        spawnNextPiece();
    }

    private int drawFromBag() {
        if (bag.isEmpty()) {
            List<Integer> fresh = new ArrayList<>(PIECE_COUNT);
            for (int i = 0; i < PIECE_COUNT; i++) {
                fresh.add(i);
            }
            Collections.shuffle(fresh, random);
            bag.addAll(fresh);
        }
        return bag.removeFirst();
    }

    private void spawnNextPiece() {
        int next = nextQueue.removeFirst();
        nextQueue.addLast(drawFromBag());
        spawnPiece(next);
    }

    public void spawnPiece(int piece) {
        currentPiece = piece;
        currentRotation = 0;
        pieceX = 3;
        pieceY = 0;
        holdUsedThisTurn = false;
        lastActionWasRotation = false;
        resetLockTimer();
        if (!isValidPosition(currentPiece, currentRotation, pieceX, pieceY)) {
            gameOver = true;
        } else {
            updateGroundedState();
        }
    }

    private void resetLockTimer() {
        grounded = false;
        lockElapsedMs = 0L;
        lockResetCount = 0;
    }

    private void updateGroundedState() {
        boolean onFloor = !isValidPosition(currentPiece, currentRotation, pieceX, pieceY + 1);
        if (!onFloor) {
            grounded = false;
            lockElapsedMs = 0L;
        } else if (!grounded) {
            grounded = true;
            lockElapsedMs = 0L;
        }
    }

    private void onSuccessfulManipulation() {
        boolean wasGrounded = grounded;
        updateGroundedState();
        if (wasGrounded && grounded && lockResetCount < MAX_LOCK_RESETS) {
            lockElapsedMs = 0L;
            lockResetCount++;
        }
    }

    public boolean moveLeft() {
        return moveHorizontal(-1);
    }

    public boolean moveRight() {
        return moveHorizontal(1);
    }

    private boolean moveHorizontal(int dx) {
        if (gameOver) return false;
        if (isValidPosition(currentPiece, currentRotation, pieceX + dx, pieceY)) {
            pieceX += dx;
            lastActionWasRotation = false;
            onSuccessfulManipulation();
            return true;
        }
        return false;
    }

    public boolean softDrop() {
        if (gameOver) return false;
        if (isValidPosition(currentPiece, currentRotation, pieceX, pieceY + 1)) {
            pieceY++;
            score += SOFT_DROP_POINTS_PER_CELL;
            lastActionWasRotation = false;
            updateGroundedState();
            return true;
        }
        return false;
    }

    public LockResult hardDrop() {
        if (gameOver) {
            return new LockResult(0, false, false, false, combo, 0, true);
        }
        int dropped = 0;
        while (isValidPosition(currentPiece, currentRotation, pieceX, pieceY + 1)) {
            pieceY++;
            dropped++;
        }
        if (dropped > 0) {
            score += dropped * HARD_DROP_POINTS_PER_CELL;
            lastActionWasRotation = false;
        }
        return lockCurrentPiece();
    }

    public boolean rotateCW() {
        return rotateTo((currentRotation + 1) % 4);
    }

    public boolean rotateCCW() {
        return rotateTo((currentRotation + 3) % 4);
    }

    private boolean rotateTo(int targetRot) {
        if (gameOver) return false;
        int kickIdx = kickIndexFor(currentRotation, targetRot);
        int[][] kicks = (currentPiece == PIECE_I ? I_KICKS : JLSTZ_KICKS)[kickIdx];
        for (int[] k : kicks) {
            int nx = pieceX + k[0];
            int ny = pieceY + k[1];
            if (isValidPosition(currentPiece, targetRot, nx, ny)) {
                currentRotation = targetRot;
                pieceX = nx;
                pieceY = ny;
                lastActionWasRotation = true;
                onSuccessfulManipulation();
                return true;
            }
        }
        return false;
    }

    private static int kickIndexFor(int from, int to) {
        switch (from * 4 + to) {
            case 1:  return 0; // 0 -> 1
            case 4:  return 1; // 1 -> 0
            case 6:  return 2; // 1 -> 2
            case 9:  return 3; // 2 -> 1
            case 11: return 4; // 2 -> 3
            case 14: return 5; // 3 -> 2
            case 12: return 6; // 3 -> 0
            case 3:  return 7; // 0 -> 3
            default: throw new IllegalArgumentException("Non-adjacent rotation: " + from + " -> " + to);
        }
    }

    public boolean hold() {
        if (gameOver || holdUsedThisTurn) return false;
        int prevHold = holdPiece;
        holdPiece = currentPiece;
        if (prevHold == -1) {
            spawnNextPiece();
        } else {
            spawnPiece(prevHold);
        }
        holdUsedThisTurn = true;
        return true;
    }

    /**
     * 推进 Lock Delay 计时器（由游戏循环每帧调用）。
     *
     * @param deltaMs 经过毫秒数
     * @return 若达到锁块条件则返回本次锁块结算结果，否则返回 null
     */
    public LockResult advanceLockTimer(long deltaMs) {
        if (gameOver || !grounded) return null;
        lockElapsedMs += Math.max(0L, deltaMs);
        if (lockElapsedMs >= LOCK_DELAY_MS) {
            return lockCurrentPiece();
        }
        return null;
    }

    /** 计算当前等级对应的重力下落间隔（ms），随等级平滑提速。 */
    public static long gravityIntervalMsForLevel(int level) {
        int clamped = Math.max(1, Math.min(20, level));
        double seconds = Math.pow(0.8 - (clamped - 1) * 0.007, clamped - 1);
        return Math.max(50L, Math.round(seconds * 1000.0));
    }

    public int getGhostY() {
        int gy = pieceY;
        while (isValidPosition(currentPiece, currentRotation, pieceX, gy + 1)) {
            gy++;
        }
        return gy;
    }

    public boolean isValidPosition(int piece, int rotation, int px, int py) {
        for (int[] cell : SHAPES[piece][rotation]) {
            int cx = px + cell[0];
            int cy = py + cell[1];
            if (cx < 0 || cx >= COLS || cy >= ROWS) return false;
            if (cy >= 0 && board[cy][cx] != 0) return false;
        }
        return true;
    }

    /** 标准 3-Corner T-Spin 判定：当前为 T 块、最后动作为旋转、中心四周 4 个斜角至少 3 格被占或越界。 */
    public boolean isTSpin() {
        if (currentPiece != PIECE_T || !lastActionWasRotation) return false;
        int centerX = pieceX + 1;
        int centerY = pieceY + 1;
        int[][] corners = {
                {centerX - 1, centerY - 1},
                {centerX + 1, centerY - 1},
                {centerX - 1, centerY + 1},
                {centerX + 1, centerY + 1}
        };
        int blocked = 0;
        for (int[] c : corners) {
            int cx = c[0];
            int cy = c[1];
            if (cx < 0 || cx >= COLS || cy < 0 || cy >= ROWS || board[cy][cx] != 0) {
                blocked++;
            }
        }
        return blocked >= 3;
    }

    public LockResult lockCurrentPiece() {
        boolean tSpin = isTSpin();
        int pieceCode = currentPiece + 1;
        for (int[] cell : SHAPES[currentPiece][currentRotation]) {
            int cx = pieceX + cell[0];
            int cy = pieceY + cell[1];
            if (cy >= 0 && cy < ROWS && cx >= 0 && cx < COLS) {
                board[cy][cx] = pieceCode;
            }
        }

        int cleared = clearFullLines();
        boolean perfectClear = cleared > 0 && isBoardEmpty();
        boolean difficult = (cleared == 4) || (tSpin && cleared > 0);
        boolean b2bTriggered = difficult && backToBackActive;

        int scoreDelta = 0;
        if (cleared > 0) {
            combo++;
            int base = tSpin
                    ? TSPIN_BASE_SCORES[Math.min(cleared, 3)]
                    : LINE_BASE_SCORES[Math.min(cleared, 4)];
            if (b2bTriggered) {
                base = (base * 3) / 2;
            }
            scoreDelta = TetrisRules.score(base, combo, level, perfectClear, cleared);
            score += scoreDelta;
            lines += cleared;
            level = (lines / 10) + 1;
            backToBackActive = difficult;
        } else {
            combo = 0;
            if (tSpin) {
                scoreDelta = TSPIN_BASE_SCORES[0] * level;
                score += scoreDelta;
            }
        }

        spawnNextPiece();
        return new LockResult(cleared, tSpin, b2bTriggered, perfectClear, combo, scoreDelta, gameOver);
    }

    private int clearFullLines() {
        int cleared = 0;
        for (int r = ROWS - 1; r >= 0; r--) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                cleared++;
                for (int move = r; move > 0; move--) {
                    System.arraycopy(board[move - 1], 0, board[move], 0, COLS);
                }
                Arrays.fill(board[0], 0);
                r++;
            }
        }
        return cleared;
    }

    private boolean isBoardEmpty() {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] != 0) return false;
            }
        }
        return true;
    }

    // ==================== 状态访问与测试辅助 ====================

    public int getCell(int row, int col) { return board[row][col]; }
    public void setCell(int row, int col, int value) { board[row][col] = value; }
    public int getCurrentPiece() { return currentPiece; }
    public int getCurrentRotation() { return currentRotation; }
    public int getPieceX() { return pieceX; }
    public int getPieceY() { return pieceY; }
    public void setPiecePosition(int x, int y) {
        this.pieceX = x;
        this.pieceY = y;
        updateGroundedState();
    }
    public int getHoldPiece() { return holdPiece; }
    public boolean isHoldUsedThisTurn() { return holdUsedThisTurn; }
    public List<Integer> getNextPreview() {
        List<Integer> list = new ArrayList<>(NEXT_PREVIEW_SIZE);
        for (int p : nextQueue) {
            if (list.size() >= NEXT_PREVIEW_SIZE) break;
            list.add(p);
        }
        return list;
    }
    public int getScore() { return score; }
    public int getLines() { return lines; }
    public int getLevel() { return level; }
    public int getCombo() { return combo; }
    public boolean isBackToBackActive() { return backToBackActive; }
    public boolean isGameOver() { return gameOver; }
    public boolean isGrounded() { return grounded; }
    public int getLockResetCount() { return lockResetCount; }
}
