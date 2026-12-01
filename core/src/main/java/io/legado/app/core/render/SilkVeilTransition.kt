package io.legado.app.core.render

/**
 * 章节切换 / 进出阅读的纱幕叠层转场口径契约（功能侧冻结项，纯 JVM，无绘制、无时钟驱动）。
 *
 * 〔分工·冻结〕本件只管「转场口径参数求解」：浓度分段曲线控制点、昼夜色温偏移、不透明度与
 * 底层亮度联动、时长随内容长度自适应、误触屏蔽窗口；Canvas 叠层绘制、帧时钟、触摸拦截接线
 * 归视觉层另单，core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸机械判红）。
 *
 * 〔与 W40 翻页动画分工〕W40 [PageTurnMotionContract] 管单页手势翻页的相位状态机与阻尼弹簧
 * 轨迹；本件管章节级 / 进出阅读的整屏纱幕遮罩：不采集手势、不做吸附回弹，只给一次过场的
 * 曲线 / 色温 / 不透明度 / 时长 / 窗口；翻页走 W40，切章 / 进出场走本件，两条轨迹串行使用。
 *
 * 〔与 W99 灯箱遮罩分工〕W99 [LanternOverlayContract] 管阅读中常驻的聚焦提示遮罩（挖孔几何、
 * 羽化、压暗、气泡避让）；本件是一次性过场叠层：无挖孔无气泡，浓度由 0 急启 → 中段缓持 →
 * 尾段收敛回 0，遮挡新旧内容交界，不承担持续聚焦职责。
 *
 * 〔边界口径·冻结〕非有限输入、昼夜缺失、长度为负落 [SilkVeilOutcome.InsufficientData]；时长
 * 0 / 负落 [SilkVeilOutcome.ShortCircuited]；色温 / 不透明度 / 亮度越界落
 * [SilkVeilOutcome.Degraded]（夹回区间并记原值与处置方向，不静默取默认值）。纯函数：不读
 * 时钟与平台状态、不持有可变池、不分配绘制对象；同输入两次求解逐项相等。曲线只用控制点
 * 描述，不调系统插值器或动画库。
 */
interface SilkVeilTransitionContract {

    /**
     * 昼夜模式：纱幕色温随昼夜偏移；null 表示上层未提供，属缺失数据，不就近取昼 / 夜兜底。
     */
    enum class DayNightMode {
        /** 昼：纱幕色温取中性偏移，亮度观感优先清晰。 */
        DAY,

        /** 夜：纱幕色温向暖侧偏移，避免夜间转场冷白刺眼。 */
        NIGHT,
    }

    /**
     * 贝塞尔控制点（归一化：x ∈ [0,1] 段内进度，y ∈ [0,1] 浓度权重）。core 不引动画库，
     * 控制点是曲线唯一事实来源，视觉层接线时按控制点自行求解。
     */
    data class BezierPoint(val x: Double, val y: Double)

    /**
     * 浓度曲线单段：三次贝塞尔 y(u)，u 段内进度 [0,1]；端点 y0 / y3 与邻段共享。
     * @param startProgress 段起点（进度轴 [0,1]）；@param endProgress 段终点，须 > 起点
     * @param cp1 第一控制点（发力方向）；@param cp2 第二控制点（收势方向）
     */
    data class VeilCurveSegment(
        val startProgress: Double,
        val endProgress: Double,
        val y0: Double,
        val cp1: BezierPoint,
        val cp2: BezierPoint,
        val y3: Double,
    )

    /**
     * 整条纱幕浓度曲线：三段有序清单（进场急启 / 中段缓持 / 尾段收敛），顺序即时间顺序；
     * 首段起点 0、末段终点 1，邻段端点浓度衔接。
     */
    data class VeilConcentrationCurve(val segments: List<VeilCurveSegment>)

    /**
     * 误触屏蔽窗口：转场期间拦截手势，窗口外放行；时间口径为过场开始后毫秒偏移。
     * @param blockStartMs 屏蔽起点（毫秒），0 = 纱幕一起即拦
     * @param blockEndMs 屏蔽终点（毫秒），与过场时长对齐，覆盖整条轨迹
     */
    data class TouchBlockWindow(val blockStartMs: Double, val blockEndMs: Double)

    /**
     * 一次转场求解后的只读快照：曲线 / 色温 / 不透明度 / 联动浓度 / 屏蔽窗口全集。
     * @param peakConcentration 峰值浓度 [0,1]；底层越暗此值越高（防闪白）
     * @param veilOpacity 峰值不透明度 [0,1]；与底层亮度联动后的结果
     * @param veilColorTempK 纱幕色温（K），越低越暖，已按昼夜偏移并夹回合法区间
     * @param contentBrightness 底层亮度代理值 [0,1]；0 全暗，1 全亮
     */
    data class VeilSpec(
        val peakConcentration: Double,
        val veilOpacity: Double,
        val veilColorTempK: Double,
        val contentBrightness: Double,
        val curve: VeilConcentrationCurve,
        val blockWindow: TouchBlockWindow,
    )

    /** 转场求解封闭结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface SilkVeilOutcome {

        /** 求解成功：参数落在可达区间，曲线 / 色温 / 不透明度 / 时长 / 窗口齐备。 */
        data class Planned(
            val veil: VeilSpec,
            val durationMs: Double,
        ) : SilkVeilOutcome

        /**
         * 短路：时长 ≤ 0 无法构成轨迹；快照仍给出供瞬时切换贴静态层，但不推进曲线。
         * [reason] 写明短路原因与处置方向。
         */
        data class ShortCircuited(
            val veil: VeilSpec,
            val reason: String,
        ) : SilkVeilOutcome

        /**
         * 降级：色温 / 不透明度 / 亮度越界，已夹回合法区间；[reason] 记原值、夹取方向与
         * 处置方向，上层不得假装原越界参数仍生效。
         */
        data class Degraded(
            val veil: VeilSpec,
            val reason: String,
        ) : SilkVeilOutcome

        /**
         * 数据不足：含 NaN / ±Infinity、昼夜缺失、长度为负等无法参与计算的情形；
         * [reason] 说明缺哪一项，上层补值后重算，core 不猜默认值。
         */
        data class InsufficientData(val reason: String) : SilkVeilOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 浓度 / 不透明度 / 亮度合法区间下界（0.0 = 无纱幕 / 全暗底层）。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 浓度 / 不透明度 / 亮度合法区间上界（1.0 = 纱幕取满 / 全亮底层）。 */
        const val MAX_STRENGTH: Double = 1.0

        /** 色温暖度下限（开尔文）：低于此值偏橙失真，越界夹回此值并落 Degraded。 */
        const val MIN_COLOR_TEMP_K: Double = 2600.0

        /** 色温冷度上限（开尔文）：高于此值偏青冷刺目，越界夹回此值并落 Degraded。 */
        const val MAX_COLOR_TEMP_K: Double = 6500.0

        /** 夜间色温向暖偏移量（开尔文）：夜间纱幕降这么多 K，避免冷白晃眼。 */
        const val NIGHT_WARM_SHIFT_K: Double = 400.0

        /** 昼间色温偏移量（开尔文）：昼间保持中性，不偏暖也不压冷。 */
        const val DAY_NEUTRAL_SHIFT_K: Double = 0.0

        /** 过场时长合法下界：0ms 及负值无法构成轨迹，落 ShortCircuited。 */
        const val MIN_DURATION_MS: Double = 0.0

        /** 自适应时长基准（毫秒）：内容长度为 0 时的最短过场时长。 */
        const val BASE_DURATION_MS: Double = 260.0

        /** 自适应时长上界（毫秒）：内容再长也不超过此时长，避免转场拖沓。 */
        const val MAX_DURATION_MS: Double = 600.0

        /** 时长生长的长度软区间（字符）：超过此长度后时长不再随长度增长，直接贴上界。 */
        const val SOFT_LENGTH_CHARS: Double = 12000.0

        /** 每满一个长度桶（字符）叠加的时长（毫秒）；桶内线性生长，出软区间转平。 */
        const val BUCKET_MS: Double = 40.0

        /** 长度桶粒度（字符 / 桶）：与 [BUCKET_MS] 共同决定生长斜率。 */
        const val LENGTH_BUCKET_CHARS: Double = 3000.0

        /** 暗内容浓度增益系数：底层越暗，峰值浓度按此比例上浮，防新旧内容交界闪白。 */
        const val DARK_DENSITY_FACTOR: Double = 0.35

        /** 暗内容不透明度增益：底层越暗，蒙层不透明度按暗度比例叠加此上限内的增益。 */
        const val DARK_OPACITY_BOOST: Double = 0.22

        /** 纱幕基准峰值浓度：亮度中性内容的默认峰值浓度，暗内容在此之上上浮。 */
        const val BASE_PEAK_CONCENTRATION: Double = 0.55

        /** 曲线段一（进场急启）：进度 [0, 1/3]，浓度 0 → 0.75，起步发力快。 */
        val SEGMENT_ENTER: VeilCurveSegment = VeilCurveSegment(
            startProgress = 0.0,
            endProgress = 1.0 / 3.0,
            y0 = 0.0,
            cp1 = BezierPoint(x = 0.08, y = 0.28),
            cp2 = BezierPoint(x = 0.20, y = 0.72),
            y3 = 0.75,
        )

        /** 曲线段二（中段缓持）：进度 [1/3, 2/3]，浓度 0.75 → 1.0，抬升平缓保持遮罩。 */
        val SEGMENT_HOLD: VeilCurveSegment = VeilCurveSegment(
            startProgress = 1.0 / 3.0,
            endProgress = 2.0 / 3.0,
            y0 = 0.75,
            cp1 = BezierPoint(x = 0.40, y = 0.86),
            cp2 = BezierPoint(x = 0.60, y = 0.94),
            y3 = 1.0,
        )

        /** 曲线段三（尾段收敛）：进度 [2/3, 1]，浓度 1.0 → 0，末段柔和收回不露硬边。 */
        val SEGMENT_EXIT: VeilCurveSegment = VeilCurveSegment(
            startProgress = 2.0 / 3.0,
            endProgress = 1.0,
            y0 = 1.0,
            cp1 = BezierPoint(x = 0.78, y = 0.58),
            cp2 = BezierPoint(x = 0.92, y = 0.12),
            y3 = 0.0,
        )

        /** 整条曲线：三段有序；首段起点 0、末段终点 1，邻段端点浓度衔接。 */
        val DEFAULT_CURVE: VeilConcentrationCurve =
            VeilConcentrationCurve(listOf(SEGMENT_ENTER, SEGMENT_HOLD, SEGMENT_EXIT))

        /**
         * 一次转场求解：吃入长度、底层亮度、昼夜模式、基准色温 / 不透明度与时长诉求，输出
         * 快照、自适应时长与屏蔽窗口。校验顺序：非有限 → 昼夜缺失 → 长度负 → 色温 →
         * 不透明度 → 亮度 → 时长闸；任一不合法直接落对应边界态，不猜默认参数。
         * @param contentLength 内容长度（字符），须 ≥ 0
         * @param contentBrightness 底层亮度代理值 [0,1]；0 全暗，1 全亮
         * @param dayNight 昼夜模式；null 缺失落 InsufficientData
         * @param baseColorTempK 基准色温（K）；昼夜偏移后须落在 [MIN, MAX]
         * @param baseOpacity 基准不透明度 [0,1]；暗内容在此之上叠加增益
         * @param durationHintMs 时长诉求（毫秒）；≤0 落 ShortCircuited，>0 按长度自适应
         */
        fun plan(
            contentLength: Int,
            contentBrightness: Double,
            dayNight: DayNightMode?,
            baseColorTempK: Double,
            baseOpacity: Double,
            durationHintMs: Double,
        ): SilkVeilOutcome {
            // ① 非有限值会沿色温 / 不透明度 / 时长链污染整份结果，入口即拒。
            val finiteDoubles = listOf(contentBrightness, baseColorTempK, baseOpacity, durationHintMs)
            if (finiteDoubles.any { !it.isFinite() }) {
                return SilkVeilOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：亮度 $contentBrightness、" +
                        "色温 $baseColorTempK、不透明度 $baseOpacity、时长 $durationHintMs；" +
                        "无法参与纱幕参数计算，须上层补有效采样",
                )
            }

            // ② 昼夜参数缺失：null 不就近取昼或夜兜底，色温偏移无从谈起。
            if (dayNight == null) {
                return SilkVeilOutcome.InsufficientData(
                    "昼夜模式缺失：dayNight = null；不猜默认昼夜，须上层显式传入 DAY / NIGHT",
                )
            }

            // ③ 内容长度为负：长度是时长自适应的输入，负值无统计语义，拒入不夹到 0。
            if (contentLength < 0) {
                return SilkVeilOutcome.InsufficientData(
                    "内容长度为负：$contentLength 字符（须 ≥ 0）；负长度无法参与时长自适应",
                )
            }

            // ④ 色温越界：先按昼夜偏移，再判区间；越界夹回最近端点并落 Degraded。
            val shiftedTemp = shiftColorTemp(baseColorTempK, dayNight)
            val degradedReasons = mutableListOf<String>()
            val resolvedTemp = when {
                shiftedTemp < MIN_COLOR_TEMP_K -> {
                    degradedReasons.add(
                        "色温暖过下限 $MIN_COLOR_TEMP_K K：偏移后 $shiftedTemp K，已夹回下限；" +
                            "再暖偏橙失真",
                    )
                    MIN_COLOR_TEMP_K
                }
                shiftedTemp > MAX_COLOR_TEMP_K -> {
                    degradedReasons.add(
                        "色温冷过上界 $MAX_COLOR_TEMP_K K：偏移后 $shiftedTemp K，已夹回上界；" +
                            "再冷偏青刺目",
                    )
                    MAX_COLOR_TEMP_K
                }
                else -> shiftedTemp
            }

            // ⑤ 基准不透明度越界：有限值但超出 [0, 1]，夹到端点并记 Degraded，不就近截断静默通过。
            val resolvedOpacity = when {
                baseOpacity < MIN_STRENGTH -> {
                    degradedReasons.add(
                        "基准不透明度越界：$baseOpacity（须落在 [0, 1]），已夹回下界 0.0",
                    )
                    MIN_STRENGTH
                }
                baseOpacity > MAX_STRENGTH -> {
                    degradedReasons.add(
                        "基准不透明度越界：$baseOpacity（须落在 [0, 1]），已夹回上界 1.0",
                    )
                    MAX_STRENGTH
                }
                else -> baseOpacity
            }

            // ⑥ 底层亮度越界：同样夹回 [0, 1] 并记 Degraded；亮度决定暗内容增浓方向。
            val resolvedBrightness = when {
                contentBrightness < MIN_STRENGTH -> {
                    degradedReasons.add(
                        "底层亮度越界：$contentBrightness（须落在 [0, 1]），已夹回下界 0.0（全暗）",
                    )
                    MIN_STRENGTH
                }
                contentBrightness > MAX_STRENGTH -> {
                    degradedReasons.add(
                        "底层亮度越界：$contentBrightness（须落在 [0, 1]），已夹回上界 1.0（全亮）",
                    )
                    MAX_STRENGTH
                }
                else -> contentBrightness
            }

            // ⑦ 明暗联动：暗度 = 1 − 亮度；暗内容纱幕增浓增透防闪白，亮内容不叠加增益。
            val darkness = MAX_STRENGTH - resolvedBrightness
            val peakConcentration = (
                BASE_PEAK_CONCENTRATION * (1.0 + darkness * DARK_DENSITY_FACTOR)
                ).coerceIn(MIN_STRENGTH, MAX_STRENGTH)
            val veilOpacity = (
                resolvedOpacity + darkness * DARK_OPACITY_BOOST
                ).coerceIn(MIN_STRENGTH, MAX_STRENGTH)

            // ⑧ 时长闸：诉求 ≤ 0 直接短路，不算自适应时长；快照仍给出供瞬时切换贴静态层。
            if (durationHintMs <= MIN_DURATION_MS) {
                val shortVeil = buildVeil(
                    peakConcentration = peakConcentration,
                    veilOpacity = veilOpacity,
                    colorTempK = resolvedTemp,
                    brightness = resolvedBrightness,
                    durationMs = MIN_DURATION_MS,
                )
                return SilkVeilOutcome.ShortCircuited(
                    veil = shortVeil,
                    reason = "时长诉求非法：$durationHintMs ms（须 > 0）；0 / 负时长无法构成" +
                        "纱幕轨迹，转场短路为瞬时切换，不推进浓度曲线",
                )
            }

            // ⑨ 时长自适应：软区间内随长度线性生长，出软区间贴上界；基准时长兜底。
            val durationMs = adaptDuration(contentLength, durationHintMs)

            val veil = buildVeil(
                peakConcentration = peakConcentration,
                veilOpacity = veilOpacity,
                colorTempK = resolvedTemp,
                brightness = resolvedBrightness,
                durationMs = durationMs,
            )

            return if (degradedReasons.isNotEmpty()) {
                SilkVeilOutcome.Degraded(
                    veil = veil,
                    reason = degradedReasons.joinToString("；"),
                )
            } else {
                SilkVeilOutcome.Planned(veil = veil, durationMs = durationMs)
            }
        }

        /**
         * 昼夜色温偏移：夜间向暖降 [NIGHT_WARM_SHIFT_K] K，昼间中性；偏移后原值交入口闸
         * 判越界，本函数不夹取。冷暖方向与夹取方向都归 core，接线层只读结果色温。
         */
        fun shiftColorTemp(baseTempK: Double, mode: DayNightMode): Double = when (mode) {
            DayNightMode.DAY -> baseTempK + DAY_NEUTRAL_SHIFT_K
            DayNightMode.NIGHT -> baseTempK - NIGHT_WARM_SHIFT_K
        }

        /**
         * 时长自适应：诉求时长为基线，软区间内每满一桶叠加 [BUCKET_MS]；超出
         * [SOFT_LENGTH_CHARS] 后不再生长，整体夹在 [BASE_DURATION_MS, MAX_DURATION_MS]。
         */
        fun adaptDuration(contentLength: Int, hintMs: Double): Double {
            val growthChars = contentLength.toDouble().coerceAtMost(SOFT_LENGTH_CHARS)
            val buckets = growthChars / LENGTH_BUCKET_CHARS
            val grown = hintMs + buckets * BUCKET_MS
            return grown.coerceIn(BASE_DURATION_MS, MAX_DURATION_MS)
        }

        /**
         * 浓度曲线采样：进度 t 先夹到 [0,1]，定位所在段按段内进度求三次贝塞尔 y(u)；
         * 闭式求值不调系统插值器，控制点即曲线事实来源，同输入两次逐位相等。
         */
        fun concentrationAt(curve: VeilConcentrationCurve, t: Double): Double {
            val p = t.coerceIn(MIN_STRENGTH, MAX_STRENGTH)
            val segment = curve.segments.first { p >= it.startProgress && p <= it.endProgress }
            val span = segment.endProgress - segment.startProgress
            val u = if (span <= MIN_STRENGTH) MIN_STRENGTH else (p - segment.startProgress) / span
            return cubicBezierY(u, segment.y0, segment.cp1.y, segment.cp2.y, segment.y3)
                .coerceIn(MIN_STRENGTH, MAX_STRENGTH)
        }

        /** 屏蔽窗口判定：tMs（过场开始后毫秒）落窗口内即拦截，窗口外放行；veil 须是已通过 [plan] 校验的快照，本函数不重复边界校验。 */
        fun isBlockedAt(veil: VeilSpec, tMs: Double): Boolean {
            return tMs >= veil.blockWindow.blockStartMs && tMs <= veil.blockWindow.blockEndMs
        }

        /** 三次贝塞尔 y 坐标闭式求值：Bernstein 基展开，u ∈ [0,1]。 */
        private fun cubicBezierY(
            u: Double,
            y0: Double,
            y1: Double,
            y2: Double,
            y3: Double,
        ): Double {
            val inv = 1.0 - u
            val b0 = inv * inv * inv
            val b1 = 3.0 * inv * inv * u
            val b2 = 3.0 * inv * u * u
            val b3 = u * u * u
            return b0 * y0 + b1 * y1 + b2 * y2 + b3 * y3
        }

        /** 组装纱幕快照：屏蔽窗口从 0 覆盖到过场时长，全轨迹拦误触。 */
        private fun buildVeil(
            peakConcentration: Double,
            veilOpacity: Double,
            colorTempK: Double,
            brightness: Double,
            durationMs: Double,
        ): VeilSpec = VeilSpec(
            peakConcentration = peakConcentration,
            veilOpacity = veilOpacity,
            veilColorTempK = colorTempK,
            contentBrightness = brightness,
            curve = DEFAULT_CURVE,
            blockWindow = TouchBlockWindow(
                blockStartMs = MIN_DURATION_MS,
                blockEndMs = durationMs,
            ),
        )
    }
}

/**
 * 纱幕转场纯函数门面（归功能侧）：规则收口在 [SilkVeilTransitionContract.Contract]，本对象
 * 只做转发。〔写法口径〕object 实现接口时体内一律用全限定名
 * [SilkVeilTransitionContract.SilkVeilOutcome]，不裸写嵌套类型。
 */
object SilkVeilTransitionResolver : SilkVeilTransitionContract {

    /** 求解门面：委托 [SilkVeilTransitionContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(
        contentLength: Int,
        contentBrightness: Double,
        dayNight: SilkVeilTransitionContract.DayNightMode?,
        baseColorTempK: Double,
        baseOpacity: Double,
        durationHintMs: Double,
    ): SilkVeilTransitionContract.SilkVeilOutcome =
        SilkVeilTransitionContract.Contract.plan(
            contentLength,
            contentBrightness,
            dayNight,
            baseColorTempK,
            baseOpacity,
            durationHintMs,
        )
}
