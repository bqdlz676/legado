package io.legado.app.ui.map.globe.astro.contract

/**
 * 异象演出在播状态（宿主五槽不可变快照，纯 JVM，零平台依赖）。
 *
 * 〔五槽对应内核子层序，方案「异象宿主层接线方案」§2〕
 * - 槽 1 高亮集 [highlightIds]：主体天体 id 集合，贴星点层之上；
 * - 槽 2 脉冲集 [pulseIds] + [pulseStartMs]：呼吸环，帧时钟基准对齐渲染入口 nowMs；
 * - 槽 3 特效迹 [galaxyOn] / [dustOn] / [meteorOn] + [trimmedLayers]：银河 / 尘粒 /
 *   流星开关与被降档裁掉的层键留痕；
 * - 槽 4 注记 [textKey] + 史源锚点快照：文案键不含展示句；有源锚点四字段可回跳；
 * - 槽 5 异常时间轴 [segment] / [progressMs] / [totalDurationMs] / [alreadyPlaying]
 *   + 复位基线六字段：三段驱动帧间插值，结束逐字段复原。
 *
 * 〔低分配口径〕与 [SkyFrame] 一致：只装标量与 id 集合，星体由 StarStore 按 id 取，
 * 快照不持星对象列表；全部 `val`，装配后渲染层不得回写。
 *
 * 边界：本件只做状态搬运，不做词表匹配 / 历表计算 / 成立判定 / 史源反查；段键与裁层键
 * 用字符串透传，不复制内核枚举（W22：同义实现禁静默并存）。
 */
data class AnomalyStageState(
    val anomalyId: String?,
    // 槽 1 · 高亮集
    val highlightIds: Set<String>,
    // 槽 2 · 脉冲集
    val pulseIds: Set<String>,
    val pulseStartMs: Long,
    // 槽 3 · 特效迹
    val galaxyOn: Boolean,
    val dustOn: Boolean,
    val meteorOn: Boolean,
    val trimmedLayers: List<String>,
    // 槽 4 · 注记 + 史源锚点快照
    val textKey: String?,
    val sourceBook: String?,
    val sourceSection: String?,
    val sourceLineNo: Int?,
    val sourceQuote: String?,
    val sourceResolved: Boolean,
    // 槽 5 · 异常时间轴 + 复位基线
    val segment: String,
    val progressMs: Long,
    val totalDurationMs: Long,
    val alreadyPlaying: Boolean,
    val resetSelectedId: String?,
    val resetCenterRaDeg: Double,
    val resetCenterDecDeg: Double,
    val resetFovDeg: Double,
    val resetSkyBlend: Float,
    val resetMagLimit: Float,
) {

    /** 是否有在播异象；false 时空态短路，不画高亮 / 脉冲 / 迹 / 注记。 */
    val isActive: Boolean get() = anomalyId != null && segment != SEGMENT_IDLE

    companion object {
        /** 未演出 / 已收束：空态。 */
        const val SEGMENT_IDLE: String = "IDLE"

        /** 起兴段。 */
        const val SEGMENT_OPENING: String = "OPENING"

        /** 极盛段。 */
        const val SEGMENT_CLIMAX: String = "CLIMAX"

        /** 收束段。 */
        const val SEGMENT_CLOSING: String = "CLOSING"

        /** 合法段键闭包；非法 / 缺失回退 [SEGMENT_IDLE]。 */
        val VALID_SEGMENTS: Set<String> = setOf(
            SEGMENT_IDLE, SEGMENT_OPENING, SEGMENT_CLIMAX, SEGMENT_CLOSING,
        )

        /** 空态工厂：无在播异象，各槽归零，复位基线取零值。 */
        val IDLE: AnomalyStageState = AnomalyStageState(
            anomalyId = null,
            highlightIds = emptySet(),
            pulseIds = emptySet(),
            pulseStartMs = 0L,
            galaxyOn = false,
            dustOn = false,
            meteorOn = false,
            trimmedLayers = emptyList(),
            textKey = null,
            sourceBook = null,
            sourceSection = null,
            sourceLineNo = null,
            sourceQuote = null,
            sourceResolved = false,
            segment = SEGMENT_IDLE,
            progressMs = 0L,
            totalDurationMs = 0L,
            alreadyPlaying = false,
            resetSelectedId = null,
            resetCenterRaDeg = Double.NaN,
            resetCenterDecDeg = Double.NaN,
            resetFovDeg = Double.NaN,
            resetSkyBlend = 0f,
            resetMagLimit = SkyParams.MAG_BRIGHT_ENTITY,
        )

        /** 段键归一：不在闭包内回退 [SEGMENT_IDLE]，不抛、不返 null。 */
        fun segmentOf(raw: String?): String =
            raw?.takeIf { it in VALID_SEGMENTS } ?: SEGMENT_IDLE
    }
}
