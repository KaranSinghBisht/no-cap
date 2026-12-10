package com.no_cap.ui.groups

import com.no_cap.telegram.GroupInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SampleOrderTest {
    @Test fun sampleGroupsStayInCallOrder() {
        val titles = listOf("Volume Watch (sample)", "Pump Chasers (sample)", "Early Birds (sample)", "Other")
        val rows = titles.mapIndexed { index, title ->
            GroupRow(GroupInfo(index.toLong(), title, false, null), null, RowStatus.Waiting)
        }
        assertEquals(
            listOf("Early Birds (sample)", "Pump Chasers (sample)", "Volume Watch (sample)", "Other"),
            rows.sampleOrder().map { it.group.title },
        )
    }
}
