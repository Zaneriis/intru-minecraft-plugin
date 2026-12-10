package com.intrus.display;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BeamPathTest {

    private static final double[] A = {0, 64, 0};
    private static final double[] B = {10, 64, 0};

    @Test
    void startsAndEndsAtTheHeads() {
        assertArrayEquals(A, BeamPath.point(A, B, 0), 1e-9);
        assertArrayEquals(B, BeamPath.point(A, B, 1), 1e-9);
    }

    @Test
    void risesInABellShapeInTheMiddle() {
        double[] mid = BeamPath.point(A, B, 0.5);
        assertEquals(5, mid[0], 1e-9);
        assertEquals(64 + BeamPath.arcHeight(10), mid[1], 1e-9);
        assertTrue(BeamPath.point(A, B, 0.25)[1] < mid[1]);
        assertTrue(BeamPath.point(A, B, 0.25)[1] > 64);
    }

    @Test
    void theArcIsSymmetric() {
        assertEquals(BeamPath.point(A, B, 0.3)[1], BeamPath.point(A, B, 0.7)[1], 1e-9);
    }
}
