package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * 书页厚度与投影阴影参数求解契约（功能侧冻结项，纯 JVM，无绘制）。
 *
 * 本契约只做「参数求解」：输入翻页进度、翻页方向、页厚、叠压页数、夜间模式与可选
 * 模糊半径上限，输出当前页弯曲角、投影偏移与模糊半径、页边厚度条宽度、背页可见
 * 比例、书脊暗角强度与阴影不透明度；实际 Canvas / Compose 绘制、阴影层合成归视觉
 * 层另单，core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔相位口径〕进度 0 = 原页静止（无投影、弯曲角 0、背页不可见）；进度 0.5 = 翻页
 * 中段（弯曲角 / 投影 / 模糊 / 暗角取正弦波峰）；进度 1 = 收尾落页（投影回落到近零，
 * 背页完全可见）。投影强度沿 sin(π·p) 抛物线起伏，两端归零、中段最大；背页可见比例
 * 随进度单调 0 → 1。〔方向口径〕FORWARD / BACKWARD 只决定投影横向偏移符号，横排
 * 竖排左右镜像归接线层解释，core 不把左右写死；UNKNOWN 为方向未定，落 Unsupported。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [ShadowOutcome.InsufficientData]；
 * 方向未知、页厚 ≤ 0、叠压页数 0、模糊半径上限为负落 [ShadowOutcome.Unsupported]；
 * 进度越出 [0,1] 夹取到端点并落 [ShadowOutcome.Clamped]；叠压页数超出上限、不透明度
 * 或模糊半径触顶同样落 [ShadowOutcome.Clamped] 并带理由，不静默取默认值兜底、不抛
 * 运行时异常。本函数纯：不读时钟、不读平台状态、不分配绘制对象。
 */
interface PageShadowContract {

    /**
     * 翻页方向：与书种、排版方向解耦。〔为什么分立 UNKNOWN〕手势未起拖或位移 / 速度
     * 为零时方向未定，此时投影左右符号无依据，必须拒入而不是默认朝一侧投。
     */
    enum class ShadowDirection {
        /** 下翻：进度朝 1 推进，投影横向偏移取正号。 */
        FORWARD,

        /** 上翻：进度朝 0 回退，投影横向偏移取负号。 */
        BACKWARD,

        /** 中性：方向未定；落 Unsupported，不猜最近方向。 */
        UNKNOWN,
    }

    /**
     * 求解后的书页阴影参数集（全部为可调系数，视觉层按自身渲染管线解释单位）。
     *
     * @param bendAngleDeg 当前页弯曲角（度）；0 = 平贴，中段取峰值
     * @param shadowOffsetXDp 投影横向偏移（dp）；符号随方向，0 = 无横向投影
     * @param shadowOffsetYDp 投影纵向偏移（dp）；恒向下，随波峰起伏
     * @param blurRadiusDp 投影模糊半径（dp）；0 = 不启用投影模糊
     * @param thicknessStripWidthDp 页边厚度条宽度（dp）；随页厚单调，封上界
     * @param backPageVisibleRatio 背页可见比例，闭区间 [0, 1]；0 = 只见正面，1 = 背页全露
     * @param spineVignetteStrength 书脊暗角强度，闭区间 [0, 1]
     * @param shadowOpacity 阴影不透明度，闭区间 [0, 1]；夜间模式有独立上限
     */
    data class PageShadowParams(
        val bendAngleDeg: Double,
        val shadowOffsetXDp: Double,
        val shadowOffsetYDp: Double,
        val blurRadiusDp: Double,
        val thicknessStripWidthDp: Double,
        val backPageVisibleRatio: Double,
        val spineVignetteStrength: Double,
        val shadowOpacity: Double,
    )

    /** 求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface ShadowOutcome {

        /**
         * 求解成功：参数落在可达区间，未触任何上限。
         *
         * @param shadow 阴影参数集
         * @param degraded 是否走了夜间压暗配方（夜间模式为 true）；上层据此挂
         *   「夜间适配」标识，但不得把 degraded 解释为不可用
         */
        data class Resolved(
            val shadow: PageShadowParams,
            val degraded: Boolean,
        ) : ShadowOutcome

        /**
         * 触顶 / 夹取兜底：进度越界已夹取、叠压页数超上限投影已封顶、不透明度或模糊
         * 半径撞到区间上界；[reason] 说明触顶项，视觉层需按降级观感处理，不得假装
         * 参数仍在自由区间内。
         */
        data class Clamped(
            val shadow: PageShadowParams,
            val reason: String,
        ) : ShadowOutcome

        /**
         * 不可受理：方向未知、页厚 ≤ 0、叠压页数 0、模糊半径上限为负等规格外输入；
         * [reason] 说明哪一项不合法，core 不猜最近方向、不就近截断。
         */
        data class Unsupported(val reason: String) : ShadowOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与角度与投影计算；
         * [reason] 说明缺哪一项，上层应回数据源补值后重算。
         */
        data class InsufficientData(val reason: String) : ShadowOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 进度合法区间下界（0.0 = 原页静止）。 */
        const val PROGRESS_MIN = 0.0

        /** 进度合法区间上界（1.0 = 翻页收尾落页）。 */
        const val PROGRESS_MAX = 1.0

        /** 弯曲角峰值（度）：进度 0.5 时当前页拱起的最大角度。 */
        const val MAX_BEND_ANGLE_DEG = 55.0

        /** 投影横向偏移峰值（dp）：中段离页缘最远的水平投影距离。 */
        const val MAX_SHADOW_OFFSET_X_DP = 14.0

        /** 投影纵向偏移峰值（dp）：投影恒向下垂落，纵向幅度小于横向。 */
        const val MAX_SHADOW_OFFSET_Y_DP = 6.0

        /** 投影模糊半径基准峰值（dp）：未给外部上限时中段取此值。 */
        const val MAX_BLUR_RADIUS_DP = 18.0

        /** 厚度条基准宽度（dp）：参考页厚下的页边厚度条宽度。 */
        const val BASE_STRIP_WIDTH_DP = 2.0

        /** 参考页厚（dp）：厚度条按「实际页厚 / 参考页厚」等比折算。 */
        const val REF_PAGE_THICKNESS_DP = 1.0

        /** 厚度条宽度上界（dp）：页厚再大也不把边条画成实心块。 */
        const val MAX_STRIP_WIDTH_DP = 8.0

        /** 叠压页数封顶：同时翻多页时，参与投影叠加的页数上限。 */
        const val MAX_STACKED_PAGES = 3

        /** 每多叠一页的投影增强系数；叠到封顶页数后不再叠加。 */
        const val STACK_BOOST_PER_PAGE = 0.10

        /** 日间阴影不透明度上限：白纸绢帛底上投影的最深压黑量。 */
        const val DAY_MAX_OPACITY = 0.32

        /** 夜间阴影不透明度上限：深底上阴影再压黑会糊成一团，故封得更低。 */
        const val NIGHT_MAX_OPACITY = 0.22

        /** 书脊暗角静止基准强度：进度 0 / 1 贴页时书脊处的基础压暗。 */
        const val SPINE_VIGNETTE_BASE = 0.08

        /** 书脊暗角峰值强度：翻页中段书页拱起、书脊处阴影最深。 */
        const val SPINE_VIGNETTE_PEAK = 0.30

        /** 触顶判定容差：浮点比较时小于此余量不算撞上限，避免末帧抖动反复落 Clamped。 */
        private const val CAP_EPSILON = 1e-9

        /**
         * 由进度与翻页方向求解书页阴影参数。
         *
         * 校验顺序：非有限 → 方向未知 → 页厚 ≤ 0 → 叠压页数 0 → 模糊上限为负；
         * 任一不合法直接返回对应边界态。合法输入先把进度夹进 [0,1]，再按正弦波峰
         * 算弯曲角 / 投影 / 模糊 / 暗角，按叠压页数算投影增强（封顶），按模式取不
         * 透明度上限；触顶项逐条汇入 [ShadowOutcome.Clamped] 的理由。
         *
         * @param progress 翻页进度，闭区间 [0, 1]；越界有限值夹取到端点
         * @param direction 翻页方向；UNKNOWN 落 Unsupported
         * @param pageThicknessDp 页厚（dp），必须 > 0；决定厚度条宽度
         * @param stackedPages 同时叠压的页数，必须 ≥ 1；超出 [MAX_STACKED_PAGES] 封顶
         * @param nightMode 夜间模式；true 时不透明度取夜间上限并标 degraded
         * @param blurRadiusMaxDp 外部指定模糊半径上限（dp）；null 走基准峰值；负值落 Unsupported
         */
        fun resolve(
            progress: Double,
            direction: ShadowDirection,
            pageThicknessDp: Double,
            stackedPages: Int,
            nightMode: Boolean,
            blurRadiusMaxDp: Double? = null,
        ): ShadowOutcome {
            if (!progress.isFinite() ||
                !pageThicknessDp.isFinite() ||
                (blurRadiusMaxDp != null && !blurRadiusMaxDp.isFinite())
            ) {
                return ShadowOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：进度 $progress、页厚 $pageThicknessDp、" +
                        "模糊上限 $blurRadiusMaxDp；无法参与角度与投影计算，须上层补有效采样",
                )
            }
            if (direction == ShadowDirection.UNKNOWN) {
                return ShadowOutcome.Unsupported(
                    "翻页方向未知：投影左右符号无依据；须上层补手势位移 / 速度方向后再求解",
                )
            }
            if (pageThicknessDp <= 0.0) {
                return ShadowOutcome.Unsupported(
                    "页厚非法：$pageThicknessDp dp（须 > 0）；页厚 ≤ 0 时厚度条与书页体量无定义",
                )
            }
            if (stackedPages <= 0) {
                return ShadowOutcome.Unsupported(
                    "叠压页数非法：$stackedPages（须 ≥ 1）；0 页叠压不存在可投影的书页",
                )
            }
            if (blurRadiusMaxDp != null && blurRadiusMaxDp < 0.0) {
                return ShadowOutcome.Unsupported(
                    "模糊半径上限非法：$blurRadiusMaxDp dp（须 ≥ 0）；负半径在渲染管线中无对应模糊核",
                )
            }

            val clampedReasons = mutableListOf<String>()

            // 进度越界夹取：拖过页缘是手势常态，夹取到端点即边界处置，并显式标记。
            val clampedProgress = progress.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
            if (progress < PROGRESS_MIN || progress > PROGRESS_MAX) {
                clampedReasons.add(
                    "进度越界：$progress，已夹取到 [${PROGRESS_MIN}, ${PROGRESS_MAX}] 端点",
                )
            }

            // 正弦波峰：两端归零、中段最大；投影类强度统一挂在这条曲线上。
            val wave = sin(PI * clampedProgress)
            val dirSign = when (direction) {
                ShadowDirection.FORWARD -> 1.0
                ShadowDirection.BACKWARD -> -1.0
                ShadowDirection.UNKNOWN -> 0.0
            }

            // 叠压增强：超出封顶页数后只按封顶页数叠加，投影不再随页数线性膨胀。
            val stackBoost = min(stackedPages, MAX_STACKED_PAGES)
            if (stackedPages > MAX_STACKED_PAGES) {
                clampedReasons.add(
                    "叠压页数 $stackedPages 超过上限 $MAX_STACKED_PAGES，投影叠加已封顶",
                )
            }
            val stackFactor = 1.0 + STACK_BOOST_PER_PAGE * (stackBoost - 1)

            val opacityCap = if (nightMode) NIGHT_MAX_OPACITY else DAY_MAX_OPACITY
            val blurCap = blurRadiusMaxDp ?: MAX_BLUR_RADIUS_DP

            val rawBlur = MAX_BLUR_RADIUS_DP * wave * stackFactor
            val blurRadius = min(rawBlur, blurCap)
            if (rawBlur > blurCap + CAP_EPSILON) {
                clampedReasons.add("模糊半径已触顶 $blurCap dp，超出部分被截断")
            }

            val rawOpacity = opacityCap * wave * stackFactor
            val shadowOpacity = min(rawOpacity, opacityCap)
            if (rawOpacity > opacityCap + CAP_EPSILON) {
                clampedReasons.add("不透明度已触顶 $opacityCap，超出部分被截断")
            }

            val stripWidth = min(
                BASE_STRIP_WIDTH_DP * (pageThicknessDp / REF_PAGE_THICKNESS_DP),
                MAX_STRIP_WIDTH_DP,
            )
            if (stripWidth >= MAX_STRIP_WIDTH_DP - CAP_EPSILON) {
                clampedReasons.add("厚度条宽度已触顶 ${MAX_STRIP_WIDTH_DP} dp")
            }

            val params = PageShadowParams(
                bendAngleDeg = MAX_BEND_ANGLE_DEG * wave,
                shadowOffsetXDp = dirSign * MAX_SHADOW_OFFSET_X_DP * wave,
                shadowOffsetYDp = MAX_SHADOW_OFFSET_Y_DP * wave,
                blurRadiusDp = blurRadius,
                thicknessStripWidthDp = stripWidth,
                backPageVisibleRatio = clampedProgress,
                spineVignetteStrength = SPINE_VIGNETTE_BASE +
                    (SPINE_VIGNETTE_PEAK - SPINE_VIGNETTE_BASE) * wave,
                shadowOpacity = shadowOpacity,
            )

            return if (clampedReasons.isNotEmpty()) {
                ShadowOutcome.Clamped(shadow = params, reason = clampedReasons.joinToString("；"))
            } else {
                ShadowOutcome.Resolved(shadow = params, degraded = nightMode)
            }
        }
    }
}

/**
 * 书页阴影参数纯函数门面（归功能侧）：规则全部收口在
 * [PageShadowContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [PageShadowContract.ShadowOutcome]，不裸写嵌套类型。
 */
object PageShadowResolver : PageShadowContract {

    /** 求解门面：委托 [PageShadowContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        progress: Double,
        direction: PageShadowContract.ShadowDirection,
        pageThicknessDp: Double,
        stackedPages: Int,
        nightMode: Boolean,
        blurRadiusMaxDp: Double? = null,
    ): PageShadowContract.ShadowOutcome =
        PageShadowContract.Contract.resolve(
            progress,
            direction,
            pageThicknessDp,
            stackedPages,
            nightMode,
            blurRadiusMaxDp,
        )
}
