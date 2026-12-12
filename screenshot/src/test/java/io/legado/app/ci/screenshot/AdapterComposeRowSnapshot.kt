package io.legado.app.ci.screenshot

import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.ui.components.list.InfoAction
import io.legado.app.ui.components.list.InfoLeading
import io.legado.app.ui.components.list.InfoRow
import io.legado.app.ui.components.list.PlainTextRow
import org.junit.Rule
import org.junit.Test

/**
 * 适配器地基 · Compose 行承载最小验证。
 *
 * 证明口径：放宽后的 [ComposeRowAdapter] 挂到真实 [RecyclerView]，同一列表混排
 * [PlainTextRow]（单行文本族）与 [InfoRow]（图文行族）。离线夹具文案，不接 ViewModel /
 * 网络 / 路由 / 数据库。过渡件：页面迁往 LazyColumn 后，本帧随旧适配器通道一并退役。
 */
class AdapterComposeRowSnapshot {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    private data class DemoRow(
        val title: String,
        val subtitle: String?,
        val lines: List<String>,
        val kind: Kind,
    ) {
        enum class Kind { PLAIN, INFO }
    }

    @Test
    fun composeRowsInRealList() {
        val rows = listOf(
            DemoRow("洛神赋 · 卷一", null, emptyList(), DemoRow.Kind.PLAIN),
            DemoRow("兰亭集序", "王羲之", listOf("行书 · 二十八行"), DemoRow.Kind.INFO),
            DemoRow("桃花源记", "陶渊明", listOf("五言 · 三百余字"), DemoRow.Kind.INFO),
            DemoRow("岳阳楼记", null, emptyList(), DemoRow.Kind.PLAIN),
        )
        val recyclerView = RecyclerView(paparazzi.context).apply {
            layoutManager = LinearLayoutManager(context)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            adapter = object : ComposeRowAdapter<DemoRow>(context, { item, _ ->
                when (item.kind) {
                    DemoRow.Kind.PLAIN -> PlainTextRow(
                        label = item.title,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    DemoRow.Kind.INFO -> InfoRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        lines = item.lines,
                        leading = InfoLeading.NONE,
                        actions = setOf(InfoAction.MORE),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }) {
                override val diffItemCallback = object : DiffUtil.ItemCallback<DemoRow>() {
                    override fun areItemsTheSame(oldItem: DemoRow, newItem: DemoRow) =
                        oldItem.title == newItem.title

                    override fun areContentsTheSame(oldItem: DemoRow, newItem: DemoRow) =
                        oldItem == newItem
                }
            }
        }
        paparazzi.snapshot(recyclerView, "compose-rows-real-list")
    }
}
