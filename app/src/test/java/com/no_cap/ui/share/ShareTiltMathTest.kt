package com.no_cap.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTiltMathTest {
    @Test fun lowPassSmoothsSamples() {
        val first = ShareTiltMath.lowPass(0f, 10f)
        assertTrue(first in 0.5f..2f)
        val settled = ShareTiltMath.lowPass(first, 10f)
        assertTrue(settled > first)
    }

    @Test fun subtractNeutralCentersAtZero() {
        val tilt = ShareTiltMath.subtractNeutral(12f, 8f, 12f, 8f)
        assertEquals(0f, tilt.x, 0.05f)
        assertEquals(0f, tilt.y, 0.05f)
    }

    @Test fun clampAxisAndCardRotationStayBounded() {
        val tilt = Tilt(2f, -2f)
        assertEquals(1f, ShareTiltMath.clampAxis(tilt.x), 0.001f)
        val (rx, ry) = ShareTiltMath.cardRotation(tilt)
        assertEquals(6f, ry, 0.001f)
        assertEquals(6f, rx, 0.001f)
    }

    @Test fun idleTiltAnimatesWithinRange() {
        val a = ShareTiltMath.idleTilt(0L)
        val b = ShareTiltMath.idleTilt(400L)
        assertTrue(a.x in -1f..1f)
        assertTrue(b.y in -1f..1f)
        assertTrue(a.x != b.x || a.y != b.y)
    }

    @Test fun shortenSignatureTrimsLongValues() {
        assertEquals("5Ruq…Zsxr", shortenSignature("5Ruq8kLm9Zsxr"))
        assertEquals("abc", shortenSignature("abc"))
    }
}