package io.legado.app.core.sheet

/**
 * 半屏卡片三档高度吸附器（core 纯 JVM 功能模块）。
 *
 * 为什么存在：跟手拖拽与抛掷手势归视觉层，松手后落在哪一档（低 / 中 / 高 / 全屏）必须由
 * 功能侧纯函数裁定，避免每个卡片组件各写一套吸附口径。本模块只算数值——落点档位、吸附后
 * 高度、是否贴合内容、是否还可上拖；不绘制、不监听手势、不持有任何平台类型。
 *
 * 〔规格口径与兜底说明〕
 * 切片-11《半屏Sheet》仅给定「Sheet 最大高度 = 屏幕 × 60%」（切片-11-半屏Sheet.md:18），
 * 未给三档比例；切片-25《卡片设计规格》十二类卡片中无「半屏卡片」整段。低 / 中 / 高三档
 * 比例按任务缺省兜底 0.35 / 0.55 / 0.80，全屏 1.00，集中在 [SheetTier] 定义；抛掷速度
 * 阈值规格同样未给，兜底 [SheetHeightSnapper.FLING_VELOCITY_PX_PER_SEC]。旧 60% 口径与新
 * 高档 0.80 / 全屏 1.00 的冲突留待调度层裁决（见交付报告「未验证项与交接」）。
 */
object SheetHeightSnapper {

    /**
     * 抛掷速度阈值（px/s）：|松手速度| 超过该值即按方向跳相邻档，而非就近吸附（抛掷语义）。
     * 为什么集中在此：阈值是手势手感的唯一来源，散落各处会出现同一卡片两种抛动手感；
     * 规格未给数字，按任务兜底取值，视觉侧调手感只改这一处。
     */
    const val FLING_VELOCITY_PX_PER_SEC: Double = 500.0

    /**
     * 比较容差（占屏比例）：差值小于该值视为等高，避免浮点抖动把临界帧误判成档位缺失或到顶。
     * 为什么需要：屏高为 px 浮点，档位高 = 屏高 × 比例，两次计算末位可能抖动。
     */
    const val COMPARE_EPSILON: Double = 1e-6

    /**
     * 吸附主入口：输入屏高、当前高、拖动增量、抛掷速度与内容预估行高集合，输出 sealed 结论。
     *
     * 纯函数、确定性：不读全局状态、不调平台 API，同一输入两次调用结论逐字段一致。
     *
     * @param request 吸附请求（字段语义见 [SnapRequest]）
     * @return [SnapOutcome] 封闭集合；非法输入一律走对应非法态，不返回 null、不静默降级
     */
    fun snap(request: SnapRequest): SnapOutcome {
        val screenHeight = request.screenHeight
        // 边界①：屏高 ≤ 0 或非有限值，没有任何档位可算，直接回非法态。
        if (!screenHeight.isFinite() || screenHeight <= 0.0) {
            return SnapOutcome.ScreenHeightInvalid
        }

        // 边界②：拖动增量 / 抛掷速度为 NaN / Inf 属于坏输入，不参与比较、不入库。
        if (!request.dragDelta.isFinite()) {
            return SnapOutcome.InputInvalid(field = "dragDelta", rawValue = request.dragDelta)
        }
        if (!request.velocityPxPerSec.isFinite()) {
            return SnapOutcome.InputInvalid(field = "velocityPxPerSec", rawValue = request.velocityPxPerSec)
        }

        val contentMinHeight = request.contentMinHeight
        // 边界③：内容最小可行高超过屏高；给出超出量，core 不裁切、不收折，交视觉侧滚动处置。
        if (!contentMinHeight.isFinite() || contentMinHeight > screenHeight + COMPARE_EPSILON * screenHeight) {
            val excess = if (contentMinHeight.isFinite()) contentMinHeight - screenHeight else Double.POSITIVE_INFINITY
            return SnapOutcome.ContentOverScreen(
                contentMinHeight = contentMinHeight,
                screenHeight = screenHeight,
                excess = excess,
            )
        }

        val currentHeight = request.currentHeight
        // 边界④：当前高落在 [0, 屏高] 区间之外（或非有限值），档位归属缺失。
        val lowerBound = -COMPARE_EPSILON * screenHeight
        val upperBound = screenHeight + COMPARE_EPSILON * screenHeight
        if (!currentHeight.isFinite() || currentHeight < lowerBound || currentHeight > upperBound) {
            return SnapOutcome.TierMissing(currentHeight = currentHeight)
        }

        // 方向判定：优先跟拖动增量；增量为 0 时退而看抛掷速度；两者皆 0 为中性（不做方向过滤）。
        val draggingUp: Boolean? = when {
            request.dragDelta > 0.0 -> true
            request.dragDelta < 0.0 -> false
            request.velocityPxPerSec > 0.0 -> true
            request.velocityPxPerSec < 0.0 -> false
            else -> null
        }

        val fullTarget = screenHeight * SheetTier.FULL.fraction
        val atTop = currentHeight >= fullTarget - COMPARE_EPSILON * screenHeight
        // 边界⑤：已到全屏仍向上拖 / 上抛，不再上移，回告视觉侧停在顶档。
        if (atTop && draggingUp == true && (request.dragDelta > 0.0 || request.velocityPxPerSec > 0.0)) {
            return SnapOutcome.AlreadyAtTop
        }

        val lowTarget = screenHeight * SheetTier.LOW.fraction
        // 各档调整后目标高：中档 / 高档在内容不足时贴合内容高；全屏按档位比例落位，
        // 低档托底不低于低档高；未给内容行（contentMinHeight = 0）一律不贴合。
        fun adjustedTarget(tier: SheetTier): Pair<Double, Boolean> {
            val rawTarget = screenHeight * tier.fraction
            if (tier == SheetTier.LOW || tier == SheetTier.FULL) {
                return rawTarget to false
            }
            if (contentMinHeight <= 0.0) {
                return rawTarget to false
            }
            if (contentMinHeight >= rawTarget - COMPARE_EPSILON * screenHeight) {
                return rawTarget to false
            }
            val fitted = contentMinHeight.coerceAtLeast(lowTarget)
            return fitted to (fitted < rawTarget - COMPARE_EPSILON * screenHeight)
        }

        val flingUp = request.velocityPxPerSec > FLING_VELOCITY_PX_PER_SEC
        val flingDown = request.velocityPxPerSec < -FLING_VELOCITY_PX_PER_SEC

        // 就近基准档：与当前高距离最近的档位（方向一致过滤见下方选择）。
        val nearest = SheetTier.entries.minByOrNull { tier ->
            kotlin.math.abs(currentHeight - adjustedTarget(tier).first)
        } ?: SheetTier.LOW

        val chosen = when {
            // 抛掷语义：速度过阈值时按速度方向取相邻档，而不是就近档；到顶 / 到底钳位不越界。
            flingUp -> SheetTier.entries.getOrNull(nearest.ordinal + 1) ?: SheetTier.FULL
            flingDown -> SheetTier.entries.getOrNull(nearest.ordinal - 1) ?: SheetTier.LOW
            else -> nearestByDirection(draggingUp, currentHeight) { tier -> adjustedTarget(tier) }
        }

        val (snappedHeight, contentFitted) = adjustedTarget(chosen)
        val canDragUp = chosen != SheetTier.FULL && snappedHeight < fullTarget - COMPARE_EPSILON * screenHeight

        return SnapOutcome.Snapped(
            tier = chosen,
            snappedHeight = snappedHeight,
            targetHeight = screenHeight * chosen.fraction,
            contentFitted = contentFitted,
            canDragUp = canDragUp,
        )
    }

    /**
     * 非抛掷时的就近 + 方向一致选档：上拖优先取不低于当前高的最近档，下拖优先取不高于当前高的最近档；
     * 方向为中性（增量 / 速度皆 0）时不过滤；同方向无候选时退回全局最近档（避免方向过滤把可选档清空）。
     */
    private fun nearestByDirection(
        draggingUp: Boolean?,
        currentHeight: Double,
        adjustedTarget: (SheetTier) -> Pair<Double, Boolean>,
    ): SheetTier {
        val candidates = if (draggingUp == null) {
            SheetTier.entries
        } else {
            SheetTier.entries.filter { tier ->
                val target = adjustedTarget(tier).first
                if (draggingUp) target >= currentHeight - COMPARE_EPSILON * currentHeight.coerceAtLeast(1.0)
                else target <= currentHeight + COMPARE_EPSILON * currentHeight.coerceAtLeast(1.0)
            }
        }
        val pool = candidates.ifEmpty { SheetTier.entries }
        return pool.minByOrNull { tier ->
            kotlin.math.abs(currentHeight - adjustedTarget(tier).first)
        } ?: SheetTier.LOW
    }
}

/**
 * 吸附档位：低 / 中 / 高 / 全屏 四档。
 *
 * @param fraction 该档目标高度占屏比例；集中定义于本枚举，规格未给三档数字时按任务缺省兜底
 */
enum class SheetTier(
    val fraction: Double,
) {
    /** 低档：贴底停留的最小展开态，也是内容贴合的托底高度。 */
    LOW(0.35),

    /** 中档：半屏常用浏览态。 */
    MID(0.55),

    /** 高档：接近全屏的详览态。 */
    HIGH(0.80),

    /** 全屏档：整屏展开；本档不再可上拖。 */
    FULL(1.00),
}

/**
 * 吸附输入请求：屏高、当前高、拖动增量、抛掷速度、内容预估行高集合全部由调用方折算成 px 传入。
 *
 * @param screenHeight 屏幕可用高度（px）；须有限且 > 0
 * @param currentHeight 松手前 Sheet 当前高度（px）
 * @param dragDelta 本次手势拖动增量（px）；正值 = 上拖（增高方向），负值 = 下拖（降低方向）
 * @param velocityPxPerSec 松手瞬间抛掷速度（px/s）；正值 = 上抛（展开），负值 = 下甩（收起）
 * @param contentLineHeights 内容预估行高集合（px）；求和即内容最小可行高，标题 / 间距由调用方折算入行高
 */
data class SnapRequest(
    val screenHeight: Double,
    val currentHeight: Double,
    val dragDelta: Double,
    val velocityPxPerSec: Double,
    val contentLineHeights: List<Double>,
) {
    /** 内容最小可行高：各行高之和；调用方负责把不可折叠的标题、分节间距等折算进行高集合。 */
    val contentMinHeight: Double
        get() = contentLineHeights.sum()
}

/**
 * 吸附结论封闭集合：合法吸附 [Snapped] 与五类边界态一一对应；
 * 禁 null、禁静默降级、禁空白态，非法输入必须落在下列某一 sealed 分支上。
 */
sealed interface SnapOutcome {

    /**
     * 合法吸附结论。
     *
     * @param tier 落点档位
     * @param snappedHeight 吸附后实际高度（px）；内容贴合时可能低于档位目标高
     * @param targetHeight 档位原始目标高（px，未做内容贴合前）
     * @param contentFitted true = 因内容不足降到内容高贴合内容；false = 落在档位目标高
     * @param canDragUp true = 未到顶、还可继续上拖；false = 已到全屏或被屏高钳住
     */
    data class Snapped(
        val tier: SheetTier,
        val snappedHeight: Double,
        val targetHeight: Double,
        val contentFitted: Boolean,
        val canDragUp: Boolean,
    ) : SnapOutcome

    /** 屏高非法：screenHeight ≤ 0 或非有限值；无合法档位可算。 */
    data object ScreenHeightInvalid : SnapOutcome

    /** 输入非法：拖动增量或抛掷速度为 NaN / Inf；记录字段名与原值，不做默认值兜底。 */
    data class InputInvalid(
        val field: String,
        val rawValue: Double,
    ) : SnapOutcome

    /** 内容超屏：内容最小可行高超过屏高；[excess] 为超出量（px），core 不裁切，交视觉侧滚动 / 收折。 */
    data class ContentOverScreen(
        val contentMinHeight: Double,
        val screenHeight: Double,
        val excess: Double,
    ) : SnapOutcome

    /** 档位缺失：当前高不在 [0, 屏高] 区间内（或非有限值），无法归属任何档位。 */
    data class TierMissing(
        val currentHeight: Double,
    ) : SnapOutcome

    /** 已到顶：当前已贴全屏仍向上拖 / 上抛；结论停在顶档，不再上移。 */
    data object AlreadyAtTop : SnapOutcome
}
