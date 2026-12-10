package io.legado.app.ui.discover.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.discover.ScrollCardSlot
import io.legado.app.ui.discover.ScrollHostState
import io.legado.app.ui.discover.ScrollPhase

/**
 * FU-249 发现页横向手卷容器视觉层（乙-6 发现页与导航，挂载 D21）。
 *
 * 〔消费契约〕只读引用 [ScrollHostState] / [ScrollPhase]；坐标、状态迁移、平台跳转
 * 全部归 host 侧 `ScrollHostStore`，本件不算迭代、不持 View、不 startActivity。
 *
 * 〔三态落点〕
 *  - 无内容（[ScrollPhase.EMPTY]）：骨架卡 + 「暂无内容」文案，不渲染空白页；
 *  - 加载（[ScrollPhase.LOADING]）：骨架卡占位，等待装载回填；
 *  - 失败（[ScrollPhase.ERROR]）：骨架 + 明确原因 + 重试入口（意图经 [onRetry] 回传装配层）。
 */

/** FU-249 手卷视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object ScrollVisualPlan {

    /** 无内容态文案（与规格「暂无内容」口径一致）。 */
    const val EMPTY_MESSAGE: String = "暂无内容"

    /** 失败态重试入口文案。 */
    const val RETRY_LABEL: String = "重试"

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR: String = "手卷装载失败"

    /** 骨架固定槽位数：非就绪态按此下限占位，保证手卷长度稳定。 */
    const val SKELETON_SLOTS: Int = 6

    /** 渲染落点封闭集。 */
    enum class ScrollRender {
        /** 无内容：空态骨架 + 文案。 */
        EMPTY,

        /** 加载中：骨架卡占位。 */
        LOADING,

        /** 就绪：卡槽位上屏。 */
        READY,

        /** 失败：骨架 + 原因 + 重试。 */
        ERROR,
    }

    /** 单行卡槽位视图模型（不可变）。 */
    data class ScrollSlotRow(
        val id: String,
        val title: String,
        val empty: Boolean,
        val skeleton: Boolean,
    )

    /** 手卷排布决策（不可变）。 */
    data class ScrollPlan(
        val render: ScrollRender,
        val rows: List<ScrollSlotRow>,
        val emptyMessage: String?,
        val errorMessage: String?,
        val retryVisible: Boolean,
        val skeletonSlots: Int,
    )

    /** 由 host 不可变快照推导手卷排布决策；失败 > 无数据 > 加载 > 就绪。 */
    fun plan(state: ScrollHostState): ScrollPlan {
        val render = when (state.phase) {
            ScrollPhase.ERROR -> ScrollRender.ERROR
            ScrollPhase.EMPTY -> ScrollRender.EMPTY
            ScrollPhase.LOADING -> ScrollRender.LOADING
            ScrollPhase.READY -> ScrollRender.READY
        }
        val rows = if (state.phase == ScrollPhase.READY) {
            readyRows(state)
        } else {
            skeletonRows(skeletonCount(state))
        }
        return ScrollPlan(
            render = render,
            rows = rows,
            emptyMessage = emptyMessage(state),
            errorMessage = errorMessage(state),
            retryVisible = retryVisible(state),
            skeletonSlots = skeletonCount(state),
        )
    }

    /** 就绪态槽位回读：顺序与 host 快照一致，空态卡标记透传。 */
    fun readyRows(state: ScrollHostState): List<ScrollSlotRow> =
        state.slots.map { slot ->
            ScrollSlotRow(
                id = slot.id,
                title = slot.title,
                empty = slot.empty,
                skeleton = false,
            )
        }

    /** 骨架占位行；下标稳定，便于复用与回读断言。 */
    fun skeletonRows(count: Int): List<ScrollSlotRow> =
        List(count.coerceAtLeast(0)) { index ->
            ScrollSlotRow(
                id = "skeleton-$index",
                title = "",
                empty = true,
                skeleton = true,
            )
        }

    /** 骨架槽位数：保留已回填长度，下限 [SKELETON_SLOTS] 保证手卷不长短抖动。 */
    fun skeletonCount(state: ScrollHostState): Int =
        state.slots.size.coerceAtLeast(SKELETON_SLOTS)

    /** 无内容态文案；非无数据态为 null。 */
    fun emptyMessage(state: ScrollHostState): String? =
        if (state.phase == ScrollPhase.EMPTY) EMPTY_MESSAGE else null

    /** 失败原因；空白落兜底文案；非失败态为 null。 */
    fun errorMessage(state: ScrollHostState): String? =
        when (state.phase) {
            ScrollPhase.ERROR -> state.error?.ifBlank { FALLBACK_ERROR }
            else -> null
        }

    /** 重试入口仅失败态可见可点。 */
    fun retryVisible(state: ScrollHostState): Boolean = state.phase == ScrollPhase.ERROR

    /** 槽位稳定标识回读（就绪态）。 */
    fun slotIds(state: ScrollHostState): List<String> = state.slots.map(ScrollCardSlot::id)
}

/**
 * FU-249 横向手卷 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onRetry 失败态重试意图回调；视觉层只登记意图，副作用归装配层。
 */
@Composable
fun ScrollView(
    state: ScrollHostState,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val plan = ScrollVisualPlan.plan(state)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            plan.rows.forEach { row ->
                BasicText(
                    text = row.title.ifEmpty { "骨架" },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        plan.emptyMessage?.let { message ->
            BasicText(
                text = message,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        plan.errorMessage?.let { message ->
            BasicText(
                text = message,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        if (plan.retryVisible) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable { onRetry() },
            ) {
                BasicText(text = ScrollVisualPlan.RETRY_LABEL)
            }
        }
    }
}
