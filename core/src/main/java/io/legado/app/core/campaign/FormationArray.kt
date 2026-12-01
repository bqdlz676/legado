package io.legado.app.core.campaign

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 战役沙盘 · 兵力阵型展布推演内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本件定位〕给定总兵力、战场网格宽高、阵型、骑兵比例与地形档，把总兵力按阵型铺到
 * 战场网格上：逐格给出兵力数、骑兵 / 步卒分标、格子角色；汇总正面宽度、纵深、两翼包抄角
 * 与阵型弱点。只出不可变快照与封闭结论，不持有运行时状态、不读时钟、不抛运行时异常。
 *
 * 〔与既有切片的分工·冻结〕
 * - W94 多方合兵 [CoalitionMarchContract]：编排多支部队向同一合兵点机动、择主帅与并进
 *   队列、合并兵力；本件**不算合兵点、不排队列、不合并兵力**，只接收上层给定的一支已编
 *   成军的总兵力做静态展布；合兵后的兵力口径由 W94 消费后再交本件展布。
 * - W117 行军日程 [MarchScheduleContract]：逐路推演每日推进里程、粮草余量与抵达日；
 *   本件**不算行军里程、不排日程、不记账粮**，只给展开后的阵型快照，部队从出发地到展布
 *   阵地的机动过程归 W117。
 * - 沙盘阵列绘制、格点配色、阵型图标注、镜头联动归上层视觉侧；core 零 `android.*` /
 *   `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔兵力密度口径·推演待 B 段复核〕规格未给单格驻兵定额，本件取
 * 「格容量 = [Contract.CELL_CAPACITY] 兵 / 格」，总格数 = ⌈兵力 ÷ 格容量⌉；格内兵力按
 * 总格数均分，骑兵 = 格内兵力 × 骑兵比例，步卒 = 格内兵力 − 骑兵。定额集中在 [Contract]，
 * core 内不散落魔法数，B 段对照战例与 W11 兵制口径复核。
 *
 * 〔地形压缩口径·推演〕山地 / 河滩压缩正面宽度：允许正面 = ⌊网格宽 × 地形系数⌋；阵型
 * 原正面超出允许正面时，裁掉两翼宽幅、余量转入纵深排列，并按地形系数折减正面战力；
 * 压缩后纵深仍超网格高（或总格数超出网格容量）落 [FormationOutcome.Overflowed]，不静默
 * 砍兵、不猜阵型。
 *
 * 〔结论优先级·写死〕数据闸门（兵力 / 网格 / 阵型 / 骑兵比例 / 压缩系数）→ 总格数与
 * 名义阵型 → 地形压缩 → 网格容量判定；前置边界命中即返回对应封闭态，不改下游字段。
 *
 * 〔边界口径·冻结〕总兵力 ≤ 0、网格宽 / 高 ≤ 0、阵型未知（null）、骑兵比例越界
 * （< 0 或 > 1）、地形压缩系数越界（≤ 0 或 > 1）→ [FormationOutcome.InsufficientData]；
 * 正面受地形所限压缩成阵 → [FormationOutcome.Cramped]；压缩后仍铺不下 →
 * [FormationOutcome.Overflowed]；正常展开 → [FormationOutcome.Deployed]。
 * 不抛异常、不补默认值、不猜阵型、不出空白态。
 */
interface FormationArrayContract {

    /**
     * 阵型五档：各带两翼包抄角（度，0 = 无包抄意图）与固有弱点表。
     *
     * @param label 可读阵型名（仅结论回源描述，不参与算账）
     * @param envelopmentAngleDeg 两翼包抄角（度）；0 = 平推无包抄，角度越大两翼前探越深
     * @param weaknesses 本阵型固有弱点（侧翼 / 后背 / 中军空隙）
     */
    enum class Formation(
        val label: String,
        val envelopmentAngleDeg: Double,
        val weaknesses: List<Weakness>,
    ) {
        /** 方阵：纵深均匀、正面平推；两翼与后背受压，包抄角 0。 */
        SQUARE("方阵", 0.0, listOf(Weakness.FLANK, Weakness.REAR)),

        /** 雁行：两翼前伸成雁喙；中军因两翼前探留空隙，后背跟进迟缓。 */
        WILD_GOOSE("雁行", 35.0, listOf(Weakness.CENTER_GAP, Weakness.REAR)),

        /** 鱼鳞：前疏后密、梯队叠压；前列薄弱处侧翼暴露，后背靠后续梯队撑持。 */
        SCALE_FISH("鱼鳞", 15.0, listOf(Weakness.FLANK, Weakness.REAR)),

        /** 鹤翼：中军突出、两翼卷击包围；突出部后方易被切断，中军与两翼衔接处有空隙。 */
        CRANE_WING("鹤翼", 55.0, listOf(Weakness.CENTER_GAP, Weakness.REAR)),

        /** 长蛇：单列长线；首尾侧翼皆薄，一旦被截中段中军空隙、首尾不能相顾。 */
        LONG_SNAKE("长蛇", 0.0, listOf(Weakness.FLANK, Weakness.CENTER_GAP, Weakness.REAR)),
    }

    /** 阵型弱点三类：侧翼受压 / 后背受击 / 中军空隙；弱点表随阵型枚举登记，不现场推导。 */
    enum class Weakness(val label: String) {
        /** 侧翼：两翼单薄或前探后暴露侧刃。 */
        FLANK("侧翼"),

        /** 后背：后方梯队薄弱或退路易断。 */
        REAR("后背"),

        /** 中军空隙：前后 / 两翼衔接处留空，易被贯阵。 */
        CENTER_GAP("中军空隙"),
    }

    /**
     * 战场地形三档：各带正面宽度压缩系数（基准 1.00 = 平原旷野不限正面）。
     *
     * @param frontageFactor 正面宽度系数（与网格宽相乘前）；系数表集中在 [Contract]，
     *        枚举条目本身不散落魔法数
     */
    enum class BattleTerrain(val frontageFactor: Double) {
        /** 平原：旷野平坦可展开宽正面，基准档，系数 1.00。 */
        PLAIN(1.00),

        /** 山地：山脊谷道限制两翼横展，推演压缩系数 0.50。 */
        MOUNTAIN(0.50),

        /** 河滩：岸线与水洼挤占横队空间，推演压缩系数 0.70，介于平原与山地之间。 */
        RIVERBANK(0.70),
    }

    /** 格子角色：中军 / 左翼 / 右翼 / 后队；角色只供上层绘阵与点评，不参与兵力算账。 */
    enum class CellRole {
        /** 中军：正面中线或突出部核心格。 */
        CENTER,

        /** 左翼：中线左侧横队格。 */
        LEFT_WING,

        /** 右翼：中线右侧横队格。 */
        RIGHT_WING,

        /** 后队：纵深后半段梯队格。 */
        REAR,
    }

    /**
     * 阵型展布请求快照（不可变纯数据）；越界字段落 InsufficientData，不补默认值。
     *
     * @param strength 可战总兵力（兵）；必须 > [Contract.MIN_STRENGTH]，≤ 0 为显式边界分支
     * @param gridWidth 战场网格宽（格，横向正面）；必须 > 0，≤ 0 为显式边界分支
     * @param gridHeight 战场网格高（格，纵向纵深）；必须 > 0，≤ 0 为显式边界分支
     * @param formation 阵型；null = 阵型未知，落 InsufficientData，不按默认方阵兜底
     * @param cavalryRatio 骑兵占总兵力比例（0~1 闭区间）；越界落 InsufficientData
     * @param terrain 地形档（决定正面压缩系数）
     * @param frontageFactorOverride 正面系数覆盖值；NaN = 沿用 [BattleTerrain.frontageFactor]，
     *        显式给出时必须在 (0, 1] 闭区间内，越界落 InsufficientData（供上层按局部地形微调）
     */
    data class FormationRequest(
        val strength: Double,
        val gridWidth: Int,
        val gridHeight: Int,
        val formation: Formation?,
        val cavalryRatio: Double,
        val terrain: BattleTerrain,
        val frontageFactorOverride: Double = Double.NaN,
    )

    /**
     * 单格驻兵快照（不可变）：[x] 横向格标（0 基，自左向右），[y] 纵深格标（0 基，
     * 自前向后）；[strength] 为本格总兵力，[cavalry] / [infantry] 为骑兵 / 步卒分标，
     * 二者之和等于 [strength]。
     */
    data class FormationCell(
        val x: Int,
        val y: Int,
        val strength: Double,
        val cavalry: Double,
        val infantry: Double,
        val role: CellRole,
    )

    /**
     * 阵型汇总快照（不可变）：正面宽度、纵深、包抄角、弱点表与骑步合计；随各展开态附出。
     *
     * @param frontWidth 正面宽度（格，取各行横队最大宽）
     * @param depth 纵深（格，实际排布行数）
     * @param envelopmentAngleDeg 两翼包抄角（度，沿用阵型枚举口径）
     * @param weaknesses 阵型弱点表（沿用阵型枚举登记，不在本件现场推导）
     * @param cavalryStrength 全军骑兵合计（兵）
     * @param infantryStrength 全军步卒合计（兵）
     * @param terrainCompressed 是否经地形压缩成阵（true = 正面受限、纵深加厚）
     * @param frontPowerFactor 正面战力折减系数（= 地形正面系数；1.00 = 未折减）
     */
    data class FormationShape(
        val frontWidth: Int,
        val depth: Int,
        val envelopmentAngleDeg: Double,
        val weaknesses: List<Weakness>,
        val cavalryStrength: Double,
        val infantryStrength: Double,
        val terrainCompressed: Boolean,
        val frontPowerFactor: Double,
    )

    /**
     * 展布推演封闭结论：正常展开 / 受地形压缩 / 铺不下 / 数据不足，四态互斥，禁 null 兜底；
     * 上层按 sealed 分支逐态接战，不得把 InsufficientData 解释为「阵型已成」。
     */
    sealed interface FormationOutcome {

        /** 正常展开：[cells] 为逐格驻兵表，[shape] 为阵型汇总。 */
        data class Deployed(
            val cells: List<FormationCell>,
            val shape: FormationShape,
        ) : FormationOutcome

        /**
         * 受地形压缩：正面超出地形允许宽，裁翼加纵深后成阵；[widthLoss] 为正面损失格数
         * （名义正面 − 允许正面），[shape] 内 [FormationShape.terrainCompressed] 为 true，
         * [reason] 写明压缩依据。
         */
        data class Cramped(
            val cells: List<FormationCell>,
            val widthLoss: Int,
            val reason: String,
            val shape: FormationShape,
        ) : FormationOutcome

        /**
         * 铺不下：压缩后纵深仍超网格高，或总格数超出网格容量；[cells] 为尝试排布的格表
         * （供上层查看缺口），[reason] 写明溢出依据，上层须增网格 / 减兵 / 换地形再展。
         */
        data class Overflowed(
            val cells: List<FormationCell>,
            val reason: String,
        ) : FormationOutcome

        /** 数据不足：非法 / 缺位输入；上层走待补数据分支，不得解释为「可按原计划成阵」。 */
        data class InsufficientData(val reason: String) : FormationOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 兵力合法下界（开区间）：≤ 本值即数据异常；零兵不进展布推演。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 骑兵比例合法下界（闭区间）：< 本值即数据异常。 */
        const val MIN_CAVALRY_RATIO: Double = 0.0

        /** 骑兵比例合法上界（闭区间）：> 本值即数据异常；1.0 = 全骑无步。 */
        const val MAX_CAVALRY_RATIO: Double = 1.0

        /**
         * 单格驻兵定额（兵 / 格）：总格数 = ⌈兵力 ÷ 本值⌉。规格未给营阵格制，推演取
         * 10.0（一格十人）；B 段对照战例与 W11 兵制口径复核，改定额只动本常量。
         */
        const val CELL_CAPACITY: Double = 10.0

        /**
         * 纯函数推演：请求快照 → 四态封闭结论。
         * 校验顺序见接口 KDoc；本函数纯：不读时钟 / 平台状态，不抛异常。
         */
        fun deploy(request: FormationRequest): FormationOutcome {
            val dataIssue = validate(request)
            if (dataIssue != null) return FormationOutcome.InsufficientData(dataIssue)

            val formation = request.formation!!
            val factor = effectiveFactor(request)
            val cellsTotal = cellCount(request.strength)

            val nominalWidths = nominalRowWidths(formation, cellsTotal)
            val plannedWidth = nominalWidths.max()
            val allowedWidth = max(1, floorGrid(request.gridWidth, factor))

            val cramped = plannedWidth > allowedWidth
            val effectiveWidth = min(plannedWidth, allowedWidth)
            val rows = packRows(cellsTotal, nominalWidths, effectiveWidth)
            val depth = rows.size

            val gridCapacity = request.gridWidth * request.gridHeight
            val overflow = depth > request.gridHeight || cellsTotal > gridCapacity
            val attempt = buildCells(rows, request.strength, request.cavalryRatio, formation)

            if (overflow) {
                return FormationOutcome.Overflowed(
                    cells = attempt,
                    reason = "需 $cellsTotal 格、纵深 $depth 格、正面 $effectiveWidth 格，" +
                        "战场网格仅 ${request.gridWidth}×${request.gridHeight}" +
                        "（容量 $gridCapacity 格），压缩后仍铺不下；须增网格 / 减兵 / 换地形",
                )
            }

            val shape = FormationShape(
                frontWidth = rows.max(),
                depth = depth,
                envelopmentAngleDeg = formation.envelopmentAngleDeg,
                weaknesses = formation.weaknesses,
                cavalryStrength = request.strength * request.cavalryRatio,
                infantryStrength = request.strength * (1.0 - request.cavalryRatio),
                terrainCompressed = cramped,
                frontPowerFactor = factor,
            )

            if (cramped) {
                val widthLoss = plannedWidth - allowedWidth
                return FormationOutcome.Cramped(
                    cells = attempt,
                    widthLoss = widthLoss,
                    reason = "地形正面系数 ${"%.2f".format(factor)}：名义正面 $plannedWidth 格，" +
                        "允许正面 $allowedWidth 格，损失 $widthLoss 格；余量转入纵深（$depth 行），" +
                        "正面战力按系数折减",
                    shape = shape,
                )
            }
            return FormationOutcome.Deployed(cells = attempt, shape = shape)
        }

        /** 数据闸门：返回中文理由即 InsufficientData；null = 字段齐备可进展布推演。 */
        private fun validate(request: FormationRequest): String? {
            if (request.strength <= MIN_STRENGTH) {
                return "总兵力为 ${request.strength}（≤ 0），展布数据异常"
            }
            if (request.gridWidth <= 0) {
                return "网格宽为 ${request.gridWidth}（≤ 0），战场数据异常"
            }
            if (request.gridHeight <= 0) {
                return "网格高为 ${request.gridHeight}（≤ 0），战场数据异常"
            }
            if (request.formation == null) {
                return "阵型未知（未指定），不按默认方阵兜底，须上层补阵型"
            }
            if (request.cavalryRatio < MIN_CAVALRY_RATIO || request.cavalryRatio > MAX_CAVALRY_RATIO) {
                return "骑兵比例为 ${request.cavalryRatio}（越界 $MIN_CAVALRY_RATIO~$MAX_CAVALRY_RATIO），兵制数据异常"
            }
            if (!request.frontageFactorOverride.isNaN()) {
                val f = request.frontageFactorOverride
                if (f <= 0.0 || f > 1.0) {
                    return "地形压缩系数为 $f（越界 (0, 1]），地形数据异常"
                }
            }
            return null
        }

        /** 有效正面系数：覆盖值非 NaN 用覆盖值，否则沿用地形档；二者均已过闸门。 */
        private fun effectiveFactor(request: FormationRequest): Double =
            if (request.frontageFactorOverride.isNaN()) {
                request.terrain.frontageFactor
            } else {
                request.frontageFactorOverride
            }

        /** 总格数：⌈兵力 ÷ 格容量⌉；至少 1 格，避免零格成阵。 */
        private fun cellCount(strength: Double): Int =
            max(1, ceil(strength / CELL_CAPACITY).toInt())

        /** 允许正面：⌊网格宽 × 系数⌉；至少 1 格，避免系数压出零宽横队。 */
        private fun floorGrid(gridWidth: Int, factor: Double): Int =
            max(1, (gridWidth * factor).toInt())

        /**
         * 名义阵型各行横队宽（前 → 后）；不裁宽、不压纵深，只给阵型天然轮廓。
         * 轮廓口径为推演档：方阵取近方排面，长蛇单列，雁行前宽后窄，鱼鳞前窄后宽，
         * 鹤翼首行单突出。
         */
        private fun nominalRowWidths(formation: Formation, n: Int): List<Int> {
            val side = max(1, ceil(sqrt(n.toDouble())).toInt())
            return when (formation) {
                Formation.SQUARE -> evenRows(n, side)
                Formation.LONG_SNAKE -> List(n) { 1 }
                Formation.WILD_GOOSE -> gooseRows(n, side)
                Formation.SCALE_FISH -> scaleFishRows(n, side)
                Formation.CRANE_WING -> craneRows(n, side)
            }
        }

        /** 方阵：各行等宽（侧排面），末行收余兵；纵深均匀是本阵主特征。 */
        private fun evenRows(n: Int, width: Int): List<Int> {
            val rows = mutableListOf<Int>()
            var left = n
            while (left > 0) {
                val take = min(width, left)
                rows.add(take)
                left -= take
            }
            return rows
        }

        /** 雁行：正面最宽，每向后一行两翼各收一翅（宽 −2），收至单喙为止。 */
        private fun gooseRows(n: Int, side: Int): List<Int> {
            val wing = max(1, ceil(side * 1.4).toInt())
            val rows = mutableListOf<Int>()
            var left = n
            var i = 0
            while (left > 0) {
                val w = max(1, wing - 2 * i)
                rows.add(min(w, left))
                left -= min(w, left)
                i += 1
            }
            return rows
        }

        /** 鱼鳞：前列疏（窄）、后列密（宽），宽幅自前向后线性爬升到后队排面；末行按余兵收口。 */
        private fun scaleFishRows(n: Int, side: Int): List<Int> {
            val rear = max(1, ceil(side * 1.3).toInt())
            val front = max(1, ceil(rear * 0.5).toInt())
            val rows = evenRows(n, rear)
            val r = rows.size
            if (r <= 1) return rows
            var left = n
            return rows.mapIndexed { j, _ ->
                val w = min(rear, front + (rear - front) * j / (r - 1))
                val take = min(w, left)
                left -= take
                take
            }.filter { it > 0 }
        }

        /** 鹤翼：首行单格中军突出，次行两翼展开（后队排面 −2），主体行取满排面。 */
        private fun craneRows(n: Int, side: Int): List<Int> {
            val body = max(1, ceil(side * 1.3).toInt())
            val rows = mutableListOf<Int>()
            var left = n
            val first = min(1, left)
            rows.add(first)
            left -= first
            if (left > 0) {
                val second = min(max(1, body - 2), left)
                rows.add(second)
                left -= second
            }
            while (left > 0) {
                rows.add(min(body, left))
                left -= min(body, left)
            }
            return rows
        }

        /**
         * 压缩排阵：名义各行宽裁到 [capWidth]，余兵补入后队行；行数 = 实际纵深。
         * 裁宽不裁兵：超出容量的判定交上层 Overflowed 分支。
         */
        private fun packRows(n: Int, nominal: List<Int>, capWidth: Int): List<Int> {
            val rows = mutableListOf<Int>()
            var left = n
            for (w in nominal) {
                if (left <= 0) break
                val take = min(min(w, capWidth), left)
                rows.add(take)
                left -= take
            }
            while (left > 0) {
                val take = min(capWidth, left)
                rows.add(take)
                left -= take
            }
            return rows
        }

        /** 格表组装：兵力按格均分，骑 / 步按比例分标；行自前向后、格自左向右，确定性排列。 */
        private fun buildCells(
            rows: List<Int>,
            strength: Double,
            cavalryRatio: Double,
            formation: Formation,
        ): List<FormationCell> {
            val total = rows.sum()
            if (total == 0) return emptyList()
            val share = strength / total
            val cells = mutableListOf<FormationCell>()
            rows.forEachIndexed { y, rowW ->
                repeat(rowW) { x ->
                    val cavalry = share * cavalryRatio
                    cells.add(
                        FormationCell(x, y, share, cavalry, share - cavalry, roleOf(x, rowW, y, rows.size, formation)),
                    )
                }
            }
            return cells
        }

        /** 角色判定：首行单格为中军；中线左右分翼；纵深后半段标后队；其余归中军。 */
        private fun roleOf(
            x: Int,
            rowW: Int,
            y: Int,
            depth: Int,
            formation: Formation,
        ): CellRole {
            val center = (rowW - 1) / 2
            if (y == 0 && rowW == 1) return CellRole.CENTER
            if (x < center) return CellRole.LEFT_WING
            if (x > center) return CellRole.RIGHT_WING
            if (y >= depth / 2 && formation != Formation.LONG_SNAKE) return CellRole.REAR
            return CellRole.CENTER
        }
    }
}

/**
 * 阵型展布纯函数顾问（归功能侧）：规则收口在 [FormationArrayContract.Contract]，
 * 本对象只做门面转发。写法口径同 [CoalitionMarchAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object FormationArrayAdvisor : FormationArrayContract {

    /** 展布推演门面：委托 [FormationArrayContract.Contract.deploy]，纯函数无附加状态。 */
    fun deploy(
        request: FormationArrayContract.FormationRequest,
    ): FormationArrayContract.FormationOutcome =
        FormationArrayContract.Contract.deploy(request)
}
