package io.legado.app.ui2.reading.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 底部阅读进度细线：高 2dp；已读段 `gold2`，未读段 `strokeHairline`。
 * [progress] 夹到 [0,1]；0 与 1 都有可见底色，不出空条。
 */
@Composable
fun ReadingProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val safeProgress = progress.coerceIn(0f, 1f)

    Box(
        modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Color(spec.palette.strokeHairline)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(safeProgress)
                .background(Color(spec.palette.gold2)),
        )
    }
}
