package com.no_cap.ui.call

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartNotesTest {
    @Test fun aFallingLineDoesNotRunThroughTheNote() {
        val line = listOf(Offset(20f, 16f), Offset(20f, 180f), Offset(300f, 170f))
        val ring = Rect(12f, 8f, 28f, 24f)
        val spot = pickNoteSpot(
            anchor = Offset(20f, 16f),
            width = 90f,
            height = 28f,
            gap = 12f,
            pad = 4f,
            plot = Rect(0f, 0f, 320f, 200f),
            canvas = Size(320f, 200f),
            line = line,
            taken = listOf(ring),
        )
        assertTrue(clearanceToPolyline(spot, line) >= 0f)
        assertTrue(rectGap(spot, ring) >= 0f)
    }

    @Test fun aLineAcrossTheTopLeavesTheNoteAboveOrBelowIt() {
        val line = listOf(Offset(0f, 24f), Offset(320f, 24f))
        val spot = pickNoteSpot(
            anchor = Offset(40f, 24f),
            width = 80f,
            height = 22f,
            gap = 10f,
            pad = 2f,
            plot = Rect(0f, 0f, 320f, 200f),
            canvas = Size(320f, 200f),
            line = line,
            taken = emptyList(),
        )
        val crossesTheLine = spot.top < 24f && spot.bottom > 24f
        assertTrue(clearanceToPolyline(spot, line) >= 0f)
        assertTrue(!crossesTheLine)
    }
}
