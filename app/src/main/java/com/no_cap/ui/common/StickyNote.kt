package com.no_cap.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun StickyNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp).rotate(NoCapDimens.noteTilt)) {
        Text(
            text,
            style = NoCapType.note,
            color = NoCapColors.stickyInk,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .background(NoCapColors.sticky)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 7.dp),
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-2).dp)
                .width(56.dp)
                .height(12.dp)
                .rotate(2f)
                .background(NoCapColors.tape),
        )
    }
}
