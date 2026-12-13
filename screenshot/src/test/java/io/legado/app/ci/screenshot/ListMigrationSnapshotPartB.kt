package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.R
import io.legado.app.ui.components.list.PlainTextRow
import io.legado.app.ui.components.list.PlainTrailing
import org.junit.Rule
import org.junit.Test

/**
 * 列表迁移第二批（ADPM2 · PartB）站点行快照。
 *
 * 本批收口口径内实际迁移站点各出一帧，离线夹具文案，不起 ViewModel / 网络 / 路由 / 数据库；
 * 帧上结构与适配器喂入组件的形参一一对应：
 * - 起效替换规则（book/read/EffectiveReplacesDialog）→ F1 [PlainTextRow]（尾部关闭槽）
 *
 * 本批暂缓站点（拖拽 / 多选 / 单选组 / 图片 / 音频 / 预览画笔）见回执
 * `docs/研究/接线/接线-ADPM2.md` 第二节，不在本帧内占位。
 */
class ListMigrationSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 起效替换规则行：规则名 + 尾部关闭槽（旧 `item_1line_text_and_close`）。 */
    @Test
    fun effectiveReplaceRow() {
        paparazzi.snapshot {
            Frame {
                PlainTextRow(
                    label = "去掉繁简混排的多余空格",
                    trailing = PlainTrailing.CLOSE,
                    trailingPainter = painterResource(R.drawable.ic_baseline_close),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                content()
            }
        }
    }
}
