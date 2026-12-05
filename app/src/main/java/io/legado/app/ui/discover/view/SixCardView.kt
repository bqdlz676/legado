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
import io.legado.app.ui.discover.CardKind
import io.legado.app.ui.discover.CardSlotInteraction
import io.legado.app.ui.discover.ScrollPhase
import io.legado.app.ui.discover.SixCardState

/**
 * FU-250 发现页六类卡视觉层（乙-6 发现页与导航，挂载 D21）。
 *
 * 〔六类〕[CardKind]：今日 / 人物 / 地点 / 典故 / 书籍 / 专题，顺序即手卷排布顺序。
 * 〔空态口径〕每一类都必须有空态卡占位（不是不显示）：数据缺失时该卡交互落
 * [CardSlotInteraction.EMPTY]，槽位不摘除，手卷长度稳定。
 *
 * 〔消费契约〕只读引用 [SixCardState]；容器行为适配归 host 侧，本件不接 FU-202 容器、
 * 不造演示数据、不持 View。
 */

/** FU-250 六类卡视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object SixCardVisualPlan {

    /** 六类排布顺序（与 [CardKind.entries] 同序）。 */
    val CARD_ORDER: List<CardKind> = CardKind.entries.toList()

    /** 失败原因空白兜底文案。 */
    const val FALLBACK_ERROR: String = "推荐内容装载失败"

    /** 单行六类卡视图模型（不可变）。 */
    data class SixCardRow(
        val kind: CardKind,
        val title: String,
        val subtitle: String,
        val interaction: CardSlotInteraction,
        val empty: Boolean,
        val skeleton: Boolean,
    )

    /** 六类卡排布决策（不可变）。 */
    data class SixCardPlan(
        val rows: List<SixCardRow>,
        val emptyCardCount: Int,
        val allSlotsPresent: Boolean,
        val errorMessage: String?,
    )

    /** 由 host 不可变快照推导六类行；任何阶段六类槽位齐全，缺类补空态卡。 */
    fun plan(state: SixCardState): SixCardPlan {
        val skeleton = state.phase != ScrollPhase.READY
        val rows = rows(state, skeleton = skeleton)
        return SixCardPlan(
            rows = rows,
            emptyCardCount = rows.count { it.empty },
            allSlotsPresent = rows.size == CardKind.entries.size,
            errorMessage = errorMessage(state),
        )
    }

    /** 六类行；顺序固定为 [CARD_ORDER]，键集恒等于六类枚举。 */
    fun rows(state: SixCardState, skeleton: Boolean): List<SixCardRow> =
        CARD_ORDER.map { kind ->
            val slot = state.cards[kind]
            SixCardRow(
                kind = kind,
                title = slot?.title ?: emptyTitle(kind),
                subtitle = slot?.subtitle.orEmpty(),
                interaction = slot?.interaction ?: CardSlotInteraction.EMPTY,
                empty = slot?.interaction == CardSlotInteraction.EMPTY,
                skeleton = skeleton,
            )
        }

    /** 取某一类行；恒不返回 null（缺类补空态卡）。 */
    fun rowFor(state: SixCardState, kind: CardKind): SixCardRow =
        rows(state, skeleton = state.phase != ScrollPhase.READY).first { it.kind == kind }

    /** 六类空态卡是否全部在位（占位不摘除）。 */
    fun allSlotsPresent(state: SixCardState): Boolean =
        CARD_ORDER.all { state.cards.containsKey(it) }

    /** 当前空态卡条数。 */
    fun emptyCardCount(state: SixCardState): Int =
        state.cards.values.count { it.interaction == CardSlotInteraction.EMPTY }

    /** 失败原因；非失败态为 null。 */
    fun errorMessage(state: SixCardState): String? =
        when (state.phase) {
            ScrollPhase.ERROR -> state.error?.ifBlank { FALLBACK_ERROR }
            else -> null
        }

    /** 类别首屏中文标签。 */
    fun kindLabel(kind: CardKind): String = when (kind) {
        CardKind.TODAY -> "今日"
        CardKind.PERSON -> "人物"
        CardKind.PLACE -> "地点"
        CardKind.ALLUSION -> "典故"
        CardKind.BOOK -> "书籍"
        CardKind.TOPIC -> "专题"
    }

    /** 缺类兜底空态标题（与 host 侧默认空态口径一致）。 */
    fun emptyTitle(kind: CardKind): String = when (kind) {
        CardKind.TODAY -> "今日暂无内容"
        CardKind.PERSON -> "暂无人物推荐"
        CardKind.PLACE -> "暂无地点推荐"
        CardKind.ALLUSION -> "暂无典故推荐"
        CardKind.BOOK -> "暂无书籍推荐"
        CardKind.TOPIC -> "暂无专题推荐"
    }
}

/**
 * FU-250 六类卡 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onSelect 选中某类卡意图回调；跳转归装配层，视觉层不做路由。
 */
@Composable
fun SixCardView(
    state: SixCardState,
    modifier: Modifier = Modifier,
    onSelect: (CardKind) -> Unit = {},
) {
    val plan = SixCardVisualPlan.plan(state)
    Column(modifier = modifier.fillMaxWidth()) {
        plan.rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(row.kind) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                BasicText(text = SixCardVisualPlan.kindLabel(row.kind))
                BasicText(
                    text = "　${row.title}",
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        plan.errorMessage?.let { message ->
            BasicText(
                text = message,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
