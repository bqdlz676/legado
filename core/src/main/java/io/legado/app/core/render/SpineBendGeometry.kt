package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * 书籍开合角与书脊压脊变形几何契约（功能侧冻结项，纯 JVM，只出几何与明暗系数，无绘制）。
 *
 * 本契约只做「书脊随开合角的压脊形变求解」：给定开合角（0 合到 180 平摊）、书厚、
 * 页数、脊宽与同时可见层数，算出脊部弯曲圆弧的半径 / 圆心 / 拱高、左右页在脊部的内收量
 * （内侧被压窄的宽度）、脊部投影明暗系数（越弯越暗）、脊背高光沿脊轴中线的偏移量、
 * 多层页面同时可见时的扇形展开角间距；达到平摊角后脊背拉平、停止加暗。实际 Canvas /
 * Compose 上屏、绢帛底纹、暖金辉光、墨爆粒子、磨砂毛玻璃与光照合成归视觉层另单，core
 * 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔分工口径〕
 * - W87 [StitchBindingLayout]（线装锁线）：管单本书内折帖切分、折缝位置、沿脊锁线针位与
 *   帖间叠压次序；本件不管折帖、不管针位、不管叠压，只推演脊部一条弧的形变与明暗系数。
 * - W103 [PageCurlGeometry]（翻角卷曲）：管翻页过程中拖拽点驱动的翻角圆柱卷曲曲面、卷曲轴
 *   与卷边局部投影；本件不管翻页手势、不管翻角网格、不管背面镜像，只消费开合角这一整体
 *   状态量。两件由接线层各自挂载，互不持有对方状态。
 *
 * 〔坐标口径〕页面为 z=0 平面，dp 单位；x 横过书脊（脊轴在 x=0，左右页向 ±x 展开），
 * y 沿脊轴自天头向地脚，z 出平面；脊部拱起向 −z（背向阅读面）。横排 / 竖排左右镜像归
 * 接线层解释，core 不把左右写死。
 *
 * 〔形变口径·冻结〕开合角 θ ∈ [0°, 180°]；弯曲因子 b = 4·u·(1−u)，u = θ/180，闭合
 * （u=0）与平摊（u=1）两端 b=0、零弯，半开 b=1 弧最紧。圆弧半径随 b 增大而收窄；
 * 明暗系数随 b² 加深；内收量、高光偏移、扇形角间距均随 b 线性缩放，b=0 时全部归零。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）落 [SpineBendOutcome.InsufficientData]；
 * 页数 0 落 [SpineBendOutcome.InsufficientData]；开合角越界（<0 或 >180）、书厚 ≤0、
 * 页数 ≤1、脊宽 ≤0、页宽 ≤0、可见层数 ≤0、明暗系数越出 [0,1] 落
 * [SpineBendOutcome.OverBent]；闭合近 0 与平摊近 180 落 [SpineBendOutcome.Flattened]；
 * 中段成弧落 [SpineBendOutcome.Bent]。不抛异常穿透、不返 `null`、不静默补默认几何、
 * 不读时钟与平台状态。
 */
interface SpineBendGeometryContract {

    /**
     * 脊部三维点（dp）。〔为什么单列〕几何层不绑定 `Offset` / `PointF`，纯双精度三元组
     * 便于单测逐分量核对，也不引入平台图形类型。
     */
    data class SpinePoint(
        val x: Double,
        val y: Double,
        val z: Double,
    )

    /**
     * 脊部弯曲圆弧快照。
     *
     * @param radiusDp 圆弧半径（dp）；拉平态取 [Contract.STRAIGHT_RADIUS_DP] 哨兵值，
     *   表示曲率为零的直线
     * @param center 圆心；弧顶贴脊根 (0,0,0)，圆心在背向阅读面一侧 z=−radiusDp
     * @param arcAngleDeg 弧所对圆心角（度）；0 = 拉平无弧
     * @param sagittaDp 拱高（dp）：弧顶相对两端连线的垂起高度；0 = 无拱起
     */
    data class SpineArc(
        val radiusDp: Double,
        val center: SpinePoint,
        val arcAngleDeg: Double,
        val sagittaDp: Double,
    )

    /**
     * 左右页脊部内收快照：内侧被压窄的量与压窄后内侧版面宽。
     *
     * @param leftPullDp 左页脊侧内收量（dp）；0 = 未压窄
     * @param rightPullDp 右页脊侧内收量（dp）；0 = 未压窄
     * @param leftInnerWidthDp 左页压窄后内侧版面宽（dp）；不小于 0
     * @param rightInnerWidthDp 右页压窄后内侧版面宽（dp）；不小于 0
     */
    data class PageInset(
        val leftPullDp: Double,
        val rightPullDp: Double,
        val leftInnerWidthDp: Double,
        val rightInnerWidthDp: Double,
    )

    /**
     * 脊背高光位置快照：基准中线 + 沿脊轴 / 横向偏移量。
     *
     * @param centerXDp 高光基准中线 x（dp，脊轴处为 0）
     * @param centerYDp 高光基准中线 y（dp，脊根原点）
     * @param offsetXDp 高光横向偏移（dp）；随弯曲量缩放，0 = 居中
     * @param offsetYDp 高光沿脊轴偏移（dp）；随弯曲量缩放，0 = 贴中线
     */
    data class HighlightPosition(
        val centerXDp: Double,
        val centerYDp: Double,
        val offsetXDp: Double,
        val offsetYDp: Double,
    )

    /**
     * 多层页面扇形展开快照：同时可见的纸层绕脊轴铺开的角间距。
     *
     * @param layerCount 可见层数（≥2）
     * @param fanAngleDeg 扇形总展开角（度）；0 = 各层重合无展开
     * @param spacingDeg 相邻层角间距（度）；层数 ≤1 时为 0
     * @param layerAnglesDeg 各层相对中线的角位置（度），自左向右均布；列表长度 =
     *   [layerCount]，首末层对称落在 ±fanAngleDeg/2
     */
    data class LayerFan(
        val layerCount: Int,
        val fanAngleDeg: Double,
        val spacingDeg: Double,
        val layerAnglesDeg: List<Double>,
    )

    /**
     * 脊部形变几何快照（不可变；上层渲染层逐分量消费，拿不到内核可变状态）。
     *
     * @param arc 脊部弯曲圆弧
     * @param inset 左右页脊部内收量
     * @param highlight 脊背高光位置
     * @param fan 多层页面扇形展开
     * @param straight 是否拉平；`true` 时圆弧退化为直线、明暗与偏移全部归零
     */
    data class SpineShape(
        val arc: SpineArc,
        val inset: PageInset,
        val highlight: HighlightPosition,
        val fan: LayerFan,
        val straight: Boolean,
    )

    /** 脊部形变封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface SpineBendOutcome {

        /**
         * 成弧：开合角处于中段，脊部弯曲圆弧、内收、高光、扇形展开齐备。
         *
         * @param shape 脊部形变几何快照
         * @param shade 脊部投影明暗系数，闭区间 [0,1]；越大越暗，0 = 无压暗
         */
        data class Bent(
            val shape: SpineShape,
            val shade: Double,
        ) : SpineBendOutcome

        /**
         * 拉平：闭合叠合或达到平摊角，脊背拉成直线，停止加暗；仍回传一张全零弯的
         * 退化几何供视觉层复用，[reason] 说明拉平成因（闭合 / 平摊）。
         */
        data class Flattened(
            val shape: SpineShape,
            val reason: String,
        ) : SpineBendOutcome

        /**
         * 不可受理：开合角越界、书厚 ≤0、页数 ≤1、脊宽 ≤0、页宽 ≤0、可见层数 ≤0、
         * 明暗系数越出 [0,1] 等规格外输入；[shape] 为零弯退化快照，[reason] 说明哪
         * 一项不合法，core 不就近截断、不猜默认几何。
         */
        data class OverBent(
            val shape: SpineShape,
            val reason: String,
        ) : SpineBendOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，或页数为 0 无版面可压；
         * [reason] 说明缺哪一项，上层应回采样源补值后重算。
         */
        data class InsufficientData(val reason: String) : SpineBendOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 开合角合法区间下界（0° = 左右页完全叠合）。 */
        const val ANGLE_MIN_DEG = 0.0

        /** 开合角合法区间上界（180° = 双页平摊成一直线）。 */
        const val ANGLE_MAX_DEG = 180.0

        /** 闭合判据容差：开合角小于此值视为未起弯，落 Flattened。 */
        const val CLOSED_EPSILON = 1e-4

        /** 平摊判据容差：开合角距 180° 小于此值视为已拉平，落 Flattened。 */
        const val FLAT_EPSILON = 1e-4

        /** 基准圆弧半径（dp）：弯曲因子 0 时的大半径（近直线）。 */
        const val BASE_ARC_RADIUS_DP = 96.0

        /** 最紧圆弧半径（dp）：弯曲因子 1 时的脊部半径；再小会自相交，封下界。 */
        const val MIN_ARC_RADIUS_DP = 18.0

        /** 拉平态半径哨兵（dp）：曲率为零的直线用一个足够大的有限值表示，避免除零。 */
        const val STRAIGHT_RADIUS_DP = 10_000.0

        /** 峰值弧所对圆心角（度）：弯曲因子 1 时脊部弧角；越此角弧面自相交。 */
        const val MAX_ARC_ANGLE_DEG = 60.0

        /** 脊部内收量占脊宽比例：内收量 = 脊宽 × 此比例 × 弯曲因子。 */
        const val PULL_RATIO = 0.18

        /** 参考书厚（dp）：内收量按实际厚 / 参考厚折算，厚书脊侧压窄更明显。 */
        const val REFERENCE_BOOK_THICKNESS_DP = 1.2

        /** 书厚折算系数上下界：厚书再厚也不把内收量放大过两倍，薄书不低于半倍。 */
        const val THICKNESS_SCALE_MIN = 0.5
        const val THICKNESS_SCALE_MAX = 2.0

        /** 明暗系数峰值：弯曲因子 1 时脊部最深压黑量；闭区间 [0,1] 内。 */
        const val PEAK_SHADE = 0.55

        /** 明暗系数合法下界；越界落 OverBent。 */
        const val SHADE_MIN = 0.0

        /** 明暗系数合法上界；越界落 OverBent。 */
        const val SHADE_MAX = 1.0

        /** 高光横向偏移占脊宽比例：偏移 = 脊宽 × 此比例 × 弯曲因子。 */
        const val HIGHLIGHT_LATERAL_RATIO = 0.05

        /** 高光沿脊轴偏移占脊宽比例：偏移 = 脊宽 × 此比例 × 弯曲因子。 */
        const val HIGHLIGHT_AXIS_RATIO = 0.12

        /** 多层扇形总展开角峰值（度）：弯曲因子 1 时可见层铺开的总角宽。 */
        const val MAX_FAN_ANGLE_DEG = 24.0

        /** 默认单页版面宽（dp）：未显式给定页宽时，内侧版面宽按此折算。 */
        const val DEFAULT_PAGE_WIDTH_DP = 160.0

        /** 默认同时可见层数：未显式指定时取此值，并受页数上限约束。 */
        const val DEFAULT_VISIBLE_LAYERS = 3

        /** 可受理最少页数：单页无左右页对照，脊部压脊无定义。 */
        const val MIN_PAGE_COUNT = 2

        /**
         * 由开合角 / 书厚 / 页数 / 脊宽求解书脊压脊形变。
         *
         * 校验顺序：非有限 → 页数 0 → 页数负 / 1 → 书厚 ≤0 → 脊宽 ≤0 → 页宽 ≤0 →
         * 可见层数 ≤0 → 开合角越界 → 明暗系数越界；任一不合法直接返回对应边界态。
         * 合法输入先算弯曲因子，再按闭合 / 平摊 / 中段三态收口。
         */
        fun resolve(request: SpineBendRequest): SpineBendOutcome {
            val finiteCheck = checkFinite(request)
            if (finiteCheck != null) return finiteCheck

            if (request.pageCount == 0) {
                return SpineBendOutcome.InsufficientData(
                    "页数为 0：无版面可压脊，须上层回传至少一页内容",
                )
            }
            if (request.pageCount < 0 || request.pageCount < MIN_PAGE_COUNT) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "页数非法：${request.pageCount}（须 ≥ $MIN_PAGE_COUNT）；" +
                        "单页无左右页对照，脊部压脊无定义",
                )
            }
            if (request.bookThicknessDp <= 0.0) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "书厚非法：${request.bookThicknessDp} dp（须 > 0）；" +
                        "非正书厚下纸叠厚度与内收折算无定义",
                )
            }
            if (request.spineWidthDp <= 0.0) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "脊宽非法：${request.spineWidthDp} dp（须 > 0）；" +
                        "非正脊宽下内收量与高光偏移无横向预算",
                )
            }
            if (request.pageWidthDp <= 0.0) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "页宽非法：${request.pageWidthDp} dp（须 > 0）；" +
                        "非正页宽下内侧版面宽无宽度",
                )
            }
            val layers = resolveLayerCount(request)
            if (layers < MIN_PAGE_COUNT) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "可见层数非法：$layers（须 ≥ $MIN_PAGE_COUNT）；" +
                        "单层无扇形展开可排",
                )
            }
            if (request.openingAngleDeg < ANGLE_MIN_DEG - ANGLE_EPSILON ||
                request.openingAngleDeg > ANGLE_MAX_DEG + ANGLE_EPSILON
            ) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "开合角非法：${request.openingAngleDeg} 度" +
                        "（须在 [$ANGLE_MIN_DEG, $ANGLE_MAX_DEG] 内）；" +
                        "越界后脊部弧模型自相交或无对应物理状态",
                )
            }

            val angle = request.openingAngleDeg.coerceIn(ANGLE_MIN_DEG, ANGLE_MAX_DEG)
            val bend = bendFactor(angle)

            // 闭合近 0：左右页叠合，脊部无可见弯折，出全零弯退化几何。
            if (angle <= CLOSED_EPSILON) {
                val shape = buildShape(request, bend = 0.0, layers = layers, straight = true)
                return SpineBendOutcome.Flattened(
                    shape = shape,
                    reason = "闭合叠合：开合角近 $ANGLE_MIN_DEG，左右页叠合，脊部无可见弯折",
                )
            }
            // 平摊近 180：脊背拉成直线，停止加暗；明暗与偏移全部归零。
            if (angle >= ANGLE_MAX_DEG - FLAT_EPSILON) {
                val shape = buildShape(request, bend = 0.0, layers = layers, straight = true)
                return SpineBendOutcome.Flattened(
                    shape = shape,
                    reason = "达到平摊角：开合角近 $ANGLE_MAX_DEG，脊背拉平并停止加暗",
                )
            }

            val shade = PEAK_SHADE * bend * bend
            if (shade < SHADE_MIN || shade > SHADE_MAX) {
                return SpineBendOutcome.OverBent(
                    degenerateShape(),
                    "明暗系数越界：$shade（须在 [$SHADE_MIN, $SHADE_MAX] 内）；" +
                        "系数出界说明峰值配方失真，须上层调整 PEAK_SHADE",
                )
            }

            val shape = buildShape(request, bend = bend, layers = layers, straight = false)
            return SpineBendOutcome.Bent(shape = shape, shade = shade)
        }

        /** 非有限输入闸：任一参与几何计算的标量为 NaN / ±Infinity 即拒入。 */
        private fun checkFinite(request: SpineBendRequest):
            SpineBendOutcome.InsufficientData? {
            val candidates = listOf(
                "开合角" to request.openingAngleDeg,
                "书厚" to request.bookThicknessDp,
                "脊宽" to request.spineWidthDp,
                "页宽" to request.pageWidthDp,
            )
            val bad = candidates.firstOrNull { !it.second.isFinite() }
            if (bad != null) {
                return SpineBendOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity）：${bad.first} = ${bad.second}；" +
                        "无法参与半径 / 角度 / 明暗计算，须上层补有效采样",
                )
            }
            return null
        }

        /** 可见层数：显式给定用给定值，缺省取默认值并受页数上限约束。 */
        private fun resolveLayerCount(request: SpineBendRequest): Int {
            val explicit = request.visibleLayerCount ?: DEFAULT_VISIBLE_LAYERS
            return min(explicit, request.pageCount)
        }

        /**
         * 弯曲因子：b = 4·u·(1−u)，u = 开合角 / 180；两端闭合 / 平摊为 0，半开为 1。
         * 〔为什么用抛物线〕两端拉平、中段最紧的形态与真实书脊开合一致；正弦曲线在端点
         * 导数不为零会带来回弹抖动，抛物线两端导数对称归零，翻页帧上更稳。
         */
        private fun bendFactor(angleDeg: Double): Double {
            val u = (angleDeg - ANGLE_MIN_DEG) / (ANGLE_MAX_DEG - ANGLE_MIN_DEG)
            return 4.0 * u * (1.0 - u)
        }

        /** 组一张零弯退化几何：受理拒绝 / 拉平时回传，字段全部归零，圆心贴原点。 */
        private fun degenerateShape(): SpineShape {
            val straightArc = SpineArc(
                radiusDp = STRAIGHT_RADIUS_DP,
                center = SpinePoint(0.0, 0.0, 0.0),
                arcAngleDeg = 0.0,
                sagittaDp = 0.0,
            )
            val zeroInset = PageInset(0.0, 0.0, 0.0, 0.0)
            val zeroHighlight = HighlightPosition(0.0, 0.0, 0.0, 0.0)
            val zeroFan = LayerFan(MIN_PAGE_COUNT, 0.0, 0.0, listOf(0.0, 0.0))
            return SpineShape(
                arc = straightArc,
                inset = zeroInset,
                highlight = zeroHighlight,
                fan = zeroFan,
                straight = true,
            )
        }

        /**
         * 组脊部形变几何：圆弧、内收、高光、扇形四段按同一弯曲因子缩放。
         * @param bend 弯曲因子 [0,1]；0 = 拉平，1 = 最紧
         * @param layers 可见层数（≥2）
         * @param straight 是否拉平；拉平时半径取哨兵值、拱高 / 偏移归零
         */
        private fun buildShape(
            request: SpineBendRequest,
            bend: Double,
            layers: Int,
            straight: Boolean,
        ): SpineShape {
            val arc = buildArc(bend, straight)
            val inset = buildInset(request, bend)
            val highlight = buildHighlight(request, bend)
            val fan = buildFan(bend, layers)
            return SpineShape(
                arc = arc,
                inset = inset,
                highlight = highlight,
                fan = fan,
                straight = straight,
            )
        }

        /** 圆弧：半径随弯曲因子收窄，弧角与拱高随因子缩放；拉平态出直线哨兵。 */
        private fun buildArc(bend: Double, straight: Boolean): SpineArc {
            if (straight) {
                return SpineArc(
                    radiusDp = STRAIGHT_RADIUS_DP,
                    center = SpinePoint(0.0, 0.0, 0.0),
                    arcAngleDeg = 0.0,
                    sagittaDp = 0.0,
                )
            }
            val radius = MIN_ARC_RADIUS_DP +
                (BASE_ARC_RADIUS_DP - MIN_ARC_RADIUS_DP) * (1.0 - bend)
            val arcAngleDeg = MAX_ARC_ANGLE_DEG * bend
            val halfRad = arcAngleDeg * PI / 180.0 / 2.0
            val sagitta = radius * (1.0 - cos(halfRad))
            return SpineArc(
                radiusDp = radius,
                center = SpinePoint(0.0, 0.0, -radius),
                arcAngleDeg = arcAngleDeg,
                sagittaDp = sagitta,
            )
        }

        /** 内收：左右页等幅压窄；书厚折算系数封上下界，内侧版面宽不为负。 */
        private fun buildInset(request: SpineBendRequest, bend: Double): PageInset {
            val thicknessScale = (request.bookThicknessDp / REFERENCE_BOOK_THICKNESS_DP)
                .coerceIn(THICKNESS_SCALE_MIN, THICKNESS_SCALE_MAX)
            val pull = request.spineWidthDp * PULL_RATIO * bend * thicknessScale
            val innerLeft = max(0.0, request.pageWidthDp - pull)
            val innerRight = max(0.0, request.pageWidthDp - pull)
            return PageInset(
                leftPullDp = pull,
                rightPullDp = pull,
                leftInnerWidthDp = innerLeft,
                rightInnerWidthDp = innerRight,
            )
        }

        /** 高光：基准贴脊轴中线，横向 / 沿脊轴偏移随弯曲因子与脊宽缩放。 */
        private fun buildHighlight(request: SpineBendRequest, bend: Double): HighlightPosition {
            return HighlightPosition(
                centerXDp = 0.0,
                centerYDp = 0.0,
                offsetXDp = request.spineWidthDp * HIGHLIGHT_LATERAL_RATIO * bend,
                offsetYDp = request.spineWidthDp * HIGHLIGHT_AXIS_RATIO * bend,
            )
        }

        /** 扇形：总展开角随弯曲因子缩放，层间角间距 = 总角 /（层数 − 1），位置对称均布。 */
        private fun buildFan(bend: Double, layers: Int): LayerFan {
            val fanAngleDeg = MAX_FAN_ANGLE_DEG * bend
            val spacing = if (layers <= 1) 0.0 else fanAngleDeg / (layers - 1)
            val angles = ArrayList<Double>(layers)
            repeat(layers) { i ->
                val t = if (layers == 1) 0.5 else i.toDouble() / (layers - 1)
                angles.add(-fanAngleDeg / 2.0 + t * fanAngleDeg)
            }
            return LayerFan(
                layerCount = layers,
                fanAngleDeg = fanAngleDeg,
                spacingDeg = spacing,
                layerAnglesDeg = angles,
            )
        }
    }

    /**
     * 求解输入快照（不可变纯数据；判定函数只读它，不就地改字段）。
     *
     * @param openingAngleDeg 开合角（度），闭区间 [0,180]；0 = 闭合叠合，180 = 平摊
     * @param bookThicknessDp 书厚（dp），必须 > 0；决定内收量的厚书折算系数
     * @param pageCount 全书页数；必须 ≥ 2；0 落 InsufficientData，1 / 负值落 OverBent
     * @param spineWidthDp 书脊宽（dp），必须 > 0；决定内收量与高光偏移的横向预算
     * @param pageWidthDp 单页版面宽（dp），必须 > 0；缺省取 [Contract.DEFAULT_PAGE_WIDTH_DP]
     * @param visibleLayerCount 同时可见层数；null 取 [Contract.DEFAULT_VISIBLE_LAYERS]，
     *   且不超过 [pageCount]；≤0 落 OverBent
     */
    data class SpineBendRequest(
        val openingAngleDeg: Double,
        val bookThicknessDp: Double,
        val pageCount: Int,
        val spineWidthDp: Double,
        val pageWidthDp: Double = Contract.DEFAULT_PAGE_WIDTH_DP,
        val visibleLayerCount: Int? = null,
    )
}

/** 角度越界判定容差：浮点比较小于此余量不算越界，避免末帧抖动反复拒绝。 */
private const val ANGLE_EPSILON = 1e-6

/**
 * 书脊压脊几何纯函数门面（归功能侧）：规则全部收口在
 * [SpineBendGeometryContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [SpineBendGeometryContract.SpineBendOutcome]，不裸写嵌套类型。
 */
object SpineBendGeometry : SpineBendGeometryContract {

    /** 求解门面：委托 [SpineBendGeometryContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        request: SpineBendGeometryContract.SpineBendRequest,
    ): SpineBendGeometryContract.SpineBendOutcome =
        SpineBendGeometryContract.Contract.resolve(request)
}
