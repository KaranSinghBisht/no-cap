package com.no_cap.ui.groups

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertSwitchLabelTest {
    @Test fun picksChangeTheSwitchLabel() {
        assertEquals(
            "Alerts for new calls" to "your groups, and Early Birds (sample)",
            alertSwitchLabel(hasPicks = true),
        )
        assertEquals("Live alerts from Early Birds (sample)" to null, alertSwitchLabel(hasPicks = false))
    }
}
