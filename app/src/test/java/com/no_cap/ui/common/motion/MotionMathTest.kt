package com.no_cap.ui.common.motion

import com.no_cap.core.grade.Horizon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionMathTest {
    @Test fun staggerAndStartsFollowTheSpec() {
        assertEquals(0, MotionMath.staggerMs(0))
        assertEquals(110, MotionMath.staggerMs(1))
        assertEquals(220, MotionMath.staggerMs(2))
        assertEquals(190, MotionMath.countStartMs(0))
        assertEquals(300, MotionMath.countStartMs(1))
        assertEquals(400, MotionMath.barStartMs(0, 0))
        assertEquals(530, MotionMath.barStartMs(0, 1))
        assertEquals(540, MotionMath.stampStartMs(0))
        assertEquals(700, MotionMath.ringStartMs(0))
        assertEquals(140, MotionMath.capStartMs(0))
        assertEquals(840, MotionMath.whooshStartMs(0))
    }

    @Test fun countUpEasesOutAndLandsOnTheTarget() {
        assertEquals(0.0, counted(370.0, 0f), 0.001)
        assertEquals(370.0, counted(370.0, 1f), 0.001)
        assertTrue(counted(100.0, 0.5f) > 50.0)
        assertEquals(0.0, counted(Double.NaN, 1f), 0.001)
        assertEquals(0f, easeOutCubic(0f), 0.001f)
        assertEquals(1f, easeOutCubic(1f), 0.001f)
    }

    @Test fun barsFillInOrderAndStayEmptyWithoutCalls() {
        assertEquals(0f, filledFraction(0, 37, 1f), 0.001f)
        assertEquals(0f, filledFraction(12, 0, 1f), 0.001f)
        assertEquals(12f / 37f, filledFraction(12, 37, 1f), 0.001f)
        assertEquals(0f, filledFraction(12, 37, 0f), 0.001f)
    }

    @Test fun stampSlamsFromBigToTheRestPose() {
        val start = stampPose(0f)
        assertEquals(2.3f, start.scale, 0.01f)
        assertEquals(-18f, start.rotation, 0.01f)
        assertEquals(0f, start.alpha, 0.01f)
        val mid = stampPose(0.5f)
        assertEquals(0.9f, mid.scale, 0.01f)
        assertEquals(-4f, mid.rotation, 0.01f)
        val over = stampPose(0.72f)
        assertEquals(1.07f, over.scale, 0.01f)
        assertEquals(-7.5f, over.rotation, 0.01f)
        val end = stampPose(1f)
        assertEquals(1f, end.scale, 0.01f)
        assertEquals(-6f, end.rotation, 0.01f)
        assertEquals(1f, end.alpha, 0.01f)
    }

    @Test fun capDropLandsAndKnockEndsOnTheRestPose() {
        val rest = capRest("CAP")
        val dropped = capPose(CapMotion.DROP, 0f, rest)
        assertEquals(-58f, dropped.yDp, 0.01f)
        assertEquals(-55f, dropped.rotation, 0.01f)
        assertEquals(0f, dropped.alpha, 0.01f)
        val landed = capPose(CapMotion.DROP, 1f, rest)
        assertEquals(rest.rotation, landed.rotation, 0.01f)
        assertEquals(1f, landed.alpha, 0.01f)
        val knocked = capPose(CapMotion.KNOCK, 1f, capRest("NO_CAP"))
        assertEquals(25f, knocked.xDp, 0.01f)
        assertEquals(-14f, knocked.yDp, 0.01f)
        assertEquals(40f, knocked.rotation, 0.01f)
        val dotted = capPose(CapMotion.DOT, 0f, capRest("TOO_FEW"))
        assertEquals(0f, dotted.alpha, 0.01f)
        assertEquals(0.7f, dotted.scale, 0.01f)
        assertEquals(CapMotion.KNOCK, capMotion("NO_CAP"))
        assertEquals(CapMotion.DOT, capMotion("TOO_FEW"))
        assertEquals(CapMotion.DROP, capMotion("CAP"))
        assertEquals(17f, capRest("MID").rotation, 0.01f)
    }

    @Test fun ringFadesOutWhileItGrows() {
        val start = ringPose(0f)
        assertEquals(1f, start.scaleX, 0.01f)
        assertEquals(0.75f, start.alpha, 0.01f)
        val end = ringPose(1f)
        assertEquals(1.7f, end.scaleX, 0.01f)
        assertEquals(2.2f, end.scaleY, 0.01f)
        assertEquals(0f, end.alpha, 0.01f)
    }
}
