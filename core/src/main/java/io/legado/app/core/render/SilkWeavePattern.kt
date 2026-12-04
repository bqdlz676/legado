package io.legado.app.core.render

import kotlin.math.roundToInt
import io.legado.app.core.render.SilkWeavePatternContract.FloatingTable
import io.legado.app.core.render.SilkWeavePatternContract.WeaveCell
import io.legado.app.core.render.SilkWeavePatternContract.WeaveKind
import io.legado.app.core.render.SilkWeavePatternContract.WeaveMatrix

/**
 * 绢帛经纬交叠周期织纹确定性生成契约（功能侧冻结项，规则收口在 core，纯 JVM 只出数值场）。
 *
 * 本件只求解「严格周期的编织结构」：按平纹 / 斜纹 / 绫纹三种织法把经纬线交点浮沉排成周期
 * 矩阵，交点按浮沉表定基点明暗（浮起偏亮、沉下偏暗），经线粗细不均用确定性哈希逐经施加且
 * 不破周期；输出周期格矩阵与周期尺寸，供上层按取模铺贴。不叠噪、不出纤维走向、不做图层合成、
 * 不读平台随机源（哈希自行实现，禁用 `kotlin.random` 全局态）。
 *
 * 〔与 W120 纸面噪声分工·冻结〕[PaperNoiseTextureContract]（W120）出随机 fbm 噪声场：
 * 纤维走向、颗粒密度都是统计起伏，不构成严格周期；本件出结构织纹，每格浮沉由可复算编织规则
 * 决定、跨周期边缘逐位对齐。叠加顺序与相乘权重由接线层按 W96 合成序安排，本件不替上层决定。
 *
 * 〔与 W72 卷轴装裱分工·冻结〕[ScrollMountLayout]（W72）管天头地脚、隔水、包首拖尾、
 * 版心居中度与轴杆几何；本件不算落格版式、不管装裱，只出可铺贴的周期织纹数值矩阵。Canvas
 * 上屏、位图缓存、瓦片上传归视觉层另单，core 零 `android.*` / `io.legado.app.ui.*` import
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔确定性·冻结〕同种子、同织法、同密度、同浮沉表无论调用多少次，矩阵逐项逐位相等；不读时钟、
 * 不持可变池。粗细哈希以周期内经向序号为键，跨周期同序号经线共享系数，接缝粗细连续不破周期。
 *
 * 〔边界口径·冻结〕密度 / 不均度 / 种子含 NaN / ±Infinity 落
 * [SilkWeaveOutcome.InsufficientData]；经密或纬密 ≤ 0、织法未知且浮沉表缺失、浮沉表非法、
 * 种子缺失或非整数、周期超上限落 [SilkWeaveOutcome.Degraded]（拒入占位，reason 可回源）；
 * 不均度越界有界收口后仍出装纹。禁 null 兜底、禁裸抛、禁就近猜默认织法。
 */
interface SilkWeavePatternContract {

    /**
     * 织法三档：平纹一经一纬交替浮沉；斜纹浮沉沿步进斜移成斜向纹路；绫纹在斜纹底上加花
     * 循环，花位翻转底纹浮沉。三档规则集中在 [Contract] 一处分支，函数体不散落织法常量。
     */
    enum class WeaveKind {
        /** 平纹：一经一纬交替浮沉，相邻经纬交点明暗交错，结构最平实。 */
        PLAIN,

        /** 斜纹：浮沉沿步进逐行斜移，表面成斜向纹路，手感比平纹顺滑。 */
        TWILL,

        /** 绫纹：斜纹底上加花循环，花位翻转底纹浮沉，形成重复纹样。 */
        LAMPAS,
    }

    /**
     * 显式浮沉表（纯数据，不绑定平台坐标类型）；行向为纬、列向为经。
     *
     * @param rows 行优先布尔矩阵；`true` 表示该交点经线浮起（偏亮），`false` 表示沉下（偏暗）；
     *             行列在 [Contract.build] 内按周期取模取用，表本身只描述最小浮沉循环
     */
    data class FloatingTable(val rows: List<List<Boolean>>)

    /**
     * 周期尺寸（不可变纯数据；单位为「根」，一个周期内经线 / 纬线根数）。
     *
     * @param warpThreads 一个周期内的经线根数（列数）
     * @param weftThreads 一个周期内的纬线根数（行数）
     */
    data class PeriodSize(val warpThreads: Int, val weftThreads: Int)

    /**
     * 单交点格（周期矩阵内一格；不可变，上层只读不回写）。
     *
     * @param warpIndex 周期内经向序号，0 .. periodWarp-1
     * @param weftIndex 周期内纬向序号，0 .. periodWeft-1
     * @param up 浮沉态：`true` 经线浮起偏亮，`false` 经线沉下偏暗
     * @param brightness 基点明暗值，闭区间 [0,1]；浮起 / 沉下基点经线粗细系数调制后夹回
     * @param thickness 该交点所在经线的粗细系数，闭区间 [1-不均度, 1+不均度]；不均度为 0 时恒 1
     */
    data class WeaveCell(
        val warpIndex: Int,
        val weftIndex: Int,
        val up: Boolean,
        val brightness: Double,
        val thickness: Double,
    )

    /**
     * 一个周期的织纹矩阵（不可变；行优先排列，样例总数 = periodWarp × periodWeft）。
     *
     * @param periodWarp 周期经线根数（列数）
     * @param periodWeft 周期纬线根数（行数）
     * @param cells 行优先格列表，长度恒等于 periodWarp * periodWeft；拒入占位态下为空列表
     */
    data class WeaveMatrix(
        val periodWarp: Int,
        val periodWeft: Int,
        val cells: List<WeaveCell>,
    )

    /** 织纹生成封闭结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface SilkWeaveOutcome {

        /**
         * 织纹生成成功：无经线粗细不均（不均度为 0），矩阵为纯周期浮沉结构。
         *
         * @param matrix 周期格矩阵
         * @param period 周期尺寸（经 / 纬根数），与 [WeaveMatrix] 两维一致
         */
        data class Woven(
            val matrix: WeaveMatrix,
            val period: PeriodSize,
        ) : SilkWeaveOutcome

        /**
         * 织纹叠加经线粗细不均成功：逐经粗细系数由确定性哈希给出，跨周期同序号经线系数一致。
         *
         * @param matrix 周期格矩阵（含粗细调制后的明暗）
         * @param variance 经线粗细系数的总体方差（平方偏差口径）；不均度为 0 时本态不出现
         * @param reason 不均度来源与收口说明，供视觉层回源核对，不夹带绘制指令
         */
        data class Uneven(
            val matrix: WeaveMatrix,
            val variance: Double,
            val reason: String,
        ) : SilkWeaveOutcome

        /**
         * 降级 / 拒入出口：两种成因都带 reason，不静默兜底。
         * - 规格外拒入：经密 / 纬密 ≤ 0、织法未知且浮沉表缺失、浮沉表非法、种子缺失 / 非整数、
         *   周期尺寸超上限，[matrix] 为空壳占位（cells 为空），上层不得取用占位数值；
         * - 有界收口：不均度超上限夹回端点，矩阵可用，[matrix] 为收口后结果。
         */
        data class Degraded(
            val matrix: WeaveMatrix,
            val reason: String,
        ) : SilkWeaveOutcome

        /**
         * 数据不足：密度 / 不均度 / 种子含 NaN / ±Infinity 等非有限值，无法参与周期与哈希
         * 计算；[reason] 说明缺哪一项，上层补有限值后重算。
         */
        data class InsufficientData(val reason: String) : SilkWeaveOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 合法经密 / 纬密下界：密度必须 > 0；0 与负值取模周期不存在，拒入而不是按 1 兜底。 */
        const val MIN_DENSITY: Double = 0.0
        /** 默认经密：每单位长度 8 根经线，中等细度，调用方可在合法范围内另给。 */
        const val DEFAULT_WARP_DENSITY: Double = 8.0
        /** 默认纬密：每单位长度 8 根纬线，与经密同档。 */
        const val DEFAULT_WEFT_DENSITY: Double = 8.0
        /** 周期物理单位长度：周期内经线根数 = 经密 × 本单位长度；密度越高单周期内线数越多、纹理越细。 */
        const val PERIOD_UNIT_LENGTH: Double = 1.0
        /** 单轴周期根数上限：超出拒入，防止高密一次灌爆帧预算（渲染预算归 W54 另单）。 */
        const val MAX_PERIOD_THREADS: Int = 64
        /** 周期总格数上限：经纬根数乘积超此值同样拒入，限制矩阵内存与铺贴采样成本。 */
        const val MAX_PERIOD_CELLS: Int = 1024
        /** 浮起基点明暗：经线浮于纬线上方，受光面偏亮；闭区间 [0,1]。 */
        const val BASE_UP_BRIGHTNESS: Double = 0.72
        /** 沉下基点明暗：经线压在纬线下方，背光面偏暗；闭区间 [0,1]。 */
        const val BASE_DOWN_BRIGHTNESS: Double = 0.34
        /** 不均度合法下界：0 表示不叠加经线粗细不均。 */
        const val MIN_UNEVENNESS: Double = 0.0
        /** 不均度合法上界：只允许轻微粗细起伏，超过此值夹回；过大则织纹发花失去织物感。 */
        const val MAX_UNEVENNESS: Double = 0.15
        /** 默认不均度：纯织纹结构，经线等粗。 */
        const val DEFAULT_UNEVENNESS: Double = 0.0
        /** 斜纹循环根数：浮沉在 3 根一组内排布，循环外按步进斜移。 */
        const val TWILL_REPEAT: Int = 3
        /** 斜纹循环内浮起根数：2 浮 1 沉（2/1 斜纹），斜向纹路最清晰。 */
        const val TWILL_UP: Int = 2
        /** 斜纹步进：每行浮沉相对上一行横移 1 根，决定斜纹坡度。 */
        const val TWILL_STEP: Int = 1
        /** 绫纹花循环边长：花位在 4×4 花回内排布，循环外重复铺贴。 */
        const val LAMPAS_FLOWER_CYCLE: Int = 4
        /** 经线哈希种子盐：与纬向 / 花位哈希错开模位，避免粗细系数与浮沉同模重合。 */
        private const val THREAD_SALT: Long = 0x5EA177ADEL
        /** 哈希混合乘数（经线序号）：整数雪崩常量，只要求序列确定，不要求密码学强度。 */
        private const val MUL_X: Long = -0x61C8864680B583EBL
        /** 哈希二次混合乘数：整数雪崩收尾常量。 */
        private const val MIX_ROUND: Long = 0xFF51AFD7ED55CCDL
        /** 格点哈希掩码：取正 31 位折算到 [0,1)。 */
        private const val HASH_MASK: Long = 0x7FFFFFFFL

        /**
         * 绫纹花位母题（4×4，与 [LAMPAS_FLOWER_CYCLE] 一致）：`true` 为花位，花位上翻转
         * 斜纹底纹浮沉；母题沿周期双向重复，形成连续花循环。形状取四向对称的环纹。
         */
        private val FLOWER_MOTIF: List<List<Boolean>> = listOf(
            listOf(false, true, true, false),
            listOf(true, false, false, true),
            listOf(true, false, false, true),
            listOf(false, true, true, false),
        )

        /**
         * 织纹主入口：按织法或显式浮沉表生成一个周期的经纬交点矩阵。
         *
         * 校验顺序：非有限值闸 → 种子闸 → 密度闸 → 织法 / 浮沉表闸 → 浮沉表合法性闸 →
         * 不均度闸 → 周期尺寸闸；合法输入按密度推算周期根数并装配矩阵。
         *
         * @param kind 织法档位；`null` 表示改用显式 [table]，二者同时缺失落 Degraded 拒入
         * @param table 显式浮沉表；`null` 表示按 [kind] 内置规则排浮沉，行列按周期取模取用
         * @param warpDensity 经密（每单位长度经线根数），必须 > 0
         * @param weftDensity 纬密（每单位长度纬线根数），必须 > 0
         * @param seed 确定性种子；null 或非整数落 Degraded 拒入，非有限落 InsufficientData
         * @param unevenness 经线粗细不均度，合法区间 [MIN_UNEVENNESS, MAX_UNEVENNESS]，
         *                   越界夹回端点；> 0 时结果落 [SilkWeaveOutcome.Uneven]
         */
        fun build(
            kind: WeaveKind?,
            table: FloatingTable?,
            warpDensity: Double,
            weftDensity: Double,
            seed: Number?,
            unevenness: Double = DEFAULT_UNEVENNESS,
        ): SilkWeaveOutcome {
            val rejected = validate(kind, table, warpDensity, weftDensity, seed, unevenness)
            if (rejected != null) return rejected

            val seedLong = normalizeSeed(seed!!)
            val effectiveUnevenness = unevenness.coerceIn(MIN_UNEVENNESS, MAX_UNEVENNESS)
            val periodWarp = (warpDensity * PERIOD_UNIT_LENGTH).roundToInt().coerceAtLeast(1)
            val periodWeft = (weftDensity * PERIOD_UNIT_LENGTH).roundToInt().coerceAtLeast(1)

            // 周期尺寸闸：单轴超上限或总格数超上限拒入；不取密折细周期兜底。
            if (periodWarp > MAX_PERIOD_THREADS || periodWeft > MAX_PERIOD_THREADS ||
                periodWarp * periodWeft > MAX_PERIOD_CELLS
            ) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "周期尺寸超上限：经 $periodWarp 根 × 纬 $periodWeft 根" +
                        "（单轴 ≤ $MAX_PERIOD_THREADS，总格 ≤ $MAX_PERIOD_CELLS）；" +
                        "须上层降低经纬密度",
                )
            }

            val factors = threadFactors(periodWarp, seedLong, effectiveUnevenness)
            val cells = buildCells(kind, table, periodWarp, periodWeft, factors, effectiveUnevenness)
            val matrix = WeaveMatrix(periodWarp = periodWarp, periodWeft = periodWeft, cells = cells)

            return if (effectiveUnevenness <= MIN_UNEVENNESS) {
                SilkWeaveOutcome.Woven(
                    matrix = matrix,
                    period = PeriodSize(warpThreads = periodWarp, weftThreads = periodWeft),
                )
            } else {
                val variance = factorsVariance(factors)
                val note = if (effectiveUnevenness != unevenness) {
                    "不均度 $unevenness 越界，已夹回 [$MIN_UNEVENNESS, $MAX_UNEVENNESS]；"
                } else {
                    ""
                }
                SilkWeaveOutcome.Uneven(
                    matrix = matrix,
                    variance = variance,
                    reason = "${note}经线粗细不均按确定性哈希逐经施加，粗细系数方差 $variance；" +
                        "跨周期同序号经线系数一致，周期不破",
                )
            }
        }

        /** 周期取模取格：经 / 纬序号先绕回周期内再查矩阵，负序号同样处理，保证边缘对齐。 */
        fun cellAt(matrix: WeaveMatrix, warp: Int, weft: Int): WeaveCell {
            val w = wrapPeriod(warp, matrix.periodWarp)
            val e = wrapPeriod(weft, matrix.periodWeft)
            return matrix.cells[e * matrix.periodWarp + w]
        }

        /** 入口校验：返回非空即对应边界态；null 表示全部闸口通过。 */
        private fun validate(
            kind: WeaveKind?,
            table: FloatingTable?,
            warpDensity: Double,
            weftDensity: Double,
            seed: Number?,
            unevenness: Double,
        ): SilkWeaveOutcome? {
            // ① 非有限值会沿周期推算 / 哈希链污染整份矩阵，入口即拒。
            if (!warpDensity.isFinite() || !weftDensity.isFinite() || !unevenness.isFinite()) {
                return SilkWeaveOutcome.InsufficientData(
                    "密度或不均度含非有限值（NaN / ±Infinity），无法计算织纹周期",
                )
            }
            // ② 种子：缺失不猜默认值；非整数无法派生长整型确定性序列，拒入。
            if (seed == null) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "种子缺失：确定性织纹必须显式给定整数种子",
                )
            }
            val seedDbl = seed.toDouble()
            if (!seedDbl.isFinite()) {
                return SilkWeaveOutcome.InsufficientData("种子含非有限值（NaN / ±Infinity），无法派生哈希序列")
            }
            if (seedDbl % 1.0 != 0.0) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "种子非整数：$seedDbl，只接受整数值作为确定性种子",
                )
            }
            // ③ 经密 / 纬密 ≤ 0：线数无从排起，拒入而不是按 1 根兜底。
            if (warpDensity <= MIN_DENSITY) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "经密为非正值：$warpDensity，经密必须 > $MIN_DENSITY",
                )
            }
            if (weftDensity <= MIN_DENSITY) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "纬密为非正值：$weftDensity，纬密必须 > $MIN_DENSITY",
                )
            }
            // ④ 织法与浮沉表同时缺失：无规则可排浮沉，不猜默认织法。
            if (kind == null && table == null) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "织法未知且浮沉表缺失：须显式传入 WeaveKind 之一或 FloatingTable",
                )
            }
            // ⑤ 浮沉表合法性：空表、空行、行列不齐都无法构成循环，显式分支拒入。
            if (table != null) {
                if (table.rows.isEmpty() || table.rows.any { it.isEmpty() }) {
                    return SilkWeaveOutcome.Degraded(
                        matrix = placeholderMatrix(),
                        reason = "浮沉表缺失或为空：行 / 列不得为空",
                    )
                }
                val width = table.rows.first().size
                if (table.rows.any { it.size != width }) {
                    return SilkWeaveOutcome.Degraded(
                        matrix = placeholderMatrix(),
                        reason = "浮沉表行列不齐：各行宽度须一致，首行 $width 列",
                    )
                }
            }
            // ⑥ 不均度为负无粗细系数可映射，拒入；超上限在装配段夹回端点。
            if (unevenness < MIN_UNEVENNESS) {
                return SilkWeaveOutcome.Degraded(
                    matrix = placeholderMatrix(),
                    reason = "不均度为负值：$unevenness，须 ≥ $MIN_UNEVENNESS",
                )
            }
            return null
        }

        /** 拒入占位矩阵：两维归零、格列表为空；KDoc 已声明上层不得消费占位数值。 */
        private fun placeholderMatrix(): WeaveMatrix =
            WeaveMatrix(periodWarp = 0, periodWeft = 0, cells = emptyList())

        /** 种子归一为 Long：整数校验已在 [validate] 收口，此处只做窄化。 */
        private fun normalizeSeed(seed: Number): Long = seed.toDouble().toLong()

        /** 周期矩阵装配：逐经查浮沉规则，按基点明暗与粗细系数出格；明暗夹回 [0,1]。 */
        private fun buildCells(
            kind: WeaveKind?,
            table: FloatingTable?,
            periodWarp: Int,
            periodWeft: Int,
            factors: List<Double>,
            unevenness: Double,
        ): List<WeaveCell> = List(periodWarp * periodWeft) { i ->
            val w = i % periodWarp
            val e = i / periodWarp
            val up = isUp(kind, table, w, e)
            val factor = factors[w]
            val base = if (up) BASE_UP_BRIGHTNESS else BASE_DOWN_BRIGHTNESS
            val brightness = (base * factor).coerceIn(0.0, 1.0)
            WeaveCell(
                warpIndex = w,
                weftIndex = e,
                up = up,
                brightness = brightness,
                thickness = if (unevenness <= MIN_UNEVENNESS) 1.0 else factor,
            )
        }

        /**
         * 交点浮沉判定：显式表优先；否则按织法内置规则。平纹 (w+e) 偶浮奇沉；斜纹
         * (w−e×步进) 对循环取模落浮起根数内为浮，成主对角线斜纹；绫纹花位命中处翻转底纹。
         */
        private fun isUp(
            kind: WeaveKind?,
            table: FloatingTable?,
            w: Int,
            e: Int,
        ): Boolean {
            if (table != null) {
                val row = table.rows[e % table.rows.size]
                return row[w % row.size]
            }
            return when (kind!!) {
                WeaveKind.PLAIN -> (w + e) % 2 == 0
                WeaveKind.TWILL ->
                    wrapPeriod(w - e * TWILL_STEP, TWILL_REPEAT) < TWILL_UP
                WeaveKind.LAMPAS -> {
                    val baseUp = wrapPeriod(w - e * TWILL_STEP, TWILL_REPEAT) < TWILL_UP
                    val flower = FLOWER_MOTIF[e % LAMPAS_FLOWER_CYCLE][w % LAMPAS_FLOWER_CYCLE]
                    if (flower) !baseUp else baseUp
                }
            }
        }

        /** 逐经粗细系数：以周期内经序号为键做确定性哈希映射到 [1-u, 1+u]；跨周期同序号共享系数。 */
        private fun threadFactors(periodWarp: Int, seed: Long, unevenness: Double): List<Double> =
            List(periodWarp) { w ->
                if (unevenness <= MIN_UNEVENNESS) {
                    1.0
                } else {
                    val h = hash01(w, seed)
                    1.0 + (h * 2.0 - 1.0) * unevenness
                }
            }

        /** 粗细系数总体方差：相对均值的平方偏差均值；全部等粗时方差为 0。 */
        private fun factorsVariance(factors: List<Double>): Double {
            val mean = factors.average()
            return factors.map { factor -> (factor - mean).let { d -> d * d } }.average()
        }

        /** 格点坐标按周期取模：正负数都绕回 [0, period-1]，供铺贴边缘对齐。 */
        private fun wrapPeriod(v: Int, period: Int): Int =
            if (period <= 0) v else ((v % period) + period) % period

        /** 经线确定性哈希：整数乘法雪崩后取正 31 位折算 [0,1)；不读平台随机源，同序号同种子逐位相同。 */
        private fun hash01(index: Int, seed: Long): Double {
            var h: Long = seed xor THREAD_SALT
            h = h xor (index.toLong() * MUL_X)
            h = h xor (h ushr 33)
            h *= MIX_ROUND
            h = h xor (h ushr 33)
            return (h and HASH_MASK).toDouble() / (HASH_MASK.toDouble() + 1.0)
        }
    }
}

/**
 * 绢帛织纹纯函数门面（归功能侧）：规则全部收口在
 * [SilkWeavePatternContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [SilkWeavePatternContract.SilkWeaveOutcome]，不裸写嵌套类型。
 */
object SilkWeavePattern : SilkWeavePatternContract {

    /** 织纹生成门面：委托 [SilkWeavePatternContract.Contract.build]，纯函数无附加状态。 */
    fun build(
        kind: SilkWeavePatternContract.WeaveKind?,
        table: SilkWeavePatternContract.FloatingTable?,
        warpDensity: Double,
        weftDensity: Double,
        seed: Number?,
        unevenness: Double = SilkWeavePatternContract.Contract.DEFAULT_UNEVENNESS,
    ): SilkWeavePatternContract.SilkWeaveOutcome =
        SilkWeavePatternContract.Contract.build(
            kind, table, warpDensity, weftDensity, seed, unevenness,
        )

    /** 周期取模取格门面：委托 [SilkWeavePatternContract.Contract.cellAt]。 */
    fun cellAt(matrix: SilkWeavePatternContract.WeaveMatrix, warp: Int, weft: Int): SilkWeavePatternContract.WeaveCell =
        SilkWeavePatternContract.Contract.cellAt(matrix, warp, weft)
}
