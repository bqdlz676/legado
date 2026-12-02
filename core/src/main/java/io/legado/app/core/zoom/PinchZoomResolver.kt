package io.legado.app.core.zoom

import kotlin.math.abs

/**
 * 双指缩放档位求解器（core 纯 JVM 内核 · 只算数值，不做动画）。
 *
 * 〔为什么需要本文件〕阅读页 / 沙盘双指捏合时，上层只该拿到三件数：当前连续缩放系数、
 * 抬手后吸附 / 回弹 / 跳一档的档位结论、保持指下不动点的内容偏移；把档位吸附容差、
 * 速度跳档阈值、焦点保持公式与边界钳位口径收成纯函数簇，视觉层不各自复算口径。
 *
 * 〔分工边界〕本件不接收触摸事件、不持有动画、不读系统时钟 / 手势速度传感器；
 * 两指距离、焦点、旧偏移、旧系数、手指数、捏合速度变化全部由调用方作为纯数据传入。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机、无可变全局；同一 [PinchZoomRequest] 两次
 * [resolve] 必得同一 [PinchZoomResult]。不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`。
 */
object PinchZoomResolver {

    // —— 档位、容差与阈值集中定义（只此一处，禁散落魔法数）——

    /** 缩放系数下限：捏到此处不再缩小（对应标准档）。 */
    const val MIN_FACTOR: Double = 1.0

    /** 缩放系数上限：放到此处不再放大（对应极读档）。 */
    const val MAX_FACTOR: Double = 3.0

    /** 档位吸附容差：连续系数与最近档差值小于此值即吸附该档。规格未给数值，为兜底口径。 */
    const val SNAP_TOLERANCE: Double = 0.12

    /** 速度跳档阈值：捏合速度绝对值超过此值，按方向跳一档；规格未给数值，为兜底口径。 */
    const val SPEED_JUMP_THRESHOLD: Double = 0.35

    /** 浮点相等容差：档位回表比对用，避免 1.25 这类二进制误差误判档位非法。 */
    private const val TIER_MATCH_EPSILON: Double = 1e-9

    /**
     * 五档缩放倍率枚举；档位沿倍率升序排列，跳档只在相邻档之间移动。
     *
     * @param scale 该档缩放倍率（相对标准档的倍数）
     * @param label 档位中文名（留痕与调试用）
     */
    enum class ZoomLevel(
        val scale: Double,
        val label: String,
    ) {
        /** 标准档：1.0×，未放大。 */
        STANDARD(1.0, "标准"),

        /** 近读档：1.25×，轻度放大。 */
        CLOSE(1.25, "近读"),

        /** 大读档：1.5×，常规放大。 */
        LARGE(1.5, "大读"),

        /** 特读档：2.0×，深度放大。 */
        XL(2.0, "特读"),

        /** 极读档：3.0×，放大上限。 */
        MAX(3.0, "极读"),
    }

    /** 五档倍率列表（升序）；吸附 / 跳档 / 非法档比对都只认这一份。 */
    val LEVELS: List<ZoomLevel> = ZoomLevel.values().toList()

    /** 五档倍率数值表，供非法档回执打印；与 [LEVELS] 同序。 */
    private val LEVEL_SCALES: List<Double> = LEVELS.map { it.scale }

    /**
     * 抬手档位结论：吸附最近档 / 速度向前跳一档 / 速度向后跳一档 / 回弹当前档。
     */
    enum class TierDecision {
        /** 吸附到距离最近的档位。 */
        SNAP_NEAREST,

        /** 速度越过阈值且方向为张开：向上跳一档。 */
        JUMP_FORWARD,

        /** 速度越过阈值且方向为捏合：向下跳一档。 */
        JUMP_BACKWARD,

        /** 未达吸附条件、速度也未越阈值：回弹到当前档。 */
        REBOUND_CURRENT,
    }

    /**
     * 一次缩放求解的纯数据输入；调用方负责从手势序列采集，本件不读系统。
     *
     * @param initialSpan 手势起始两指距离（px）；≤0 或非有限数判非法
     * @param currentSpan 手势当前两指距离（px）；非有限数判非法
     * @param currentTier 当前所处档位倍率；必须落在五档之内，否则判档位非法
     * @param focusX 双指焦点在视口内的横坐标（px，视口坐标）
     * @param focusY 双指焦点在视口内的纵坐标（px，视口坐标）
     * @param oldOffsetX 变换前内容横向偏移（px，≤0）
     * @param oldOffsetY 变换前内容纵向偏移（px，≤0）
     * @param oldFactor 变换前缩放系数；≤0 或非有限数判非法
     * @param contentWidth 内容未缩放宽度（px）
     * @param contentHeight 内容未缩放高度（px）
     * @param viewportWidth 视口宽度（px）
     * @param viewportHeight 视口高度（px）
     * @param pointerCount 当前手势序列手指数；双指序列混入单指判非法
     * @param spanVelocity 捏合速度（相邻样本倍率差，正=张开放大，负=捏合缩小）；非有限数判非法
     */
    data class PinchZoomRequest(
        val initialSpan: Double,
        val currentSpan: Double,
        val currentTier: Double,
        val focusX: Double = 0.0,
        val focusY: Double = 0.0,
        val oldOffsetX: Double = 0.0,
        val oldOffsetY: Double = 0.0,
        val oldFactor: Double = MIN_FACTOR,
        val contentWidth: Double,
        val contentHeight: Double,
        val viewportWidth: Double,
        val viewportHeight: Double,
        val pointerCount: Int = 2,
        val spanVelocity: Double = 0.0,
    )

    /**
     * 求解入口：输入归并为唯一 sealed 结论。
     *
     * 归并顺序（前置分支命中即收口，不再向下编排）：
     * 1. 手指数 ≠ 2 → [PinchZoomResult.IllegalPointerCount]；
     * 2. 距离 / 旧系数 / 速度含非有限数，或初始距离 ≤ 0 → [PinchZoomResult.IllegalInput]，指字段；
     * 3. 当前档不在五档 → [PinchZoomResult.IllegalTier]；
     * 4. 内容宽高均不大于视口 → [PinchZoomResult.NoZoomNeeded]，系数固定 1.0；
     * 5. 正常求解：连续系数钳到 [MIN_FACTOR, MAX_FACTOR]，按吸附 / 速度跳档 / 回弹定档，
     *    再按焦点保持公式算偏移并钳进内容边界。
     */
    fun resolve(request: PinchZoomRequest): PinchZoomResult {
        if (request.pointerCount != 2) {
            return PinchZoomResult.IllegalPointerCount(
                "手指数非法：双指序列混入 ${request.pointerCount} 指事件，不受理"
            )
        }

        val badField = firstInvalidField(request)
        if (badField != null) {
            return PinchZoomResult.IllegalInput(badField.second, badField.first)
        }

        val currentLevel = levelOf(request.currentTier)
        if (currentLevel == null) {
            return PinchZoomResult.IllegalTier(
                "档位非法：倍率 ${request.currentTier} 不在五档 $LEVEL_SCALES 之内"
            )
        }

        if (request.contentWidth <= request.viewportWidth &&
            request.contentHeight <= request.viewportHeight
        ) {
            return PinchZoomResult.NoZoomNeeded(
                factor = MIN_FACTOR,
                offsetX = 0.0,
                offsetY = 0.0,
                notes = listOf("内容尺寸不大于视口：无需缩放，系数固定 1.0，偏移归零"),
            )
        }

        val rawFactor = request.currentSpan / request.initialSpan
        val notes = mutableListOf<String>()
        val factor = clampFactor(rawFactor, notes)
        val (targetLevel, decision) = settleTier(factor, request, currentLevel, notes)

        val offsetX = clampOffset(
            focusPreservedOffset(
                request.focusX, request.oldOffsetX, factor, request.oldFactor
            ),
            factor, request.contentWidth, request.viewportWidth, notes, "横向"
        )
        val offsetY = clampOffset(
            focusPreservedOffset(
                request.focusY, request.oldOffsetY, factor, request.oldFactor
            ),
            factor, request.contentHeight, request.viewportHeight, notes, "纵向"
        )

        return PinchZoomResult.Resolved(
            factor = factor,
            level = targetLevel,
            decision = decision,
            offsetX = offsetX,
            offsetY = offsetY,
            notes = notes,
        )
    }

    /**
     * 连续系数钳到 [MIN_FACTOR, MAX_FACTOR]；越界时在 notes 留痕。
     * 暴露为公开纯函数：调用方在移动流中可单测上下限钳位口径，不依赖整条结论。
     */
    fun clampFactor(raw: Double, notes: MutableList<String>? = null): Double {
        if (raw < MIN_FACTOR) {
            notes?.add("下限钳位：连续系数 $raw 低于 $MIN_FACTOR，钳到 $MIN_FACTOR")
            return MIN_FACTOR
        }
        if (raw > MAX_FACTOR) {
            notes?.add("上限钳位：连续系数 $raw 高于 $MAX_FACTOR，钳到 $MAX_FACTOR")
            return MAX_FACTOR
        }
        return raw
    }

    /**
     * 倍率回表查档；差值在 [TIER_MATCH_EPSILON] 内视为同档，查无返回 null。
     * 暴露为公开纯函数，供档位合法性比对与单测直接调用。
     */
    fun levelOf(scale: Double): ZoomLevel? =
        LEVELS.firstOrNull { abs(it.scale - scale) <= TIER_MATCH_EPSILON }

    /** 取离给定系数最近的档位；暴露为公开纯函数，供吸附比对与单测直接调用。 */
    fun nearestLevel(factor: Double): ZoomLevel =
        LEVELS.minByOrNull { abs(it.scale - factor) } ?: ZoomLevel.STANDARD

    /**
     * 焦点保持偏移：offset' = focus - (focus - oldOffset) × newFactor / oldFactor，
     * 使双指焦点下的内容点在缩放前后保持不动。oldFactor 由调用方保证 >0（非法分支已收口）。
     */
    fun focusPreservedOffset(
        focus: Double,
        oldOffset: Double,
        newFactor: Double,
        oldFactor: Double,
    ): Double = focus - (focus - oldOffset) * (newFactor / oldFactor)

    /** 逐项校验非法入参：返回字段名与可读说明；全部合法返回 null。 */
    private fun firstInvalidField(req: PinchZoomRequest): Pair<String, String>? {
        if (!req.initialSpan.isFinite()) {
            return "initialSpan" to "入参非法：初始两指距离非有限数（NaN / Inf）"
        }
        if (!req.currentSpan.isFinite()) {
            return "currentSpan" to "入参非法：当前两指距离非有限数（NaN / Inf）"
        }
        if (!req.oldFactor.isFinite() || req.oldFactor <= 0.0) {
            return "oldFactor" to "入参非法：旧系数 ${req.oldFactor} 非有限或 ≤0"
        }
        if (!req.spanVelocity.isFinite()) {
            return "spanVelocity" to "入参非法：捏合速度非有限数（NaN / Inf）"
        }
        if (req.initialSpan <= 0.0) {
            return "initialSpan" to "入参非法：初始两指距离 ${req.initialSpan} ≤0"
        }
        return null
    }

    /**
     * 抬手定档：先看吸附容差，再看速度跳档，都不满足则回弹当前档。
     * 首尾档被速度跳档顶到边界时钳位不动，并在 notes 留痕。
     */
    private fun settleTier(
        factor: Double,
        request: PinchZoomRequest,
        current: ZoomLevel,
        notes: MutableList<String>,
    ): Pair<ZoomLevel, TierDecision> {
        val nearest = nearestLevel(factor)
        if (abs(nearest.scale - factor) < SNAP_TOLERANCE) {
            notes.add(
                "档位吸附：连续系数 $factor 距 ${nearest.label} 档 ${nearest.scale} " +
                    "小于容差 $SNAP_TOLERANCE，吸附该档"
            )
            return nearest to TierDecision.SNAP_NEAREST
        }

        if (abs(request.spanVelocity) >= SPEED_JUMP_THRESHOLD) {
            val forward = request.spanVelocity > 0.0
            val jumped = jumpOneTier(current, forward)
            if (jumped != current) {
                notes.add(
                    "速度跳档：速度 ${request.spanVelocity} 越过阈值 $SPEED_JUMP_THRESHOLD，" +
                        "按方向跳一档至 ${jumped.label}"
                )
                return jumped to if (forward) TierDecision.JUMP_FORWARD else TierDecision.JUMP_BACKWARD
            }
            notes.add(
                "速度跳档：已处${if (forward) "上限" else "下限"}档，" +
                    "钳位不再${if (forward) "上" else "下"}探"
            )
            return current to TierDecision.REBOUND_CURRENT
        }

        notes.add(
            "回弹保持：连续系数 $factor 不在任何档吸附容差内，速度未越阈值，" +
                "回弹当前档 ${current.label}"
        )
        return current to TierDecision.REBOUND_CURRENT
    }

    /** 沿倍率方向跳一档：向上取后一档、向下取前一档；首尾档钳位不动。 */
    private fun jumpOneTier(current: ZoomLevel, forward: Boolean): ZoomLevel {
        val index = LEVELS.indexOf(current)
        val target = if (forward) index + 1 else index - 1
        return LEVELS.getOrElse(target) { current }
    }

    /**
     * 偏移边界钳位：缩放后内容不大于视口时偏移归零；否则偏移夹在
     * [viewport - scaledContent, 0] 内，越界在 notes 留痕。
     */
    private fun clampOffset(
        rawOffset: Double,
        factor: Double,
        contentSize: Double,
        viewportSize: Double,
        notes: MutableList<String>,
        axisLabel: String,
    ): Double {
        val scaled = contentSize * factor
        if (scaled <= viewportSize) {
            notes.add("${axisLabel}偏移归零：缩放后内容 $scaled 不大于视口 $viewportSize，偏移取 0")
            return 0.0
        }
        val minOffset = viewportSize - scaled
        if (rawOffset > 0.0) {
            notes.add("${axisLabel}边界钳位：偏移 $rawOffset 越过上界 0.0，钳到 0.0")
            return 0.0
        }
        if (rawOffset < minOffset) {
            notes.add("${axisLabel}边界钳位：偏移 $rawOffset 越过下界 $minOffset，钳到该下界")
            return minOffset
        }
        return rawOffset
    }
}

/**
 * 求解结论封闭集合：边界全部落类型，禁 null / 静默降级 / 空白态。
 *
 * - [Resolved]：正常收口，带连续系数、目标档、档位结论、焦点保持偏移与留痕；
 * - [IllegalInput]：输入非法（距离 ≤0 / NaN / Inf / 旧系数非法），[field] 指名字段；
 * - [IllegalTier]：当前档不在五档之内；
 * - [NoZoomNeeded]：内容尺寸不大于视口，无需缩放，系数固定 1.0；
 * - [IllegalPointerCount]：双指序列混入单指或其他手指数。
 */
sealed interface PinchZoomResult {

    /**
     * 正常收口：一次缩放取用的完整数值。
     *
     * @param factor 连续缩放系数，已钳到 [PinchZoomResolver.MIN_FACTOR, PinchZoomResolver.MAX_FACTOR]
     * @param level 抬手后落定的档位
     * @param decision 档位结论（吸附 / 跳档 / 回弹）
     * @param offsetX 焦点保持后的内容横向偏移（px，已钳进内容边界）
     * @param offsetY 焦点保持后的内容纵向偏移（px，已钳进内容边界）
     * @param notes 钳位 / 吸附 / 回弹原因留痕；无留痕时为空表
     */
    data class Resolved(
        val factor: Double,
        val level: PinchZoomResolver.ZoomLevel,
        val decision: PinchZoomResolver.TierDecision,
        val offsetX: Double,
        val offsetY: Double,
        val notes: List<String>,
    ) : PinchZoomResult

    /**
     * 输入非法收口：不猜档、不兜底系数，[field] 标明是哪一个入参越界。
     *
     * @param reason 非法样本与口径的可读说明
     * @param field 越界字段名（initialSpan / currentSpan / oldFactor / spanVelocity）
     */
    data class IllegalInput(
        val reason: String,
        val field: String?,
    ) : PinchZoomResult

    /**
     * 档位非法收口：当前档倍率不在五档之内，不就近猜档。
     *
     * @param reason 非法倍率与五档清单的可读说明
     */
    data class IllegalTier(val reason: String) : PinchZoomResult

    /**
     * 无需缩放收口：内容尺寸不大于视口，系数固定 1.0，偏移归零。
     *
     * @param factor 固定为 [PinchZoomResolver.MIN_FACTOR]
     * @param offsetX 横向偏移（固定 0.0）
     * @param offsetY 纵向偏移（固定 0.0）
     * @param notes 收口原因留痕
     */
    data class NoZoomNeeded(
        val factor: Double,
        val offsetX: Double,
        val offsetY: Double,
        val notes: List<String>,
    ) : PinchZoomResult

    /**
     * 手指数非法收口：双指序列混入单指（或非双指）事件，整条手势不受理。
     *
     * @param reason 实际手指数与口径的可读说明
     */
    data class IllegalPointerCount(val reason: String) : PinchZoomResult
}
