package io.legado.app.ui.main

import androidx.compose.ui.geometry.Offset
import io.legado.app.core.globe.LabelAnchorSlot
import io.legado.app.core.globe.LayoutLabelInput
import io.legado.app.core.globe.LayoutPlacedLabel
import io.legado.app.core.globe.MapLabelLayout
import io.legado.app.core.globe.MapLabelLayoutResult
import androidx.compose.ui.graphics.Color

/**
 * 战役地形层 · 标注文字标签排布桥接（ui/main 独占）。
 *
 * 〔分工〕避让 / 八候选位试位 / 缩字降档 / 拥挤剔除全走 core 公开内核 [MapLabelLayout]；
 * 本件只做输入归一（优先级 / 缩放阈值过滤 / 估算尺寸）与结果回包，不抄第二份矩形相交或
 * 候选位次序算法。文字实测宽度、画布描字、底衬 / 描边绘制归渲染层（[TerrainGlobeView]）。
 *
 * 〔缩放阈值〕军队棋子标签在低缩放档（远视野）隐藏，只留战役中心与胜负目标；阈值之上
 * 按内核八候选位错位避让，避让不开再剔除，不画占位方块。
 */
object TerrainLabelLayer {

    /** 军队标签放出的最低缩放档：低于此档远视野只留中心 / 目标，避免棋子名压成一团。 */
    const val MIN_ARMY_LABEL_ZOOM: Int = 5

    /**
     * 排布一帧标注。
     *
     * @param inputs 标注输入（锚点屏幕坐标、估算宽高、优先级、势力色）
     * @param viewportW 视口宽（px）
     * @param viewportH 视口高（px）
     * @param zoom 当前点位缩放档（target.zoom）；军队标签按阈值过滤
     * @return 可上屏标注快照；被内核剔除 / 密度过滤的标注不出现在结果表
     */
    fun plan(
        inputs: List<TerrainLabelInput>,
        viewportW: Float,
        viewportH: Float,
        zoom: Int,
    ): List<TerrainLabelPlaced> {
        if (inputs.isEmpty() || viewportW <= 0f || viewportH <= 0f) return emptyList()

        // 缩放阈值过滤：远视野隐藏军队标签；中心 / 目标不受阈值压制。
        val eligible = inputs.filter {
            it.kind != CampaignMarkerKind.ARMY || zoom >= MIN_ARMY_LABEL_ZOOM
        }
        if (eligible.isEmpty()) return emptyList()

        val kernelInputs = eligible.map { label ->
            LayoutLabelInput(
                id = label.id,
                name = label.name,
                priority = label.priorityRank,
                anchorX = label.anchor.x.toDouble(),
                anchorY = label.anchor.y.toDouble(),
                baseWidth = label.baseWidth,
                baseHeight = label.baseHeight,
            )
        }

        val result = MapLabelLayout.arrange(
            labels = kernelInputs,
            pageWidth = viewportW.toDouble(),
            pageHeight = viewportH.toDouble(),
            config = io.legado.app.core.globe.LayoutConfig.Default,
        )

        val placed = when (result) {
            is MapLabelLayoutResult.Placed -> result.labels
            is MapLabelLayoutResult.Crowded -> result.labels
            is MapLabelLayoutResult.Degraded -> result.labels
            is MapLabelLayoutResult.InsufficientData -> emptyList()
        }
        return placed.mapNotNull { it.toShell(eligible) }
    }

    /** 内核快照 → 壳层回包；按 id 回查势力色与原始类别，查不到则丢弃（不猜色）。 */
    private fun LayoutPlacedLabel.toShell(
        eligible: List<TerrainLabelInput>,
    ): TerrainLabelPlaced? {
        val source = eligible.firstOrNull { it.id == id } ?: return null
        return TerrainLabelPlaced(
            id = id,
            displayName = displayName,
            anchor = Offset(anchorX.toFloat(), anchorY.toFloat()),
            rectLeft = rect.x0.toFloat(),
            rectTop = rect.y0.toFloat(),
            rectRight = rect.x1.toFloat(),
            rectBottom = rect.y1.toFloat(),
            slot = slot,
            color = source.color,
            tierIndex = tierIndex,
        )
    }
}

/**
 * 标注输入（不可变快照）。
 *
 * @param id 回显标识（避让排队破平键）
 * @param name 展示名
 * @param kind 标注类别（决定优先级与缩放阈值过滤）
 * @param anchor 锚点屏幕坐标（棋子 / 目标投影点）
 * @param baseWidth 估算宽（px，内核避让矩形用）
 * @param baseHeight 估算高（px）
 * @param color 势力 token 色（渲染层描字 / 点位共用）
 */
data class TerrainLabelInput(
    val id: String,
    val name: String,
    val kind: CampaignMarkerKind,
    val anchor: Offset,
    val baseWidth: Double,
    val baseHeight: Double,
    val color: Color,
) {
    /** 优先级秩：中心 1（最高）> 目标 2 > 军队 3；对齐内核 LabelTier.rank 口径。 */
    val priorityRank: Int = when (kind) {
        CampaignMarkerKind.CENTER -> 1
        CampaignMarkerKind.OBJECTIVE -> 2
        CampaignMarkerKind.ARMY -> 3
    }
}

/**
 * 已落位标注回包（不可变快照）。
 *
 * @param displayName 落位展示名（可能已缩字 / 缩短，以内核 presentation 为准）
 * @param rectLeft/Top/Right/Bottom 避让矩形版心坐标（px）
 * @param slot 八候选位之一（相对锚点方位）
 * @param color 势力 token 色
 * @param tierIndex 命中字号档下标（对应内核档表）
 */
data class TerrainLabelPlaced(
    val id: String,
    val displayName: String,
    val anchor: Offset,
    val rectLeft: Float,
    val rectTop: Float,
    val rectRight: Float,
    val rectBottom: Float,
    val slot: LabelAnchorSlot,
    val color: Color,
    val tierIndex: Int,
)
