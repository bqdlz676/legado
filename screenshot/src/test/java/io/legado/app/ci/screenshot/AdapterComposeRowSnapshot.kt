package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.list.InfoAction
import io.legado.app.ui.components.list.InfoLeading
import io.legado.app.ui.components.list.InfoRow
import io.legado.app.ui.components.list.PlainTextRow
import org.junit.Rule
import org.junit.Test

/**
 * 列表行承载最小验证（旧适配器帧迁移）。
 *
 * 证明口径：旧 `ComposeRowAdapter` 挂真实 `RecyclerView` 的链路依赖 recyclerview 类型，
 * 不在 :screenshot 编译类路径（:app 对 recyclerview 为 implementation 未透出），且不许为此
 * 改 Gradle 依赖；按仓内 `ListMigration` 先例，本帧改为 Compose 列直接混排
 * [PlainTextRow]（单行文本族）与 [InfoRow]（图文行族）。离线夹具文案，不接 ViewModel /
 * 网络 / 路由 / 数据库。过渡件：页面迁往 LazyColumn 后，本帧随旧适配器通道一并退役。
 */
class AdapterComposeRowSnapshot {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun composeRowsInRealList() {
        paparazzi.snapshot {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlainTextRow(
                    label = "洛神赋 · 卷一",
                    modifier = Modifier.fillMaxWidth(),
                )
                InfoRow(
                    title = "兰亭集序",
                    subtitle = "王羲之",
                    lines = listOf("行书 · 二十八行"),
                    leading = InfoLeading.NONE,
                    actions = setOf(InfoAction.MORE),
                    modifier = Modifier.fillMaxWidth(),
                )
                InfoRow(
                    title = "桃花源记",
                    subtitle = "陶渊明",
                    lines = listOf("五言 · 三百余字"),
                    leading = InfoLeading.NONE,
                    actions = setOf(InfoAction.MORE),
                    modifier = Modifier.fillMaxWidth(),
                )
                PlainTextRow(
                    label = "岳阳楼记",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
