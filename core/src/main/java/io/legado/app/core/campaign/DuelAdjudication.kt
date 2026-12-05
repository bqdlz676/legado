package io.legado.app.core.campaign
/**
 * 战役沙盘 · 两将对位裁决内核（纯 JVM，功能侧冻结项）。
 *
 * 〔与 W38 战果统计的分工〕[BattleOutcomeSummaryContract] 是一整局推演的回合级伤亡 /
 * 补给 / 城池归属汇总与史实偏差标注；本件只做两名武将单次交手的单点胜负裁决。两者互不
 * 调用：整局统计消费回合快照表，对位裁决消费两人档案；上层单挑环节调本件，裁决结果再作为
 * 一条事件喂回整局统计。
 *
 * 〔裁决口径〕五项加权：武力 / 兵器克制 / 体力 / 地形 / 士气；分项优势归一到 [-1, 1] 后
 * 加权求和得总优势差 Δ。原著口径不确定，胜率不给单一小数，给闭区间 [lower, upper]，半宽
 * 集中在 [Contract] 常量，B 段复核。
 *
 * 〔缺项口径〕某项为 null 时按参照群（同源同档武将）中位数 / 众数补记并在 reasons 逐项
 * 标记；参照群同样缺该项 → InsufficientData，不猜默认值、不按满档兜底。
 *
 * 〔特殊结局〕同归于尽：双方体力同时触底；诈败：弱势一方预定诈败且差距落在诈败带宽内；
 * 两类结局在常规胜 / 平判定之前显式收口。
 *
 * 〔边界口径·冻结〕武将缺位 / 标识空白 / 双零武力 / 地形未登记 / 权重和 ≤ 0 / 权重为负 /
 * 平局带宽为负 / 分项数值为负 → [DuelResult.InsufficientData]，各带中文理由；不抛异常、
 * 不按默认「平手」兜底。core 零 `android.*` / `io.legado.app.ui.*` import。
 */
interface DuelAdjudicationContract {
    /** 交手阵营方位：A / B 两侧；结论按方位回标，不按档案传入顺序投票。 */
    enum class DuelSide { A, B }
    /** 兵器封闭三类，三循环克制：长兵克短兵、短兵克远射、远射克长兵；对照表见 Contract。 */
    enum class WeaponType {
        /** 长兵：矛 / 戟 / 槊。 */ LANCE,
        /** 短兵：刀 / 盾 / 剑。 */ BLADE,
        /** 远射：弓 / 弩。 */ BOW,
    }
    /**
     * 地形修正登记项：同一场地形对进攻 / 防守方各给一个系数（0~1，1 为无偏）。
     * @param terrainId 地形标识；登记键，空白串落数据不足
     * @param attackerFactor 进攻方地形系数；必须 ≥ 0
     * @param defenderFactor 防守方地形系数；必须 ≥ 0
     */
    data class TerrainModifier(
        val terrainId: String,
        val attackerFactor: Double,
        val defenderFactor: Double,
    )
    /**
     * 武将档案：不可变纯数据；null 字段表示该项缺记载，交裁决函数按参照群补位并标记。
     * @param generalId 武将标识；空白串落数据不足
     * @param name 可读名（仅结论描述回源，不参与算账）
     * @param valor 武力（0~100）；null = 缺项，按参照群中位数补
     * @param weapon 兵器类型；null = 缺项，按参照群众数补
     * @param vitality 体力（0~100，满额 100）；null = 缺项，按参照群中位数补
     * @param morale 士气档；复用 [DefendHoldContract.MoraleGrade]；null = 缺项按中位档补
     * @param feignedRetreatPlanned 是否预定诈败；true 且处于弱势带宽内时按诈败结局收口
     */
    data class GeneralProfile(
        val generalId: String,
        val name: String,
        val valor: Double?,
        val weapon: WeaponType?,
        val vitality: Double?,
        val morale: DefendHoldContract.MoraleGrade?,
        val feignedRetreatPlanned: Boolean = false,
    )
    /**
     * 五项权重：武力 / 兵器 / 体力 / 地形 / 士气；只要求非负且和 > 0，不强制归一，
     * 加权时按权重和归一化，便于上层按战役口径调参。
     */
    data class DuelWeights(
        val valor: Double,
        val weapon: Double,
        val vitality: Double,
        val terrain: Double,
        val morale: Double,
    )
    /** 胜方胜率闭区间 [lower, upper]；下界 ≤ 上界，两端夹在 [0, 1]。 */
    data class WinRateInterval(val lower: Double, val upper: Double)
    /**
     * 交手上下文：战场地形 + 登记册 + 进攻方位 + 同源同档参照群。
     * @param terrainId 战场地形标识；必须在 [terrainRegister] 登记，未登记落数据不足
     * @param terrainRegister 地形登记册：terrainId → 修正项；空册即未登记
     * @param attackerSide 哪一方为进攻方；地形系数按此方位套 attacker / defender
     * @param referencePeers 同源同档参照群；缺项中位数 / 众数来源，不参与胜负投票
     */
    data class DuelContext(
        val terrainId: String,
        val terrainRegister: Map<String, TerrainModifier>,
        val attackerSide: DuelSide,
        val referencePeers: List<GeneralProfile>,
    )
    /**
     * 对位裁决四态封闭结论：分胜负 / 平局 / 同归于尽 / 数据不足，互斥，禁 null 兜底；
     * 上层按 sealed 分支逐态接战，不得把 InsufficientData 解释为「平手」。
     */
    sealed interface DuelResult {
        /**
         * 分胜负：[winnerSide] / [winnerId] 为胜方；[winRate] 为胜方胜率区间；
         * [reasons] 逐条写明分项依据与补位标记；[feignedRetreatSideId] 非 null 表示败方
         * 诈败撤出（非力竭溃败），null = 常规正面落败。
         */
        data class Duel(
            val winnerSide: DuelSide,
            val winnerId: String,
            val winRate: WinRateInterval,
            val reasons: List<String>,
            val feignedRetreatSideId: String?,
        ) : DuelResult
        /** 平局：总优势差落在平局带宽内；[sideA] / [sideB] 为双方原档案，[reasons] 写明持平依据。 */
        data class Draw(
            val sideA: GeneralProfile,
            val sideB: GeneralProfile,
            val reasons: List<String>,
        ) : DuelResult
        /**
         * 同归于尽：双方体力同时触底；[winnerSide] / [winnerId] 为名义上先造成击杀的一方
         * （按加权优势较高者记），不代表全身而退；[reasons] 写明双亡口径。
         */
        data class Mutual(
            val winnerSide: DuelSide,
            val winnerId: String,
            val reasons: List<String>,
        ) : DuelResult
        /** 数据不足：非法 / 缺位输入；上层走待补数据 / 重判分支，不得解释为「战况平稳」。 */
        data class InsufficientData(val reason: String) : DuelResult
    }
    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {
        /** 武力归一化分母：武力区间 0~[VALOR_SCALE]，差值除以本值落到 [-1, 1]。 */
        const val VALOR_SCALE: Double = 100.0
        /** 体力归一化分母：体力区间 0~[VITALITY_SCALE]，差值除以本值落到 [-1, 1]。 */
        const val VITALITY_SCALE: Double = 100.0
        /** 士气档归一化分母：[DefendHoldContract.MoraleGrade] 序数 0..3，差除以本值落到 [-1, 1]。 */
        const val MORALE_DENOMINATOR: Double = 3.0
        /**
         * 兵器克制单项优势幅度：克制方记 +本值，被克方记 -本值，同兵器记 0。
         * 推演取 0.15（单项满幅 1.0 的 15%），克制只偏一项不单独翻转胜负，B 段复核。
         */
        const val WEAPON_COUNTER_BONUS: Double = 0.15
        /**
         * 平局阈值带宽：总优势差 |Δ| ≤ 本值判平；带宽为可配常量，负值显式拒绝。
         * 推演取 0.06，量级对齐兵器克制幅度，B 段复核。
         */
        const val DEFAULT_DRAW_BANDWIDTH: Double = 0.06
        /**
         * 胜率区间半宽：胜率点估向两侧各扩本值得闭区间；原著口径不确定，不给单一小数。
         * 推演取 0.10（±10 个百分点），两端夹回 [0, 1]，B 段复核。
         */
        const val WIN_RATE_HALF_WIDTH: Double = 0.10
        /** 同归于尽体力触底比例：双方体力均 ≤ [VITALITY_SCALE] × 本值时按双亡收口；推演取 10%，B 段复核。 */
        const val MUTUAL_DEPLETION_RATIO: Double = 0.10
        /**
         * 诈败弱势带宽：败方预定诈败且 |Δ| ≤ 本值才按诈败收口；差距过大按力竭溃败记，
         * 不追认诈败。推演取 0.12，略宽于平局带宽，B 段复核。
         */
        const val FEINT_DEFICIT_BAND: Double = 0.12
        /** 默认五项权重：武力 0.40 / 兵器 0.15 / 体力 0.20 / 地形 0.10 / 士气 0.15，和 1.00。 */
        val DEFAULT_WEIGHTS: DuelWeights = DuelWeights(
            valor = 0.40, weapon = 0.15, vitality = 0.20, terrain = 0.10, morale = 0.15,
        )
        /** 三循环克制表：键方克制值方；反向即被克。 */
        private val COUNTER_CYCLE: Map<WeaponType, WeaponType> = mapOf(
            WeaponType.LANCE to WeaponType.BLADE,
            WeaponType.BLADE to WeaponType.BOW,
            WeaponType.BOW to WeaponType.LANCE,
        )
        /**
         * 纯函数裁决：双方档案 + 上下文 + 权重 + 平局带宽 → 四态封闭结论。
         * 校验顺序：武将缺位 / 标识空白 → 权重合法性 → 带宽非负 → 地形登记与系数合法性 →
         * 原始数值非负 → 缺项补位 → 双零武力闸门 → 分项算账 → 同归于尽 → 诈败 → 平局 →
         * 分胜负；任一前置边界命中即返回对应封闭态。本函数纯：不读时钟 / 平台状态，不抛异常。
         */
        fun adjudicate(
            sideA: GeneralProfile?,
            sideB: GeneralProfile?,
            context: DuelContext,
            weights: DuelWeights = DEFAULT_WEIGHTS,
            drawBandwidth: Double = DEFAULT_DRAW_BANDWIDTH,
        ): DuelResult {
            // 闸门①：武将任一侧缺失。null 不按「空手上阵」兜底，直接落数据不足。
            if (sideA == null || sideB == null) {
                return DuelResult.InsufficientData("交手双方有一方武将档案缺失，无法对位裁决")
            }
            if (sideA.generalId.isBlank() || sideB.generalId.isBlank()) {
                return DuelResult.InsufficientData("存在武将标识空白的档案，裁决结果无法归属")
            }
            // 闸门②：权重合法性。单项为负或权重和 ≤ 0 均拒绝，避免除零与反向加权。
            validateWeights(weights)?.let { return DuelResult.InsufficientData(it) }
            // 闸门③：平局带宽为负。带宽是非负区间半径，负值无口径可解释。
            if (drawBandwidth < 0.0) {
                return DuelResult.InsufficientData("平局阈值带宽为负（$drawBandwidth），带宽口径异常")
            }
            // 闸门④：地形未登记。登记册查不到地形标识即阻断，不按「无地形影响」兜底。
            val terrainKey = context.terrainId.trim()
            if (terrainKey.isEmpty()) {
                return DuelResult.InsufficientData("战场地形标识为空，无法套用地形修正")
            }
            val modifier = context.terrainRegister[terrainKey]
                ?: return DuelResult.InsufficientData("地形「${context.terrainId}」未在地形登记册中登记，无法裁决")
            if (modifier.attackerFactor < 0.0 || modifier.defenderFactor < 0.0) {
                return DuelResult.InsufficientData("地形「${modifier.terrainId}」修正系数为负，地形数据异常")
            }
            // 闸门⑤：原始分项数值为负显式拒绝；缺项进入补位流程。
            validateRawProfiles(sideA, sideB)?.let { return DuelResult.InsufficientData(it) }
            val resolvedA = resolveProfile(sideA, context.referencePeers)
                ?: return DuelResult.InsufficientData("参照群缺「${sideA.name}」对应分项中位数，无从补位")
            val resolvedB = resolveProfile(sideB, context.referencePeers)
                ?: return DuelResult.InsufficientData("参照群缺「${sideB.name}」对应分项中位数，无从补位")
            // 闸门⑥：双方武力同为 0。武力皆零无可比对交手基准，不按体力 / 士气硬凑胜负。
            if (resolvedA.valor == 0.0 && resolvedB.valor == 0.0) {
                return DuelResult.InsufficientData("双方武力同为 0，无可比对的交手基准，无法裁决")
            }
            val bundle = scoreAdvantages(resolvedA, resolvedB, context, modifier)
            val weightSum = weights.valor + weights.weapon + weights.vitality +
                weights.terrain + weights.morale
            val delta = (
                weights.valor * bundle.advValor + weights.weapon * bundle.advWeapon +
                    weights.vitality * bundle.advVitality + weights.terrain * bundle.advTerrain +
                    weights.morale * bundle.advMorale
                ) / weightSum
            val reasons = buildReasons(resolvedA, resolvedB, bundle, modifier, delta)
            // 特殊结局①：同归于尽。双方体力同时触底，先于胜平判定收口；名义胜方按加权
            // 优势较高者记，仅表示先造成击杀，不代表全身而退。
            val depletionLine = VITALITY_SCALE * MUTUAL_DEPLETION_RATIO
            if (resolvedA.vitality <= depletionLine && resolvedB.vitality <= depletionLine) {
                val nominalWinner = if (delta >= 0.0) DuelSide.A else DuelSide.B
                val nominalProfile = if (nominalWinner == DuelSide.A) sideA else sideB
                return DuelResult.Mutual(
                    winnerSide = nominalWinner,
                    winnerId = nominalProfile.generalId,
                    reasons = reasons + "双方体力同时触底（≤ ${"%.0f".format(depletionLine)}），同归于尽；" +
                        "名义胜方为加权优势较高者，不代表幸存",
                )
            }
            // 特殊结局②：诈败。弱势一方预定诈败且差距落在诈败带宽内，按诈败撤出；差距
            // 过大不追认诈败，走常规落败。
            val loser = if (delta >= 0.0) DuelSide.B else DuelSide.A
            val loserProfile = if (loser == DuelSide.A) sideA else sideB
            if (loserProfile.feignedRetreatPlanned && kotlin.math.abs(delta) <= FEINT_DEFICIT_BAND) {
                val winnerSide = if (loser == DuelSide.A) DuelSide.B else DuelSide.A
                val winnerProfile = if (winnerSide == DuelSide.A) sideA else sideB
                return DuelResult.Duel(
                    winnerSide = winnerSide,
                    winnerId = winnerProfile.generalId,
                    winRate = intervalFor(delta),
                    reasons = reasons + "「${loserProfile.name}」预定诈败，差距在诈败带宽内，按诈败撤出，非力竭溃败",
                    feignedRetreatSideId = loserProfile.generalId,
                )
            }
            // 常规判定：优势差落在平局带宽内 → 平局；否则分胜负。
            if (kotlin.math.abs(delta) <= drawBandwidth) {
                return DuelResult.Draw(
                    sideA = sideA,
                    sideB = sideB,
                    reasons = reasons + "总优势差 ${"%+.3f".format(delta)} 落在平局带宽 " +
                        "${"%.3f".format(drawBandwidth)} 内，判平",
                )
            }
            val winnerSide = if (delta >= 0.0) DuelSide.A else DuelSide.B
            val winnerProfile = if (winnerSide == DuelSide.A) sideA else sideB
            return DuelResult.Duel(
                winnerSide = winnerSide,
                winnerId = winnerProfile.generalId,
                winRate = intervalFor(delta),
                reasons = reasons + "总优势差 ${"%+.3f".format(delta)} 超出平局带宽，「${winnerProfile.name}」胜",
                feignedRetreatSideId = null,
            )
        }
        /** 权重合法性闸门：单项为负或和 ≤ 0 返回中文理由；null = 权重可用。 */
        private fun validateWeights(weights: DuelWeights): String? {
            val entries = listOf(
                "武力" to weights.valor, "兵器" to weights.weapon, "体力" to weights.vitality,
                "地形" to weights.terrain, "士气" to weights.morale,
            )
            for ((label, value) in entries) {
                if (value < 0.0) return "「$label」权重为负（$value），权重口径异常"
            }
            val sum = entries.sumOf { it.second }
            if (sum <= 0.0) return "五项权重和为 $sum（≤ 0），无法加权裁决"
            return null
        }
        /** 原始档案分项合法性：武力 / 体力为负返回中文理由；null 缺项留待补位。 */
        private fun validateRawProfiles(a: GeneralProfile, b: GeneralProfile): String? {
            for (profile in listOf(a, b)) {
                if (profile.valor != null && profile.valor < 0.0) {
                    return "「${profile.name}」武力为负（${profile.valor}），档案数据异常"
                }
                if (profile.vitality != null && profile.vitality < 0.0) {
                    return "「${profile.name}」体力为负（${profile.vitality}），档案数据异常"
                }
            }
            return null
        }
        /** 补位后档案：分项已落定值，[imputed] 逐项写明被补位的维度与来源口径。 */
        private data class Resolved(
            val profile: GeneralProfile,
            val valor: Double,
            val weapon: WeaponType,
            val vitality: Double,
            val morale: DefendHoldContract.MoraleGrade,
            val imputed: List<String>,
        )
        /**
         * 档案补位：数值维度取参照群中位数，兵器取众数，士气取中位档；参照群同样缺该项
         * 返回 null，由上层落 InsufficientData，不猜默认值。
         */
        private fun resolveProfile(
            profile: GeneralProfile,
            peers: List<GeneralProfile>,
        ): Resolved? {
            val imputed = mutableListOf<String>()
            val valor = profile.valor ?: run {
                val median = medianDouble(peers.mapNotNull { it.valor }) ?: return null
                imputed.add("武力按同源同档参照群中位数补记（${"%.1f".format(median)}）")
                median
            }
            val vitality = profile.vitality ?: run {
                val median = medianDouble(peers.mapNotNull { it.vitality }) ?: return null
                imputed.add("体力按同源同档参照群中位数补记（${"%.1f".format(median)}）")
                median
            }
            val weapon = profile.weapon ?: run {
                val mode = modeWeapon(peers.mapNotNull { it.weapon }) ?: return null
                imputed.add("兵器按同源同档参照群众数补记（$mode）")
                mode
            }
            val morale = profile.morale ?: run {
                val median = medianGrade(peers.mapNotNull { it.morale }) ?: return null
                imputed.add("士气按同源同档参照群中位档补记（$median）")
                median
            }
            return Resolved(profile, valor, weapon, vitality, morale, imputed)
        }
        /** 数值中位数：空表返回 null；偶数项取中间两值均值。 */
        private fun medianDouble(values: List<Double>): Double? {
            if (values.isEmpty()) return null
            val sorted = values.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
        }
        /** 兵器众数：出现次数最高者；并列时按枚举序数取先者，保证确定性。 */
        private fun modeWeapon(values: List<WeaponType>): WeaponType? {
            if (values.isEmpty()) return null
            return values.groupingBy { it }.eachCount()
                .entries.sortedWith(compareBy({ -it.value }, { it.key.ordinal })).first().key
        }
        /** 士气中位档：中位序数四舍五入到最近档位，夹回枚举区间。 */
        private fun medianGrade(
            values: List<DefendHoldContract.MoraleGrade>,
        ): DefendHoldContract.MoraleGrade? {
            if (values.isEmpty()) return null
            val median = medianDouble(values.map { it.ordinal.toDouble() }) ?: return null
            val ordinal = kotlin.math.round(median).toInt()
                .coerceIn(0, DefendHoldContract.MoraleGrade.values().size - 1)
            return DefendHoldContract.MoraleGrade.values()[ordinal]
        }
        /** 五项分项优势打包：各分量归一到 [-1, 1]，供加权求和与理由记账。 */
        private data class AdvantageBundle(
            val advValor: Double, val advWeapon: Double, val advVitality: Double,
            val advTerrain: Double, val advMorale: Double,
        )
        /** 分项算账：武力 / 兵器 / 体力 / 地形 / 士气逐项归一；纯函数无附加状态。 */
        private fun scoreAdvantages(
            a: Resolved, b: Resolved, context: DuelContext, modifier: TerrainModifier,
        ): AdvantageBundle {
            val advValor = clamp((a.valor - b.valor) / VALOR_SCALE)
            val advWeapon = when {
                COUNTER_CYCLE[a.weapon] == b.weapon -> WEAPON_COUNTER_BONUS
                COUNTER_CYCLE[b.weapon] == a.weapon -> -WEAPON_COUNTER_BONUS
                else -> 0.0
            }
            val advVitality = clamp((a.vitality - b.vitality) / VITALITY_SCALE)
            val aTerrain = if (context.attackerSide == DuelSide.A) {
                modifier.attackerFactor
            } else {
                modifier.defenderFactor
            }
            val bTerrain = if (context.attackerSide == DuelSide.B) {
                modifier.attackerFactor
            } else {
                modifier.defenderFactor
            }
            val advTerrain = clamp(aTerrain - bTerrain)
            // 士气序数越小越优（HIGH=0 … BROKEN=3），优势方向与武力 / 体力相反：本方序数越低越占优。
            val advMorale = clamp((b.morale.ordinal - a.morale.ordinal) / MORALE_DENOMINATOR)
            return AdvantageBundle(advValor, advWeapon, advVitality, advTerrain, advMorale)
        }
        /** 区间夹取：归一化分量越界夹回 [-1, 1]，避免单项撑破加权口径。 */
        private fun clamp(value: Double): Double = value.coerceIn(-1.0, 1.0)
        /** 胜率区间：点估 p = 0.5 + 0.5·|Δ|，向两侧扩 [WIN_RATE_HALF_WIDTH] 并夹回 [0, 1]。 */
        private fun intervalFor(delta: Double): WinRateInterval {
            val point = 0.5 + 0.5 * kotlin.math.abs(delta)
            val lower = (point - WIN_RATE_HALF_WIDTH).coerceIn(0.0, 1.0)
            val upper = (point + WIN_RATE_HALF_WIDTH).coerceIn(0.0, 1.0)
            return WinRateInterval(lower = lower, upper = upper)
        }
        /**
         * 理由记账：按武力 → 兵器 → 体力 → 地形 → 士气固定顺序逐条写明，再追加补位项；
         * 顺序固定保证同输入两次裁决理由表一致（确定性闸）。
         */
        private fun buildReasons(
            a: Resolved, b: Resolved, bundle: AdvantageBundle,
            modifier: TerrainModifier, delta: Double,
        ): List<String> {
            val reasons = mutableListOf<String>()
            reasons.add("武力：${a.profile.name} ${a.valor} 对 ${b.profile.name} ${b.valor}" +
                "（优势差 ${"%+.3f".format(bundle.advValor)}）")
            reasons.add(weaponReason(a, b))
            reasons.add("体力：${a.profile.name} ${a.vitality} 对 ${b.profile.name} ${b.vitality}" +
                "（优势差 ${"%+.3f".format(bundle.advVitality)}）")
            reasons.add("地形「${modifier.terrainId}」：优势差 ${"%+.3f".format(bundle.advTerrain)}")
            reasons.add("士气：${a.profile.name} ${a.morale} 对 ${b.profile.name} ${b.morale}" +
                "（优势差 ${"%+.3f".format(bundle.advMorale)}）")
            reasons.add("总优势差 ${"%+.3f".format(delta)}")
            reasons.addAll(a.imputed.map { "A 方${it}" })
            reasons.addAll(b.imputed.map { "B 方${it}" })
            return reasons
        }
        /** 兵器维度理由：克制 / 被克 / 持平三态显式成文。 */
        private fun weaponReason(a: Resolved, b: Resolved): String {
            val relation = when {
                COUNTER_CYCLE[a.weapon] == b.weapon -> "A 方 ${a.weapon} 克制 B 方 ${b.weapon}"
                COUNTER_CYCLE[b.weapon] == a.weapon -> "B 方 ${b.weapon} 克制 A 方 ${a.weapon}"
                else -> "双方兵器 ${a.weapon} 持平，无克制关系"
            }
            return "兵器：$relation"
        }
    }
}
/**
 * 对位裁决纯函数顾问（归功能侧）：规则全部收口在 [DuelAdjudicationContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 * 〔写法口径·勿回退〕同 [TurnAdvanceContract]：实现体内一律用全限定嵌套类型，不裸写嵌套类型。
 */
object DuelAdjudicationAdvisor : DuelAdjudicationContract {
    /** 裁决门面：委托 [DuelAdjudicationContract.Contract.adjudicate]，纯函数无附加状态。 */
    fun adjudicate(
        sideA: DuelAdjudicationContract.GeneralProfile?,
        sideB: DuelAdjudicationContract.GeneralProfile?,
        context: DuelAdjudicationContract.DuelContext,
        weights: DuelAdjudicationContract.DuelWeights = DuelAdjudicationContract.Contract.DEFAULT_WEIGHTS,
        drawBandwidth: Double = DuelAdjudicationContract.Contract.DEFAULT_DRAW_BANDWIDTH,
    ): DuelAdjudicationContract.DuelResult =
        DuelAdjudicationContract.Contract.adjudicate(sideA, sideB, context, weights, drawBandwidth)
}
