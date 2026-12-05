package io.legado.app.ui.book.read.sheet.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.read.sheet.RelationLink
import io.legado.app.ui.book.read.sheet.RelationNetState
import io.legado.app.ui.book.read.sheet.RelationNode
import io.legado.app.ui.book.read.sheet.RelationPhase

/**
 * FU-265 人物 Sheet 关系网络视觉层（乙-7 人物与沙盘，挂载人物 Sheet）。
 *
 * 〔坐标口径〕只消费 FU-126 `ForceLayout2.layout2` 产出的坐标快照；本件不做斥力 / 弹簧 /
 * 松弛等迭代计算，Host 侧经 provider 单次回传，视觉层不反推布局参数。
 *
 * 〔三态落点〕
 *  - 无关系（[RelationPhase.EMPTY]）：文案「此人暂无关联」，不画空网络；
 *  - 计算中（[RelationPhase.LOADING]）：中心点 + 骨架圆占位；
 *  - 失败（[RelationPhase.ERROR]）：退化为列表，全量节点经回读方案保留，不静默丢条目。
 */

/** FU-265 关系网络视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object RelationNetVisualPlan {

    /** 无关系态文案。 */
    const val EMPTY_MESSAGE: String = "此人暂无关联"

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR: String = "关系网络计算失败"

    /** 渲染落点封闭集。 */
    enum class RelationRender {
        /** 无关系：空文案，不画网络。 */
        EMPTY,

        /** 计算中：中心点 + 骨架圆。 */
        LOADING,

        /** 就绪：坐标节点与关系边上屏。 */
        READY,

        /** 失败：退化为列表。 */
        FALLBACK_LIST,
    }

    /** 关系节点行视图模型（不可变）。 */
    data class RelationNodeRow(
        val id: String,
        val label: String,
    )

    /** 关系边行视图模型（不可变）。 */
    data class RelationLinkRow(
        val a: String,
        val b: String,
        val weight: Float,
    )

    /** 关系网络排布决策（不可变）。 */
    data class RelationNetPlan(
        val render: RelationRender,
        val centerPresent: Boolean,
        val skeletonCircle: Boolean,
        val nodes: List<RelationNodeRow>,
        val fallbackRows: List<RelationNodeRow>,
        val links: List<RelationLinkRow>,
        val emptyMessage: String?,
        val errorMessage: String?,
        val positionedCount: Int,
    )

    /** 由 host 不可变快照推导渲染落点；失败 > 无关系 > 计算中 > 就绪。 */
    fun plan(state: RelationNetState): RelationNetPlan {
        val render = when (state.phase) {
            RelationPhase.EMPTY -> RelationRender.EMPTY
            RelationPhase.LOADING -> RelationRender.LOADING
            RelationPhase.READY -> RelationRender.READY
            RelationPhase.ERROR -> RelationRender.FALLBACK_LIST
        }
        return RelationNetPlan(
            render = render,
            centerPresent = state.phase == RelationPhase.LOADING,
            skeletonCircle = state.phase == RelationPhase.LOADING,
            nodes = nodeRows(state.nodes),
            fallbackRows = nodeRows(state.fallbackList),
            links = linkRows(state.links),
            emptyMessage = if (state.phase == RelationPhase.EMPTY) EMPTY_MESSAGE else null,
            errorMessage = errorMessage(state),
            positionedCount = state.points.size,
        )
    }

    /** 节点槽位 → 行视图模型。 */
    fun nodeRows(nodes: List<RelationNode>): List<RelationNodeRow> =
        nodes.map { RelationNodeRow(id = it.id, label = it.label) }

    /** 关系边 → 行视图模型。 */
    fun linkRows(links: List<RelationLink>): List<RelationLinkRow> =
        links.map { RelationLinkRow(a = it.a, b = it.b, weight = it.weight) }

    /** 失败退化列表条数。 */
    fun fallbackCount(state: RelationNetState): Int = state.fallbackList.size

    /** 就绪态已定位节点数（坐标表键集大小）。 */
    fun positionedCount(state: RelationNetState): Int = state.points.size

    /** 失败原因；空白落兜底；非失败态为 null。 */
    fun errorMessage(state: RelationNetState): String? =
        when (state.phase) {
            RelationPhase.ERROR -> state.error?.ifBlank { FALLBACK_ERROR }
            else -> null
        }

    /** 是否退化列表落点。 */
    fun isFallbackList(plan: RelationNetPlan): Boolean =
        plan.render == RelationRender.FALLBACK_LIST
}

/**
 * FU-265 关系网络 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onRetry 失败后重试意图回调；计算归 host 侧 provider，视觉层不发起迭代。
 */
@Composable
fun RelationNetView(
    state: RelationNetState,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val plan = RelationNetVisualPlan.plan(state)
    Column(modifier = modifier.fillMaxWidth()) {
        when (plan.render) {
            RelationNetVisualPlan.RelationRender.EMPTY ->
                BasicText(
                    text = plan.emptyMessage ?: RelationNetVisualPlan.EMPTY_MESSAGE,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            RelationNetVisualPlan.RelationRender.LOADING ->
                BasicText(
                    text = "骨架圆：关系计算中",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            RelationNetVisualPlan.RelationRender.READY ->
                plan.nodes.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        BasicText(text = row.label)
                    }
                }
            RelationNetVisualPlan.RelationRender.FALLBACK_LIST ->
                plan.fallbackRows.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        BasicText(text = row.label)
                    }
                }
        }
        plan.errorMessage?.let { message ->
            BasicText(
                text = message,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        if (plan.render == RelationNetVisualPlan.RelationRender.FALLBACK_LIST) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable { onRetry() },
            ) {
                BasicText(text = "重试")
            }
        }
    }
}
