package io.legado.app.core.render

/**
 * 书页灯箱与遮罩提示层契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 〔分工·冻结〕W41 [AmbientToneContract] 管环境明暗：色温 / 亮度系数 / 暖金辉光，随时段
 * 与环境亮度求解；本件不管环境色调，只管「交互遮罩与提示气泡几何」——在书页上叠一层柔光
 * 遮罩聚焦某段 / 提示新功能，给出遮罩挖孔矩形 / 圆角矩形几何、边缘羽化半径、四周压暗
 * 强度、挖孔内提亮增益、入场 / 退场动画时长与缓动采样、气泡相对挖孔的上 / 下 / 左 / 右
 * 四向避让落位。实际 Canvas 遮罩绘制、动画时钟驱动与 Compose 接线归视觉层另单，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔边界口径·冻结〕非有限输入落 [LanternOverlayOutcome.InsufficientData]；挖孔为空、
 * 挖孔几何退化、圆角半径为负、羽化半径为负、压暗 / 提亮强度越界、动画时长 ≤0、缓动未知、
 * 页尺寸 ≤0、气泡清单与挖孔数不配对落 [LanternOverlayOutcome.Unsupported]；挖孔越出页
 * 边界先夹取回页内并记 [LanternOverlayOutcome.Clamped]，夹取后无面积再拒入。本函数纯：
 * 不读时钟、不读平台状态、不持有可变池、不分配绘制对象；同输入两次求解逐位相等。
 */
interface LanternOverlayContract {

    /**
     * 提示气泡相对挖孔的落位方向；core 只按四周可用空间择优，横竖排镜像归接线层解释。
     */
    enum class BubbleDirection {
        /** 挖孔上方：气泡底边与挖孔顶边留清退间隙，水平居中对齐挖孔中线。 */
        UP,

        /** 挖孔下方：气泡顶边与挖孔底边留清退间隙，水平居中对齐挖孔中线。 */
        DOWN,

        /** 挖孔左侧：气泡右边与挖孔左边留清退间隙，垂直居中对齐挖孔中线。 */
        LEFT,

        /** 挖孔右侧：气泡左边与挖孔右边留清退间隙，垂直居中对齐挖孔中线。 */
        RIGHT,
    }

    /**
     * 动画阶段：入场由遮罩透明到满幅，退场由满幅回到透明；两阶段各持时长与缓动。
     */
    enum class AnimationPhase {
        /** 入场：进度 0 → 1，缓动后由全遮罩淡到挖孔聚焦态。 */
        ENTER,

        /** 退场：进度 1 → 0，缓动曲线先按 raw 求值再反相，由聚焦态收回遮罩。 */
        EXIT,
    }

    /**
     * 缓动曲线：把线性进度 p0 ∈ [0,1] 映成节奏进度；未知缓动不就近取线性兜底。
     */
    enum class Easing {
        /** 线性：匀速，p = p0。 */
        LINEAR,

        /** 缓入缓出：smoothstep p = p0²(3 − 2p0)，起止两端减速，中段加速。 */
        EASE_IN_OUT,

        /** 缓出：起步快、收尾慢，p = 1 − (1 − p0)²。 */
        EASE_OUT,
    }

    /**
     * 纯几何矩形（不绑定平台 Rect 类型；坐标为 dp 口径，原点在书页左上角）。
     *
     * @param left 左边界 x，须 < [right]
     * @param top 上边界 y，须 < [bottom]
     * @param right 右边界 x
     * @param bottom 下边界 y
     */
    data class LanternRect(
        val left: Double,
        val top: Double,
        val right: Double,
        val bottom: Double,
    ) {
        /** 矩形宽度 = right − left；退化矩形宽度 ≤ 0，入口闸拒入。 */
        val width: Double get() = right - left

        /** 矩形高度 = bottom − top；退化矩形高度 ≤ 0，入口闸拒入。 */
        val height: Double get() = bottom - top

        /** 水平中线 x，气泡横向居中对齐用。 */
        val centerX: Double get() = (left + right) / 2.0

        /** 垂直中线 y，气泡纵向居中对齐用。 */
        val centerY: Double get() = (top + bottom) / 2.0
    }

    /**
     * 单个遮罩挖孔：矩形或圆角矩形几何。
     *
     * @param rect 挖孔矩形几何；圆角以 [cornerRadiusDp] 描述，直角矩形半径为 0
     * @param cornerRadiusDp 圆角半径（dp）；0.0 表示直角矩形，>0 为圆角矩形，不得为负
     */
    data class Cutout(
        val rect: LanternRect,
        val cornerRadiusDp: Double,
    )

    /**
     * 提示气泡尺寸（纯数据，不含文案与样式；文案排版归视觉层另单）。
     *
     * @param width 气泡宽度（dp），须 > 0
     * @param height 气泡高度（dp），须 > 0
     */
    data class BubbleSpec(
        val width: Double,
        val height: Double,
    )

    /**
     * 单个气泡避让落位快照（不可变；上层只读取点与方向，不回写内核状态）。
     *
     * @param cutoutIndex 对应挖孔在输入清单中的下标，保证气泡与挖孔一一回源
     * @param direction 择优落位方向；四向均放不下时取可用空间最大一侧并压回页边
     * @param bubbleRect 气泡最终矩形几何，已压在页边清退间隙内
     * @param clampedToMargin 是否因贴边而平移 / 夹取过；true 表示原候选位置越出页内边距
     */
    data class BubbleAnchor(
        val cutoutIndex: Int,
        val direction: BubbleDirection,
        val bubbleRect: LanternRect,
        val clampedToMargin: Boolean,
    )

    /**
     * 入场 / 退场动画参数集（时长与缓动；帧时钟归视觉层，core 不驱动时钟）。
     *
     * @param enterDurationMs 入场时长（毫秒），必须 > 0
     * @param exitDurationMs 退场时长（毫秒），必须 > 0
     * @param enterEasing 入场缓动曲线
     * @param exitEasing 退场缓动曲线
     */
    data class LanternAnimation(
        val enterDurationMs: Double,
        val exitDurationMs: Double,
        val enterEasing: Easing,
        val exitEasing: Easing,
    )

    /**
     * 一次灯箱遮罩求解后的只读快照：页幅、挖孔清单、遮罩强度参数与动画参数全集。
     *
     * @param pageWidth 书页宽度（dp），须 > 0
     * @param pageHeight 书页高度（dp），须 > 0
     * @param cutouts 挖孔清单，顺序与输入逐项一致
     * @param featherRadiusDp 边缘羽化半径（dp），闭区间 [0, +∞)；0 = 硬边挖孔
     * @param dimStrength 四周压暗强度，闭区间 [0, 1]；0 = 不压暗，1 = 遮罩外全压黑
     * @param liftGain 挖孔内提亮增益，闭区间 [0, 1]；0 = 不额外提亮，1 = 增益取满
     * @param animation 入场 / 退场动画参数集
     */
    data class LanternOverlay(
        val pageWidth: Double,
        val pageHeight: Double,
        val cutouts: List<Cutout>,
        val featherRadiusDp: Double,
        val dimStrength: Double,
        val liftGain: Double,
        val animation: LanternAnimation,
    )

    /** 遮罩求解封闭结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface LanternOverlayOutcome {

        /**
         * 求解成功：几何与参数落在可达区间，挖孔全部在页内，气泡避让落位完成。
         *
         * @param overlay 遮罩参数快照
         * @param anchors 气泡落位清单，与挖孔按下标一一对应；无气泡需求时为空表
         */
        data class Overlaid(
            val overlay: LanternOverlay,
            val anchors: List<BubbleAnchor>,
        ) : LanternOverlayOutcome

        /**
         * 夹取回页：挖孔部分越出页边界，已按页幅压回内框；[reason] 记录哪个挖孔被夹取，
         * 上层不得假装原越界几何仍生效。
         */
        data class Clamped(
            val overlay: LanternOverlay,
            val reason: String,
        ) : LanternOverlayOutcome

        /**
         * 不可受理：挖孔为空 / 退化、圆角或羽化半径为负、压暗 / 提亮强度越界、时长 ≤0、
         * 缓动未知、页尺寸 ≤0、气泡数与挖孔数不配对等规格外输入；[reason] 说明哪一项
         * 不合法，core 不猜默认值、不就近截断到端点。
         */
        data class Unsupported(val reason: String) : LanternOverlayOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与几何与强度计算；
         * [reason] 说明缺哪一项，上层补值后重算。
         */
        data class InsufficientData(val reason: String) : LanternOverlayOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 强度合法区间下界（0.0 = 不压暗 / 不提亮）。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 强度合法区间上界（1.0 = 压黑 / 提亮取满）。 */
        const val MAX_STRENGTH: Double = 1.0

        /** 羽化半径合法下界：0.0 = 硬边挖孔；负值属规格外输入。 */
        const val MIN_FEATHER_RADIUS: Double = 0.0

        /** 动画时长合法下界：0ms 无法构成轨迹，属规格外输入。 */
        const val MIN_DURATION_MS: Double = 0.0

        /** 气泡与挖孔之间的清退间隙（dp）：避免气泡贴住挖孔边缘压住聚焦内容。 */
        const val BUBBLE_GAP_DP: Double = 12.0

        /** 气泡压回页内时保留的页边清退间隙（dp）：气泡不贴死书页外沿。 */
        const val PAGE_MARGIN_DP: Double = 8.0

        /**
         * 一次灯箱遮罩求解：吃入页幅、挖孔清单、遮罩强度参数、动画参数与气泡尺寸清单，
         * 输出遮罩快照与气泡落位。
         *
         * 校验顺序：非有限闸 → 页尺寸闸 → 挖孔空闸 → 挖孔几何 / 圆角半径闸 → 羽化闸 →
         * 压暗强度闸 → 提亮增益闸 → 时长闸 → 缓动闸 → 气泡配对闸 → 越界夹取闸；任一
         * 不合法直接返回对应边界态，不猜默认参数、不推进几何求解。
         *
         * @param pageWidth 书页宽度（dp），必须 > 0 且有限
         * @param pageHeight 书页高度（dp），必须 > 0 且有限
         * @param cutouts 挖孔清单；至少 1 个，矩形不得退化
         * @param featherRadiusDp 边缘羽化半径（dp），必须 ≥ 0
         * @param dimStrength 四周压暗强度，闭区间 [0, 1]
         * @param liftGain 挖孔内提亮增益，闭区间 [0, 1]
         * @param enterDurationMs 入场时长（毫秒），必须 > 0
         * @param exitDurationMs 退场时长（毫秒），必须 > 0
         * @param enterEasing 入场缓动；null 表示未知，落 Unsupported
         * @param exitEasing 退场缓动；null 表示未知，落 Unsupported
         * @param bubbles 气泡尺寸清单；空表表示本帧无气泡；非空时与挖孔按下标一一对应
         */
        fun plan(
            pageWidth: Double,
            pageHeight: Double,
            cutouts: List<Cutout>,
            featherRadiusDp: Double,
            dimStrength: Double,
            liftGain: Double,
            enterDurationMs: Double,
            exitDurationMs: Double,
            enterEasing: Easing?,
            exitEasing: Easing?,
            bubbles: List<BubbleSpec>,
        ): LanternOverlayOutcome {
            // ① 非有限值会沿几何 / 强度链污染整份结果，入口即拒。
            val finiteDoubles = listOf(
                pageWidth, pageHeight, featherRadiusDp, dimStrength, liftGain,
                enterDurationMs, exitDurationMs,
            )
            val finiteRects = cutouts.flatMap {
                listOf(it.rect.left, it.rect.top, it.rect.right, it.rect.bottom, it.cornerRadiusDp)
            }
            val finiteBubbles = bubbles.flatMap { listOf(it.width, it.height) }
            if ((finiteDoubles + finiteRects + finiteBubbles).any { !it.isFinite() }) {
                return LanternOverlayOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity），无法计算遮罩几何与强度",
                )
            }

            // ② 页幅 ≤0：没有可遮罩的页面，不夹取到最小页幅兜底。
            if (pageWidth <= 0.0 || pageHeight <= 0.0) {
                return LanternOverlayOutcome.Unsupported(
                    "页幅非法：宽 $pageWidth 高 $pageHeight（须 > 0）；零尺寸页面无可遮罩区域",
                )
            }

            // ③ 挖孔为空：没有聚焦对象，不凭空补一个全屏挖孔兜底。
            if (cutouts.isEmpty()) {
                return LanternOverlayOutcome.Unsupported(
                    "挖孔清单为空：至少需要 1 个挖孔才能聚焦书页内容",
                )
            }

            // ④ 挖孔几何退化 / 圆角半径为负：宽或高 ≤0 的矩形挖孔无法成型，拒入不夹取。
            for ((index, cutout) in cutouts.withIndex()) {
                val rect = cutout.rect
                if (rect.width <= 0.0 || rect.height <= 0.0) {
                    return LanternOverlayOutcome.Unsupported(
                        "挖孔 #$index 几何退化：宽 ${rect.width} 高 ${rect.height}（须 > 0）",
                    )
                }
                if (cutout.cornerRadiusDp < 0.0) {
                    return LanternOverlayOutcome.Unsupported(
                        "挖孔 #$index 圆角半径为负：${cutout.cornerRadiusDp}dp；半径须 ≥ 0",
                    )
                }
            }

            // ⑤ 羽化半径为负：负半径无边缘扩散语义，拒入。
            if (featherRadiusDp < MIN_FEATHER_RADIUS) {
                return LanternOverlayOutcome.Unsupported(
                    "羽化半径为负：$featherRadiusDp dp（须 ≥ 0）；不就近夹到 0",
                )
            }

            // ⑥ 压暗强度越界：有限值但超出 [0, 1] 闭区间，拒入而不夹取。
            if (dimStrength < MIN_STRENGTH || dimStrength > MAX_STRENGTH) {
                return LanternOverlayOutcome.Unsupported(
                    "压暗强度越界：$dimStrength（须落在 [0, 1] 闭区间）",
                )
            }

            // ⑦ 提亮增益越界：同上，闭区间 [0, 1]，超出拒入。
            if (liftGain < MIN_STRENGTH || liftGain > MAX_STRENGTH) {
                return LanternOverlayOutcome.Unsupported(
                    "挖孔内提亮增益越界：$liftGain（须落在 [0, 1] 闭区间）",
                )
            }

            // ⑧ 动画时长 ≤0：0ms 无法构成入场 / 退场轨迹，不静默按默认时长兜底。
            if (enterDurationMs <= MIN_DURATION_MS) {
                return LanternOverlayOutcome.Unsupported(
                    "入场时长非法：$enterDurationMs ms（须 > 0）",
                )
            }
            if (exitDurationMs <= MIN_DURATION_MS) {
                return LanternOverlayOutcome.Unsupported(
                    "退场时长非法：$exitDurationMs ms（须 > 0）",
                )
            }

            // ⑨ 缓动未知：null 不就近取线性兜底，须上层显式传入缓动枚举。
            if (enterEasing == null) {
                return LanternOverlayOutcome.Unsupported("入场缓动未知：null；不猜默认缓动曲线")
            }
            if (exitEasing == null) {
                return LanternOverlayOutcome.Unsupported("退场缓动未知：null；不猜默认缓动曲线")
            }

            // ⑩ 气泡清单可为空（本帧无提示气泡）；非空时必须与挖孔按下标一一配对，
            //   不配对不擅自省略气泡、也不替缺失项补默认尺寸。
            if (bubbles.isNotEmpty() && bubbles.size != cutouts.size) {
                return LanternOverlayOutcome.Unsupported(
                    "气泡数 ${bubbles.size} 与挖孔数 ${cutouts.size} 不配对：" +
                        "非空气泡清单须每个挖孔对应一个气泡尺寸；无气泡需求传空表",
                )
            }
            for ((index, bubble) in bubbles.withIndex()) {
                if (bubble.width <= 0.0 || bubble.height <= 0.0) {
                    return LanternOverlayOutcome.Unsupported(
                        "气泡 #$index 尺寸非法：宽 ${bubble.width} 高 ${bubble.height}（须 > 0）",
                    )
                }
            }

            // ⑪ 越界夹取：挖孔部分越出页边界时压回 [0, 页宽] × [0, 页高]；夹取后无面积
            //   说明挖孔整体在页外，再拒入。夹取事实进 Clamped 理由，不假装原几何生效。
            val clampedReasons = mutableListOf<String>()
            val clampedCutouts = cutouts.mapIndexed { index, cutout ->
                val rect = cutout.rect
                val left = rect.left.coerceIn(0.0, pageWidth)
                val top = rect.top.coerceIn(0.0, pageHeight)
                val right = rect.right.coerceIn(0.0, pageWidth)
                val bottom = rect.bottom.coerceIn(0.0, pageHeight)
                val clampedRect = LanternRect(left, top, right, bottom)
                if (clampedRect.width <= 0.0 || clampedRect.height <= 0.0) {
                    return LanternOverlayOutcome.Unsupported(
                        "挖孔 #$index 完全在页外：夹取后面积为 0，无聚焦区域可保留",
                    )
                }
                if (left != rect.left || top != rect.top ||
                    right != rect.right || bottom != rect.bottom
                ) {
                    clampedReasons.add(
                        "挖孔 #$index 越出页边界，已夹回页内框：" +
                            "原 [${rect.left}, ${rect.top}, ${rect.right}, ${rect.bottom}] → " +
                            "[$left, $top, $right, $bottom]",
                    )
                }
                cutout.copy(rect = clampedRect)
            }

            val animation = LanternAnimation(
                enterDurationMs = enterDurationMs,
                exitDurationMs = exitDurationMs,
                enterEasing = enterEasing,
                exitEasing = exitEasing,
            )
            val overlay = LanternOverlay(
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                cutouts = clampedCutouts,
                featherRadiusDp = featherRadiusDp,
                dimStrength = dimStrength,
                liftGain = liftGain,
                animation = animation,
            )

            val anchors = if (bubbles.isEmpty()) {
                emptyList()
            } else {
                clampedCutouts.mapIndexed { index, cutout ->
                    placeBubble(index, cutout.rect, bubbles[index], pageWidth, pageHeight)
                }
            }

            return if (clampedReasons.isNotEmpty()) {
                LanternOverlayOutcome.Clamped(
                    overlay = overlay,
                    reason = clampedReasons.joinToString("；"),
                )
            } else {
                LanternOverlayOutcome.Overlaid(overlay = overlay, anchors = anchors)
            }
        }

        /**
         * 缓动求值：三式闭式映射，输入进度先夹到 [0, 1]；同输入逐位相等。
         * 〔为什么公开〕入场 / 退场采样与单测都从同一口径取曲线，避免两处各写一份公式漂移。
         */
        fun evaluateEasing(easing: Easing, x: Double): Double {
            val p = x.coerceIn(MIN_STRENGTH, MAX_STRENGTH)
            return when (easing) {
                Easing.LINEAR -> p
                Easing.EASE_IN_OUT -> p * p * (3.0 - 2.0 * p)
                Easing.EASE_OUT -> 1.0 - (1.0 - p) * (1.0 - p)
            }
        }

        /**
         * 动画进度采样：入场返回缓动后 0 → 1 进度；退场先按 raw 求缓动再反相，返回
         * 1 → 0 进度。[tMs] 为阶段内时刻，先夹到 [0, 阶段时长]；overlay 须是已通过
         * [plan] 校验的快照，本函数不再重复边界校验。
         */
        fun sampleProgress(
            overlay: LanternOverlay,
            phase: AnimationPhase,
            tMs: Double,
        ): Double {
            val (duration, easing) = when (phase) {
                AnimationPhase.ENTER ->
                    overlay.animation.enterDurationMs to overlay.animation.enterEasing
                AnimationPhase.EXIT ->
                    overlay.animation.exitDurationMs to overlay.animation.exitEasing
            }
            val raw = (tMs / duration).coerceIn(MIN_STRENGTH, MAX_STRENGTH)
            val eased = evaluateEasing(easing, raw)
            return if (phase == AnimationPhase.EXIT) MAX_STRENGTH - eased else eased
        }

        /**
         * 气泡避让落位：四向按可用空间择优——有容得下气泡的一侧取空间最大者；四向都
         * 放不下时取空间最大一侧，再把气泡压回页内边距并标 [BubbleAnchor.clampedToMargin]。
         */
        private fun placeBubble(
            cutoutIndex: Int,
            cutout: LanternRect,
            spec: BubbleSpec,
            pageWidth: Double,
            pageHeight: Double,
        ): BubbleAnchor {
            val freeAbove = (cutout.top - PAGE_MARGIN_DP).coerceAtLeast(0.0)
            val freeBelow = (pageHeight - PAGE_MARGIN_DP - cutout.bottom).coerceAtLeast(0.0)
            val freeLeft = (cutout.left - PAGE_MARGIN_DP).coerceAtLeast(0.0)
            val freeRight = (pageWidth - PAGE_MARGIN_DP - cutout.right).coerceAtLeast(0.0)

            val candidates = listOf(
                BubbleCandidate(BubbleDirection.UP, freeAbove, freeAbove >= spec.height),
                BubbleCandidate(BubbleDirection.DOWN, freeBelow, freeBelow >= spec.height),
                BubbleCandidate(BubbleDirection.LEFT, freeLeft, freeLeft >= spec.width),
                BubbleCandidate(BubbleDirection.RIGHT, freeRight, freeRight >= spec.width),
            )
            val chosen = candidates.filter { it.fits }.maxByOrNull { it.free }
                ?: candidates.maxByOrNull { it.free }!!

            val raw = when (chosen.direction) {
                BubbleDirection.UP -> LanternRect(
                    left = cutout.centerX - spec.width / 2.0,
                    top = cutout.top - BUBBLE_GAP_DP - spec.height,
                    right = cutout.centerX + spec.width / 2.0,
                    bottom = cutout.top - BUBBLE_GAP_DP,
                )
                BubbleDirection.DOWN -> LanternRect(
                    left = cutout.centerX - spec.width / 2.0,
                    top = cutout.bottom + BUBBLE_GAP_DP,
                    right = cutout.centerX + spec.width / 2.0,
                    bottom = cutout.bottom + BUBBLE_GAP_DP + spec.height,
                )
                BubbleDirection.LEFT -> LanternRect(
                    left = cutout.left - BUBBLE_GAP_DP - spec.width,
                    top = cutout.centerY - spec.height / 2.0,
                    right = cutout.left - BUBBLE_GAP_DP,
                    bottom = cutout.centerY + spec.height / 2.0,
                )
                BubbleDirection.RIGHT -> LanternRect(
                    left = cutout.right + BUBBLE_GAP_DP,
                    top = cutout.centerY - spec.height / 2.0,
                    right = cutout.right + BUBBLE_GAP_DP + spec.width,
                    bottom = cutout.centerY + spec.height / 2.0,
                )
            }

            val innerLeft = PAGE_MARGIN_DP
            val innerTop = PAGE_MARGIN_DP
            val innerRight = pageWidth - PAGE_MARGIN_DP
            val innerBottom = pageHeight - PAGE_MARGIN_DP

            var left = raw.left
            var right = raw.right
            var top = raw.top
            var bottom = raw.bottom

            // 先按越出方向平移回内框，再在气泡比内页还大时压端点；两步都记为贴边夹取。
            if (right > innerRight) {
                val shift = right - innerRight
                left -= shift
                right = innerRight
            }
            if (left < innerLeft) {
                val shift = innerLeft - left
                right += shift
                left = innerLeft
            }
            if (bottom > innerBottom) {
                val shift = bottom - innerBottom
                top -= shift
                bottom = innerBottom
            }
            if (top < innerTop) {
                val shift = innerTop - top
                bottom += shift
                top = innerTop
            }
            if (right - left > innerRight - innerLeft) {
                left = innerLeft
                right = innerRight
            }
            if (bottom - top > innerBottom - innerTop) {
                top = innerTop
                bottom = innerBottom
            }

            val clampedToMargin = left != raw.left || right != raw.right ||
                top != raw.top || bottom != raw.bottom
            return BubbleAnchor(
                cutoutIndex = cutoutIndex,
                direction = chosen.direction,
                bubbleRect = LanternRect(left, top, right, bottom),
                clampedToMargin = clampedToMargin,
            )
        }

        /** 候选落位：方向、该侧可用空间、是否容得下气泡；纯内部数据，不外泄。 */
        private data class BubbleCandidate(
            val direction: BubbleDirection,
            val free: Double,
            val fits: Boolean,
        )
    }
}

/**
 * 书页灯箱遮罩纯函数门面（归功能侧）：规则全部收口在
 * [LanternOverlayContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [LanternOverlayContract.LanternOverlayOutcome]，不裸写嵌套类型。
 */
object LanternOverlayResolver : LanternOverlayContract {

    /** 求解门面：委托 [LanternOverlayContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(
        pageWidth: Double,
        pageHeight: Double,
        cutouts: List<LanternOverlayContract.Cutout>,
        featherRadiusDp: Double,
        dimStrength: Double,
        liftGain: Double,
        enterDurationMs: Double,
        exitDurationMs: Double,
        enterEasing: LanternOverlayContract.Easing?,
        exitEasing: LanternOverlayContract.Easing?,
        bubbles: List<LanternOverlayContract.BubbleSpec>,
    ): LanternOverlayContract.LanternOverlayOutcome =
        LanternOverlayContract.Contract.plan(
            pageWidth,
            pageHeight,
            cutouts,
            featherRadiusDp,
            dimStrength,
            liftGain,
            enterDurationMs,
            exitDurationMs,
            enterEasing,
            exitEasing,
            bubbles,
        )
}
