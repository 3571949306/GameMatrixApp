package com.gamecenter.app.tetris;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * TetrisEngine 纯 JVM 单元测试：覆盖 7-Bag、SRS 顺/逆时针踢墙、Hold、Lock Delay + 重置上限、
 * 软/硬降加分、Combo / Back-to-Back / Tetris 与 T-Spin 判定。
 */
public class TetrisEngineTest {

    @Test
    public void sevenBag_deliversAllSevenDistinctPiecesPerBag() {
        TetrisEngine engine = new TetrisEngine(new Random(42L));
        Set<Integer> firstBag = new HashSet<>();
        firstBag.add(engine.getCurrentPiece());
        for (int i = 0; i < 6; i++) {
            engine.hardDrop();
            firstBag.add(engine.getCurrentPiece());
        }
        assertEquals("First 7 pieces must form a complete 7-bag", 7, firstBag.size());
        assertEquals("Next preview queue must expose 4 pieces", 4, engine.getNextPreview().size());
    }

    @Test
    public void srsWallKick_rotatesCWAndCCWAgainstWall() {
        TetrisEngine engine = new TetrisEngine(new Random(7L));
        engine.spawnPiece(TetrisEngine.PIECE_I);
        // Move I-piece flush against left wall and rotate CW then CCW
        while (engine.moveLeft()) { /* shift left */ }
        assertTrue("CW rotation against left wall should succeed via SRS kick", engine.rotateCW());
        assertEquals(1, engine.getCurrentRotation());
        assertTrue("CCW rotation back to 0 should succeed via SRS kick", engine.rotateCCW());
        assertEquals(0, engine.getCurrentRotation());
    }

    @Test
    public void holdSwap_worksOncePerTurnAndUnlocksAfterLock() {
        TetrisEngine engine = new TetrisEngine(new Random(11L));
        int first = engine.getCurrentPiece();
        List<Integer> previewBefore = engine.getNextPreview();
        int expectedNext = previewBefore.get(0);

        assertTrue(engine.hold());
        assertEquals(first, engine.getHoldPiece());
        assertEquals(expectedNext, engine.getCurrentPiece());
        assertTrue(engine.isHoldUsedThisTurn());
        assertFalse("Second hold in same turn must be rejected", engine.hold());

        engine.hardDrop();
        assertFalse("Hold must unlock on next spawned piece", engine.isHoldUsedThisTurn());
        assertTrue(engine.hold());
        assertEquals("Swapping back restores held piece", first, engine.getCurrentPiece());
    }

    @Test
    public void lockDelay_resetsUpToCapThenLocksOnExpiry() {
        TetrisEngine engine = new TetrisEngine(new Random(99L));
        engine.spawnPiece(TetrisEngine.PIECE_O);
        engine.setPiecePosition(4, engine.getGhostY());
        assertTrue(engine.isGrounded());

        // Advance 400ms (< 500ms) -> should not lock yet
        assertNull(engine.advanceLockTimer(400L));
        // Horizontal move resets timer and increments reset count
        assertTrue(engine.moveLeft());
        assertEquals(1, engine.getLockResetCount());
        assertNull(engine.advanceLockTimer(400L));

        // Exhaust remaining 14 resets
        for (int i = 0; i < TetrisEngine.MAX_LOCK_RESETS - 1; i++) {
            if (i % 2 == 0) engine.moveRight(); else engine.moveLeft();
        }
        assertEquals(TetrisEngine.MAX_LOCK_RESETS, engine.getLockResetCount());

        // Further moves no longer reset timer -> advancing 500ms locks the piece
        assertNull(engine.advanceLockTimer(300L));
        engine.moveRight();
        TetrisEngine.LockResult result = engine.advanceLockTimer(250L);
        assertNotNull("Piece should lock once lock delay expires after cap", result);
        assertFalse(result.gameOver);
    }

    @Test
    public void lineClear_comboAndBackToBackTetrisScoring() {
        TetrisEngine engine = new TetrisEngine(new Random(123L));
        // Build 4-row well leaving col 9 open for an I-piece Tetris
        for (int r = TetrisEngine.ROWS - 4; r < TetrisEngine.ROWS; r++) {
            for (int c = 0; c < TetrisEngine.COLS - 1; c++) {
                engine.setCell(r, c, 1);
            }
        }
        // Sentinel block above the 4-row well so clearing 4 lines does not trigger Perfect Clear
        engine.setCell(TetrisEngine.ROWS - 5, 0, 1);
        engine.spawnPiece(TetrisEngine.PIECE_I);
        assertTrue(engine.rotateCW()); // vertical I-piece at col +2
        engine.setPiecePosition(7, 0);
        engine.setPiecePosition(7, engine.getGhostY());
        TetrisEngine.LockResult firstTetris = engine.lockCurrentPiece();
        assertEquals(4, firstTetris.linesCleared);
        assertFalse(firstTetris.backToBack);
        assertTrue(engine.isBackToBackActive());
        assertEquals(1, firstTetris.comboCount);
        assertEquals(800, firstTetris.scoreDelta);

        // Second consecutive Tetris triggers Back-to-Back (1.5x -> 1200) + Combo 2 (+50)
        for (int r = TetrisEngine.ROWS - 4; r < TetrisEngine.ROWS; r++) {
            for (int c = 0; c < TetrisEngine.COLS - 1; c++) {
                engine.setCell(r, c, 1);
            }
        }
        // Sentinel block above the 4-row well so clearing 4 lines does not trigger Perfect Clear
        engine.setCell(TetrisEngine.ROWS - 5, 0, 1);
        engine.spawnPiece(TetrisEngine.PIECE_I);
        assertTrue(engine.rotateCW());
        engine.setPiecePosition(7, 0);
        engine.setPiecePosition(7, engine.getGhostY());
        TetrisEngine.LockResult secondTetris = engine.lockCurrentPiece();
        assertEquals(4, secondTetris.linesCleared);
        assertTrue("Second consecutive Tetris must trigger Back-to-Back", secondTetris.backToBack);
        assertEquals(2, secondTetris.comboCount);
        assertEquals(1250, secondTetris.scoreDelta);
    }

    @Test
    public void tSpin_detectedWithThreeBlockedCornersAfterRotation() {
        TetrisEngine engine = new TetrisEngine(new Random(5L));
        // Prepare classic T-Spin single setup at bottom-left
        // Fill row 19 except col 1, and put overhang at (row 17, col 0) and (row 17, col 2)
        for (int c = 0; c < TetrisEngine.COLS; c++) {
            if (c != 1) engine.setCell(19, c, 2);
        }
        engine.setCell(17, 0, 2);
        engine.setCell(17, 2, 2);

        engine.spawnPiece(TetrisEngine.PIECE_T);
        engine.setPiecePosition(0, 17);
        // Rotate CW into T-slot (rot 0 -> 1 -> 2)
        assertTrue(engine.rotateCW());
        assertTrue(engine.rotateCW());
        assertTrue("T-piece rotated into 3-corner pocket must be detected as T-Spin", engine.isTSpin());

        TetrisEngine.LockResult res = engine.lockCurrentPiece();
        assertTrue(res.tSpin);
        assertEquals(1, res.linesCleared);
        assertEquals(800, res.scoreDelta);
    }

    @Test
    public void softAndHardDrop_awardExpectedBonusPoints() {
        TetrisEngine engine = new TetrisEngine(new Random(1L));
        engine.spawnPiece(TetrisEngine.PIECE_O);
        int startScore = engine.getScore();
        assertTrue(engine.softDrop());
        assertEquals(startScore + TetrisEngine.SOFT_DROP_POINTS_PER_CELL, engine.getScore());

        int ghostDist = engine.getGhostY() - engine.getPieceY();
        int beforeHard = engine.getScore();
        engine.hardDrop();
        assertEquals(beforeHard + ghostDist * TetrisEngine.HARD_DROP_POINTS_PER_CELL, engine.getScore());
    }
}
