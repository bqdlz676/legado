package io.legado.app.core.render

import kotlin.math.abs
import kotlin.math.min

/**
 * 旧化痕迹（折痕 / 书口泛黄 / 霉斑 / 水渍环）确定性分布契约（功能侧冻结项，规则收口在
 * core，纯 JVM 只出数值场与几何，不绘图、不叠色、不读平台随机源）。
 *
 * 本件只求解「一本书纸面的宏观旧化痕迹分布」：以整数种子 + 页序确定性生成对折线与
 * 四角折角的细暗带、离边越近越黄的书口晕、按确定性哈希落位的零星霉斑、同心弧带水渍环；
 * 所有痕迹强度归一到 [0,1]，叠加顺序固定为先污渍（泛黄 / 霉斑 / 水渍环）后折痕，痕迹
 * 侵入版心可读区时外移或衰减并登记避让记录。不叠细噪、不管织纹、不合成图层。
 *
 * 〔与 W120 纸面噪声分工·冻结〕[PaperNoiseTextureContract]（W120）出随机 fbm 细噪场：
 * 纤维走向、颗粒密度是统计起伏的微观细噪；本件出宏观旧化痕迹，每条痕迹有可复算的几何
 * （线段 / 圆心 / 半径 / 环带），不是逐像素噪声。本件不叠加 W120 的细噪通道，W120 也
 * 不求解折痕与霉斑；两层各出各的数值，叠哪一级底色、用什么色相乘归接线 / 视觉层另单。
 *
 * 〔与 W133 绢帛织纹分工·冻结〕[SilkWeavePatternContract]（W133）出严格周期的经纬
 * 编织结构矩阵；本件不求解织纹、不管织物浮沉，二者输入域与输出形态互不重叠。Canvas
 * 上屏、位图缓存、瓦片纹理上传归视觉层另单，core 零 `android.*` / `io.legado.app.ui.*`
 * import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔确定性·冻结〕同种子、同页序、同尺寸无论调用多少次，痕迹列表逐项逐位相等；不读时钟、
 * 不持可变池、不依赖平台状态。落位哈希自行实现整数雪崩，禁用 `kotlin.random` 全局态。
 *
 * 〔边界口径·冻结〕页面尺寸 / 黄化强度含 NaN / ±Infinity 落
 * [PaperAgingMarkOutcome.InsufficientData]；页面尺寸 ≤ 0、折痕数 ≤ 0、污渍上限为负、
 * 黄化强度为负、种子缺失或非整数落 [PaperAgingMarkOutcome.Degraded]（拒入占位，reason
 * 可回源）；折痕数 / 污渍上限 / 黄化强度超上限走有界收口，痕迹可用并在 reason 记收口；
 * 候选痕迹侵入版心被外移 / 衰减 / 舍弃落 [PaperAgingMarkOutcome.Restricted]，避让逐条
 * 登记。禁 null 兜底、禁裸抛、禁静默降级。
 */
interface PaperAgingMarkContract {

    /** 页边四向：上 / 下 / 左 / 右；书口泛黄晕按向取带，折角沿向贴边。 */
    enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

    /** 四角：左上 / 右上 / 左下 / 右下；页序奇偶镜像时左右两角互换。 */
    enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** 痕迹分层相位：先污渍后折痕；叠加顺序由本相位固定，本件只出序位，不做混色。 */
    enum class Phase { STAIN, FOLD }

    /** 避让处置动作：候选痕迹侵入版心后的三种收口方式，登记在 [AvoidedMark] 供回源。 */
    enum class AvoidAction { DISPLACED, ATTENUATED, DROPPED }

    /** 二维点（纯数据，不绑定平台坐标类型）：[x] 横向、[y] 纵向连续坐标。 */
    data class MarkPoint(val x: Double, val y: Double)

    /** 版心可读区矩形（连续坐标，左上原点）；痕迹侵入此矩形即衰减或外移。 */
    data class TextRect(val x: Double, val y: Double, val width: Double, val height: Double)

    /** 折痕线段：对折线与折角翻边共用；细暗带由宽度与强度承接，本件不出颜色。[corner] 对折线为 null。 */
    data class FoldLine(
        val corner: Corner?,
        val start: MarkPoint,
        val end: MarkPoint,
        val width: Double,
        val intensity: Double,
    )

    /** 四角折角：角点内收成顶点，两条腿贴页边；翻起强度归一 [0,1]。 */
    data class CornerFold(
        val corner: Corner,
        val apex: MarkPoint,
        val legA: FoldLine,
        val legB: FoldLine,
        val intensity: Double,
    )

    /** 书口泛黄带：离边越近越黄；[bandWidth] 晕染宽度，[peakIntensity] 贴边峰值强度 [0,1]。 */
    data class YellowBand(val edge: Edge, val bandWidth: Double, val peakIntensity: Double)

    /** 零星霉斑：圆心 / 半径 / 强度；圆心由确定性哈希落在版心之外的页边带。 */
    data class MoldSpot(val center: MarkPoint, val radius: Double, val intensity: Double)

    /** 水渍环：同心弧带；外缘深 [rimIntensity]，环心浅 [centerIntensity]，不绘水色。 */
    data class WaterRing(
        val center: MarkPoint,
        val innerRadius: Double,
        val outerRadius: Double,
        val centerIntensity: Double,
        val rimIntensity: Double,
    )

    /**
     * 旧化痕迹条目（不可变；[phase] 决定叠加顺序，强度归一 [0,1]）。
     */
    sealed interface AgingMark {
        /** 所属相位：污渍在前，折痕在后。 */
        val phase: Phase

        /** 条目主强度，闭区间 [0,1]；环带类以深边强度为主强度。 */
        val intensity: Double

        /** 对折线 / 折角腿线段条目。 */
        data class FoldLineMark(val line: FoldLine) : AgingMark {
            override val phase: Phase = Phase.FOLD
            override val intensity: Double = line.intensity
        }

        /** 四角折角条目。 */
        data class CornerMark(val fold: CornerFold) : AgingMark {
            override val phase: Phase = Phase.FOLD
            override val intensity: Double = fold.intensity
        }

        /** 书口泛黄带条目。 */
        data class YellowMark(val band: YellowBand) : AgingMark {
            override val phase: Phase = Phase.STAIN
            override val intensity: Double = band.peakIntensity
        }

        /** 零星霉斑条目。 */
        data class MoldMark(val spot: MoldSpot) : AgingMark {
            override val phase: Phase = Phase.STAIN
            override val intensity: Double = spot.intensity
        }

        /** 水渍环条目。 */
        data class RingMark(val ring: WaterRing) : AgingMark {
            override val phase: Phase = Phase.STAIN
            override val intensity: Double = ring.rimIntensity
        }
    }

    /** 避让记录：候选痕迹侵入版心被外移 / 衰减 / 舍弃；[candidate] 为原始候选坐标，[reason] 可回源。 */
    data class AvoidedMark(
        val kind: String,
        val candidate: MarkPoint,
        val action: AvoidAction,
        val originalIntensity: Double,
        val adjustedIntensity: Double,
        val reason: String,
    )

    /** 一次生成得到的旧化痕迹场快照（不可变；上层只读取样结果，不回写内核状态）。 */
    data class AgingField(
        val pageWidth: Double,
        val pageHeight: Double,
        val pageIndex: Int,
        val seed: Long,
        val mirrored: Boolean,
        val textRect: TextRect,
        val yellowingStrength: Double,
        val effectiveStainCap: Int,
        val marks: List<AgingMark>,
    )

    /** 旧化痕迹分布封闭结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface PaperAgingMarkOutcome {

        /**
         * 生成成功：无候选侵入版心需要避让，痕迹列表按「先污渍后折痕」排定。
         *
         * @param marks 痕迹列表（叠加顺序已定）
         * @param field 场快照，[AgingField.marks] 与 [marks] 一致
         */
        data class Aged(val marks: List<AgingMark>, val field: AgingField) : PaperAgingMarkOutcome

        /**
         * 生成完成但有候选被避让：部分霉斑 / 水渍环候选侵入版心，经外移 / 衰减 / 舍弃
         * 收口；[avoided] 逐条登记处置，[marks] 为收口后入列的痕迹。
         */
        data class Restricted(
            val marks: List<AgingMark>,
            val avoided: List<AvoidedMark>,
            val reason: String,
        ) : PaperAgingMarkOutcome

        /**
         * 降级 / 拒入出口：规格外拒入时 [marks] 为空壳占位；有界收口时 [marks] 为
         * 收口后结果。两种成因都带 reason，不静默兜底。
         */
        data class Degraded(val marks: List<AgingMark>, val reason: String) : PaperAgingMarkOutcome

        /** 数据不足：含 NaN / ±Infinity 等非有限值；[reason] 说明缺哪一项，补有限值后重算。 */
        data class InsufficientData(val reason: String) : PaperAgingMarkOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        const val MIN_PAGE_DIM: Double = 1.0 // 合法页面尺寸下界：宽 / 高必须 > 0；≤ 0 无坐标域，拒入不按 1 兜底
        const val MIN_FOLDS: Int = 1 // 合法折痕数下界：至少 1 条折角；≤ 0 拒入
        const val MAX_CORNER_FOLDS: Int = 4 // 折角数上限：四角各一，超出截到此值，避免一边叠多条暗带
        const val MIN_STAINS: Int = 0 // 合法污渍下限：霉斑 + 水渍环条数不得为负；负值拒入
        const val MAX_STAINS: Int = 24 // 污渍条数上限：超出截到此值，限制入列数量与上屏成本（预算归 W54 另单）
        const val MIN_YELLOW: Double = 0.0 // 黄化强度下界：0 表示不泛黄；负值无映射口径，拒入
        const val MAX_YELLOW: Double = 1.0 // 黄化强度上界：1 为满黄；超过夹回端点，避免书口盖过正文底色
        const val DEFAULT_YELLOW_STRENGTH: Double = 0.35 // 默认黄化强度：轻微旧化，调用方可在合法区间内另给
        const val DEFAULT_STAIN_CAP: Int = 8 // 默认污渍上限：8 条霉斑 / 水渍环，中等旧化密度
        private const val TEXT_INSET_RATIO: Double = 0.10 // 版心默认内边距占短边比例：未显式给矩形时按此留页边可读区
        private const val FOLD_INSET_RATIO: Double = 0.18 // 折角内收距占短边比例：角点向版心方向退这么远成顶点
        private const val FOLD_WIDTH_RATIO: Double = 0.008 // 折痕暗带宽度占短边比例：细暗带，不压成粗块
        private const val YELLOW_BAND_RATIO: Double = 0.12 // 泛黄晕染宽度占短边比例：离边越远衰减越快，晕带不出此宽度
        private const val MOLD_RADIUS_MIN_RATIO: Double = 0.02 // 霉斑半径占短边比例下界：最小斑径
        private const val MOLD_RADIUS_MAX_RATIO: Double = 0.06 // 霉斑半径占短边比例上界：避免霉斑连成大片污渍
        private const val RING_BAND_RATIO: Double = 0.05 // 水渍环带宽占短边比例：环带内外半径之差
        private const val CENTRAL_FOLD_INTENSITY: Double = 0.32 // 对折线基准强度：细暗带，闭区间 [0,1]
        private const val CORNER_FOLD_INTENSITY: Double = 0.28 // 折角翻起基准强度：略弱于对折线，闭区间 [0,1]
        private const val MOLD_INTENSITY_MIN: Double = 0.15 // 霉斑强度下界：哈希落位后夹到此档以上，避免淡到看不见
        private const val MOLD_INTENSITY_MAX: Double = 0.50 // 霉斑强度上界：不盖过正文墨迹
        private const val RING_CENTER_INTENSITY: Double = 0.18 // 水渍环环心浅渍基准强度：中心浅
        private const val RING_RIM_INTENSITY: Double = 0.42 // 水渍环深边基准强度：外缘深
        private const val AVOID_ATTENUATION: Double = 0.10 // 版心避让强度阈值：侵入版心时衰减到此阈值以下不再遮挡阅读
        private const val RING_SHARE: Double = 0.5 // 霉斑 / 水渍环各占污渍上限比例：一半霉斑一半环，环数向下取整
        private const val MOLD_SALT: Long = 0x6D6F6C6DL // 霉斑层种子盐：与折痕 / 泛黄哈希错开模位，避免落位同模重合
        private const val RING_SALT: Long = 0x72696E67L // 水渍环层种子盐：环心哈希与霉斑错开模位
        private const val FOLD_SALT: Long = 0x666F6C64L // 折角层种子盐：折角内收微量偏移由独立盐派生
        // 0x9E3779B97F4A7C15 按有符号 Long 补码书写；整数位模式不变，只要求序列确定。
        private const val MUL_X: Long = -7046029254386353131L // 哈希混合乘数（序号）：整数雪崩常量，只要求序列确定，不要求密码学强度
        private const val MIX_ROUND: Long = 0xFF51AFD7ED55CCDL // 哈希二次混合乘数：整数雪崩收尾常量
        private const val HASH_MASK: Long = 0x7FFFFFFFL // 格点哈希掩码：取正 31 位折算到 [0,1)

        /**
         * 旧化痕迹主入口：按页面尺寸、页序、种子与旧化档位生成痕迹分布场。
         *
         * 校验顺序：非有限值闸 → 种子闸 → 页面尺寸闸 → 折痕数闸 → 污渍上限闸 →
         * 黄化强度闸；合法输入按版心矩形装配折痕、泛黄、霉斑与水渍环。
         *
         * @param pageWidth 页面宽度；必须 > 0 且有限
         * @param pageHeight 页面高度；必须 > 0 且有限
         * @param pageIndex 页序；奇偶决定横向镜像（负页序按奇偶取模同样有效）
         * @param seed 确定性种子；null 或非整数落 Degraded 拒入，非有限落 InsufficientData
         * @param foldCount 折角条数；必须 ≥ [MIN_FOLDS]，> [MAX_CORNER_FOLDS] 截到上限
         * @param maxStains 污渍（霉斑 + 水渍环）条数上限；< [MIN_STAINS] 拒入，> [MAX_STAINS] 截到上限
         * @param yellowingStrength 书口黄化强度；合法区间 [MIN_YELLOW, MAX_YELLOW]，越界夹回端点
         * @param textRect 版心可读区矩形；`null` 按页短边 [TEXT_INSET_RATIO] 默认内边距推算
         */
        fun assemble(
            pageWidth: Double,
            pageHeight: Double,
            pageIndex: Int,
            seed: Number?,
            foldCount: Int,
            maxStains: Int,
            yellowingStrength: Double,
            textRect: TextRect? = null,
        ): PaperAgingMarkOutcome {
            val rejected = validate(pageWidth, pageHeight, yellowingStrength, seed, foldCount, maxStains)
            if (rejected != null) return rejected

            val seedLong = normalizeSeed(seed!!)
            val effectiveFolds = foldCount.coerceIn(MIN_FOLDS, MAX_CORNER_FOLDS)
            val effectiveStains = maxStains.coerceIn(MIN_STAINS, MAX_STAINS)
            val effectiveYellow = yellowingStrength.coerceIn(MIN_YELLOW, MAX_YELLOW)
            val mirrored = pageIndex % 2 != 0
            val rect = textRect ?: defaultTextRect(pageWidth, pageHeight)

            val recoveryNotes = mutableListOf<String>()
            if (effectiveFolds != foldCount) recoveryNotes.add("折角数 $foldCount 超上限，已截到 $MAX_CORNER_FOLDS")
            if (effectiveStains != maxStains) recoveryNotes.add("污渍上限 $maxStains 超上限，已截到 $MAX_STAINS")
            if (effectiveYellow != yellowingStrength) {
                recoveryNotes.add("黄化强度 $yellowingStrength 越界，已夹回 [$MIN_YELLOW, $MAX_YELLOW]")
            }

            val builder = TraceBuilder(pageWidth, pageHeight, seedLong, mirrored, rect, effectiveYellow)
            // 叠加顺序固定：先污渍（泛黄 → 霉斑 → 水渍环），后折痕（对折线 → 四角折角）。
            builder.addYellowBands()
            builder.addMoldsAndRings(effectiveStains)
            builder.addCentralFold()
            builder.addCornerFolds(effectiveFolds)

            val field = AgingField(
                pageWidth = pageWidth, pageHeight = pageHeight, pageIndex = pageIndex,
                seed = seedLong, mirrored = mirrored, textRect = rect,
                yellowingStrength = effectiveYellow, effectiveStainCap = effectiveStains,
                marks = builder.marks,
            )

            return when {
                builder.avoided.isNotEmpty() -> PaperAgingMarkOutcome.Restricted(
                    marks = builder.marks, avoided = builder.avoided,
                    reason = "候选痕迹侵入版心，已按外移 / 衰减 / 舍弃收口，共 ${builder.avoided.size} 条避让记录",
                )
                recoveryNotes.isNotEmpty() -> PaperAgingMarkOutcome.Degraded(
                    marks = builder.marks, reason = recoveryNotes.joinToString("；"),
                )
                else -> PaperAgingMarkOutcome.Aged(marks = builder.marks, field = field)
            }
        }

        /** 入口校验：返回非空即对应边界态；null 表示全部闸口通过。 */
        private fun validate(
            pageWidth: Double, pageHeight: Double, yellowingStrength: Double,
            seed: Number?, foldCount: Int, maxStains: Int,
        ): PaperAgingMarkOutcome? {
            // ① 非有限值会沿几何推算 / 哈希链污染整份痕迹场，入口即拒。
            if (!pageWidth.isFinite() || !pageHeight.isFinite() || !yellowingStrength.isFinite()) {
                return PaperAgingMarkOutcome.InsufficientData(
                    "页面尺寸或黄化强度含非有限值（NaN / ±Infinity），无法计算痕迹分布",
                )
            }
            // ② 种子：缺失不猜默认值；非整数无法派生长整型确定性序列，拒入。
            if (seed == null) {
                return PaperAgingMarkOutcome.Degraded(
                    marks = emptyList(), reason = "种子缺失：确定性旧化痕迹必须显式给定整数种子",
                )
            }
            val seedDbl = seed.toDouble()
            if (!seedDbl.isFinite()) {
                return PaperAgingMarkOutcome.InsufficientData("种子含非有限值（NaN / ±Infinity），无法派生哈希序列")
            }
            if (seedDbl % 1.0 != 0.0) {
                return PaperAgingMarkOutcome.Degraded(
                    marks = emptyList(), reason = "种子非整数：$seedDbl，只接受整数值作为确定性种子",
                )
            }
            // ③ 页面尺寸 ≤ 0：坐标域不存在，拒入而不是按 1 兜底。
            if (pageWidth <= MIN_PAGE_DIM || pageHeight <= MIN_PAGE_DIM) {
                return PaperAgingMarkOutcome.Degraded(
                    marks = emptyList(), reason = "页面尺寸为非正值：宽 $pageWidth 高 $pageHeight，宽 / 高必须 > $MIN_PAGE_DIM",
                )
            }
            // ④ 折痕数 ≤ 0：没有折角可排，拒入而不是按 1 兜底。
            if (foldCount < MIN_FOLDS) {
                return PaperAgingMarkOutcome.Degraded(
                    marks = emptyList(), reason = "折角数为非正值：$foldCount，折角数必须 ≥ $MIN_FOLDS",
                )
            }
            // ⑤ 污渍上限为负：条数无下限可映射，拒入；超上限在装配段夹回端点。
            if (maxStains < MIN_STAINS) {
                return PaperAgingMarkOutcome.Degraded(
                    marks = emptyList(), reason = "污渍上限为负值：$maxStains，须 ≥ $MIN_STAINS",
                )
            }
            // ⑥ 黄化强度为负无映射口径，拒入；超上限在装配段夹回端点。
            if (yellowingStrength < MIN_YELLOW) {
                return PaperAgingMarkOutcome.Degraded(
                    marks = emptyList(), reason = "黄化强度为负值：$yellowingStrength，须 ≥ $MIN_YELLOW",
                )
            }
            return null
        }

        /** 种子归一为 Long：整数校验已在 [validate] 收口，此处只做窄化。 */
        private fun normalizeSeed(seed: Number): Long = seed.toDouble().toLong()

        /** 默认版心矩形：四周按短边 [TEXT_INSET_RATIO] 内收，未显式传矩形时的可读区。 */
        private fun defaultTextRect(width: Double, height: Double): TextRect {
            val inset = min(width, height) * TEXT_INSET_RATIO
            return TextRect(
                x = inset, y = inset,
                width = (width - inset * 2.0).coerceAtLeast(0.0),
                height = (height - inset * 2.0).coerceAtLeast(0.0),
            )
        }

        /** 点是否落在版心矩形内（含边界）；痕迹侵入此区即走避让收口。 */
        private fun insideRect(p: MarkPoint, rect: TextRect): Boolean =
            p.x >= rect.x && p.x <= rect.x + rect.width &&
                p.y >= rect.y && p.y <= rect.y + rect.height

        /**
         * 痕迹装配器：收集污渍与折痕，维护避让记录；纯函数，可变列表仅在单次装配内使用，
         * 出参全部转只读列表。
         */
        private class TraceBuilder(
            val width: Double, val height: Double, val seed: Long,
            val mirrored: Boolean, val rect: TextRect, val yellow: Double,
        ) {
            val marks: MutableList<AgingMark> = mutableListOf()
            val avoided: MutableList<AvoidedMark> = mutableListOf()

            /** 短边：泛黄宽度、斑径、折角内收都按短边比例推算。 */
            private val shortSide: Double = min(width, height)

            /** 坐标横向镜像：奇页左右翻转；对折线位于中轴，镜像后坐标对称。 */
            private fun mirrorX(x: Double): Double = if (mirrored) width - x else x

            /** 点镜像后回推；纵向坐标不变。 */
            private fun point(x: Double, y: Double): MarkPoint = MarkPoint(x = mirrorX(x), y = y)

            /** 四向泛黄带：贴边峰值 = 黄化强度，晕宽按短边比例。 */
            fun addYellowBands() {
                val bandWidth = shortSide * YELLOW_BAND_RATIO
                val peak = yellow.coerceIn(MIN_YELLOW, MAX_YELLOW)
                Edge.entries.forEach { edge ->
                    marks.add(AgingMark.YellowMark(YellowBand(edge = edge, bandWidth = bandWidth, peakIntensity = peak)))
                }
            }

            /** 污渍分配：一半霉斑一半水渍环，环数向下取整；总数不超污渍上限。 */
            fun addMoldsAndRings(stainCap: Int) {
                val ringCount = (stainCap * RING_SHARE).toInt().coerceIn(MIN_STAINS, stainCap)
                val moldCount = stainCap - ringCount
                repeat(moldCount) { index -> addMold(index) }
                repeat(ringCount) { index -> addRing(index) }
            }

            /** 霉斑：哈希落位整页；侵入版心先外移，外移不掉再衰减，都不行则舍弃。 */
            private fun addMold(index: Int) {
                val candidate = hashPoint(index, MOLD_SALT)
                val radius = shortSide * (MOLD_RADIUS_MIN_RATIO +
                    hash01(index, MOLD_SALT, 1) * (MOLD_RADIUS_MAX_RATIO - MOLD_RADIUS_MIN_RATIO))
                val rawIntensity = MOLD_INTENSITY_MIN +
                    hash01(index, MOLD_SALT, 2) * (MOLD_INTENSITY_MAX - MOLD_INTENSITY_MIN)

                if (!insideRect(candidate, rect)) {
                    marks.add(AgingMark.MoldMark(MoldSpot(center = candidate, radius = radius, intensity = rawIntensity)))
                    return
                }
                val displaced = nearestMarginPoint(candidate)
                if (!insideRect(displaced, rect)) {
                    avoided.add(AvoidedMark("霉斑", candidate, AvoidAction.DISPLACED,
                        rawIntensity, rawIntensity, "霉斑圆心侵入版心，已外移到最近页边带"))
                    marks.add(AgingMark.MoldMark(MoldSpot(center = displaced, radius = radius, intensity = rawIntensity)))
                    return
                }
                if (rawIntensity > AVOID_ATTENUATION) {
                    avoided.add(AvoidedMark("霉斑", candidate, AvoidAction.ATTENUATED,
                        rawIntensity, AVOID_ATTENUATION, "霉斑无法外离版心，强度衰减到阈值以下"))
                    marks.add(AgingMark.MoldMark(MoldSpot(center = candidate, radius = radius, intensity = AVOID_ATTENUATION)))
                    return
                }
                avoided.add(AvoidedMark("霉斑", candidate, AvoidAction.DROPPED,
                    rawIntensity, 0.0, "霉斑侵入版心且衰减后仍不可用，舍弃该候选"))
            }

            /** 水渍环：环心同霉斑避让口径；同心弧带外缘深、环心浅。 */
            private fun addRing(index: Int) {
                val candidate = hashPoint(index, RING_SALT)
                var center = candidate
                var rim = RING_RIM_INTENSITY
                var action: AvoidAction? = null
                if (insideRect(candidate, rect)) {
                    val displaced = nearestMarginPoint(candidate)
                    if (!insideRect(displaced, rect)) {
                        center = displaced; action = AvoidAction.DISPLACED
                    } else {
                        rim = AVOID_ATTENUATION; action = AvoidAction.ATTENUATED
                    }
                }
                val innerRadius = shortSide * RING_BAND_RATIO
                val outerRadius = innerRadius + shortSide * RING_BAND_RATIO
                if (action != null) {
                    avoided.add(AvoidedMark("水渍环", candidate, action, RING_RIM_INTENSITY, rim,
                        "水渍环心侵入版心，按外移 / 衰减收口"))
                }
                marks.add(AgingMark.RingMark(WaterRing(
                    center = center, innerRadius = innerRadius, outerRadius = outerRadius,
                    centerIntensity = RING_CENTER_INTENSITY, rimIntensity = rim,
                )))
            }

            /** 对折线：沿页宽中轴贯通上下，细暗带；镜像不改变中轴位置。 */
            fun addCentralFold() {
                val midX = width / 2.0
                val line = FoldLine(
                    corner = null, start = point(midX, 0.0), end = point(midX, height),
                    width = shortSide * FOLD_WIDTH_RATIO, intensity = CENTRAL_FOLD_INTENSITY,
                )
                marks.add(AgingMark.FoldLineMark(line))
            }

            /** 四角折角：按取定条数从固定角序取；镜像时左右角互换。 */
            fun addCornerFolds(foldCount: Int) {
                val remapped = Corner.entries.toList().map { mirrorCorner(it) }
                repeat(foldCount.coerceIn(MIN_FOLDS, MAX_CORNER_FOLDS)) { index ->
                    marks.add(AgingMark.CornerMark(buildCorner(remapped[index])))
                }
            }

            /** 单角折角：顶点内收一段，两条腿贴相邻页边；强度基准加哈希微扰。 */
            private fun buildCorner(corner: Corner): CornerFold {
                val inset = shortSide * FOLD_INSET_RATIO
                val legWidth = shortSide * FOLD_WIDTH_RATIO
                val (apex, legA, legB) = when (corner) {
                    Corner.TOP_LEFT -> Quad(point(inset, inset),
                        FoldLine(corner, point(0.0, 0.0), point(inset, 0.0), legWidth, CORNER_FOLD_INTENSITY),
                        FoldLine(corner, point(0.0, 0.0), point(0.0, inset), legWidth, CORNER_FOLD_INTENSITY))
                    Corner.TOP_RIGHT -> Quad(point(width - inset, inset),
                        FoldLine(corner, point(width, 0.0), point(width - inset, 0.0), legWidth, CORNER_FOLD_INTENSITY),
                        FoldLine(corner, point(width, 0.0), point(width, inset), legWidth, CORNER_FOLD_INTENSITY))
                    Corner.BOTTOM_LEFT -> Quad(point(inset, height - inset),
                        FoldLine(corner, point(0.0, height), point(inset, height), legWidth, CORNER_FOLD_INTENSITY),
                        FoldLine(corner, point(0.0, height), point(0.0, height - inset), legWidth, CORNER_FOLD_INTENSITY))
                    Corner.BOTTOM_RIGHT -> Quad(point(width - inset, height - inset),
                        FoldLine(corner, point(width, height), point(width - inset, height), legWidth, CORNER_FOLD_INTENSITY),
                        FoldLine(corner, point(width, height), point(width, height - inset), legWidth, CORNER_FOLD_INTENSITY))
                }
                val jitter = hash01(corner.ordinal, FOLD_SALT, 0) * 0.06
                return CornerFold(corner = corner, apex = apex, legA = legA, legB = legB,
                    intensity = (CORNER_FOLD_INTENSITY + jitter).coerceIn(MIN_YELLOW, MAX_YELLOW))
            }

            /** 镜像角位：奇页左右互换，上下不变。 */
            private fun mirrorCorner(corner: Corner): Corner = when (corner) {
                Corner.TOP_LEFT -> if (mirrored) Corner.TOP_RIGHT else Corner.TOP_LEFT
                Corner.TOP_RIGHT -> if (mirrored) Corner.TOP_LEFT else Corner.TOP_RIGHT
                Corner.BOTTOM_LEFT -> if (mirrored) Corner.BOTTOM_RIGHT else Corner.BOTTOM_LEFT
                Corner.BOTTOM_RIGHT -> if (mirrored) Corner.BOTTOM_LEFT else Corner.BOTTOM_RIGHT
            }

            /** 最近页边落点：候选相对版心偏哪一侧就推到哪一侧的页边带；推回点仍可能落在版心内，由调用方再收口。 */
            private fun nearestMarginPoint(p: MarkPoint): MarkPoint {
                val leftGap = abs(p.x - rect.x)
                val rightGap = abs(p.x - (rect.x + rect.width))
                val topGap = abs(p.y - rect.y)
                val bottomGap = abs(p.y - (rect.y + rect.height))
                val minGap = min(min(leftGap, rightGap), min(topGap, bottomGap))
                return when (minGap) {
                    leftGap -> point(rect.x * 0.5, p.y)
                    rightGap -> point(rect.x + rect.width + (width - rect.x - rect.width) * 0.5, p.y)
                    topGap -> point(p.x, rect.y * 0.5)
                    else -> point(p.x, rect.y + rect.height + (height - rect.y - rect.height) * 0.5)
                }
            }

            /** 哈希落位：x / y 各取一路雪崩哈希折算 [0,1) 后乘页面尺寸。 */
            private fun hashPoint(index: Int, salt: Long): MarkPoint {
                val hx = hash01(index, salt, 0)
                val hy = hash01(index, salt, 1)
                return point(hx * width, hy * height)
            }

            /** 整数雪崩确定性哈希：取正 31 位折算 [0,1)；不读平台随机源，同序号同种子逐位相同。 */
            private fun hash01(index: Int, salt: Long, slot: Int): Double {
                var h: Long = seed xor salt
                h = h xor (index.toLong() * MUL_X)
                h = h xor (slot.toLong() * MUL_X)
                h = h xor (h ushr 33)
                h *= MIX_ROUND
                h = h xor (h ushr 33)
                return (h and HASH_MASK).toDouble() / (HASH_MASK.toDouble() + 1.0)
            }

            /** 折角几何三元组：顶点 / 腿 A / 腿 B，局部装配用。 */
            private data class Quad(
                val apex: MarkPoint,
                val legA: FoldLine,
                val legB: FoldLine,
            )
        }
    }
}

/**
 * 旧化痕迹分布纯函数门面（归功能侧）：规则全部收口在
 * [PaperAgingMarkContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [PaperAgingMarkContract.PaperAgingMarkOutcome]，不裸写嵌套类型。
 */
object PaperAgingMark : PaperAgingMarkContract {

    /** 痕迹分布门面：委托 [PaperAgingMarkContract.Contract.assemble]，纯函数无附加状态。 */
    fun assemble(
        pageWidth: Double, pageHeight: Double, pageIndex: Int, seed: Number?,
        foldCount: Int, maxStains: Int, yellowingStrength: Double,
        textRect: PaperAgingMarkContract.TextRect? = null,
    ): PaperAgingMarkContract.PaperAgingMarkOutcome =
        PaperAgingMarkContract.Contract.assemble(
            pageWidth, pageHeight, pageIndex, seed, foldCount, maxStains,
            yellowingStrength, textRect,
        )
}
