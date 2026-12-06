package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.graph.ForceLink
import io.legado.app.ui.components.graph.ForceNode
import io.legado.app.ui.components.graph.ForceGraphCanvas
import io.legado.app.ui.components.graph.RelationView
import io.legado.app.ui.components.graph.initialLayout
import org.junit.Rule
import org.junit.Test

/**
 * D14 人物关系力导向图 · 一层展开态截图帧（路线 §三.6：golden 截图 1 张）。
 *
 * 出帧口径：只喂展示模型与空回调，不起抽取 / 数据库 / 网络；中心 + 六个直连邻居落环，
 * 力导向协程回填前节点按初始落环位置绘制，静态帧排布稳定。夹具人名取干支泛称，
 * 不命中人物语料种子。
 */
class RelationGraphSnapshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun relationLayerExpanded() {
        val center = ForceNode(
            id = "c0", name = "中心", faction = "other", count = 18,
            identity = "", lifeSpan = "", aliases = emptyList(),
            x = 0f, y = 0f, prevX = 0f, prevY = 0f,
        )
        val neighbors = listOf("甲", "乙", "丙", "丁", "戊", "己").mapIndexed { i, label ->
            ForceNode(
                id = "n$i", name = label, faction = "other", count = 6 + i,
                identity = "", lifeSpan = "", aliases = emptyList(),
                x = 0f, y = 0f, prevX = 0f, prevY = 0f,
            )
        }
        val links = neighbors.mapIndexed { i, node ->
            ForceLink(source = "c0", target = node.id, weight = 3 + i, label = "同现")
        }
        val view = RelationView(
            centerId = "c0",
            nodes = listOf(center) + neighbors,
            links = links,
            truncatedCount = 0,
        ).initialLayout(360f, 640f)

        paparazzi.snapshot {
            ForceGraphCanvas(
                view = view,
                onSwitchCenter = {},
                onOpenPerson = {},
            )
        }
    }
}
