package io.legado.app.core.campaign

/**
 * D17 沙盘 · DEFEND（守备）指令目标点失守判定内核（功能侧冻结项，纯规则收口在 core）。
 *
 * 边界口径同 [io.legado.app.core.campaign.MapFocusContract]：本契约只声明守备快照
 * [DefendSnapshot]、守备指令枚举 [DefendDirective]、失守封闭结果 [DefendOutcome] 与判定纯函数
 * [DefendHoldContract.Contract]；接战动画、兵力推演、据点占领视觉标识归上层与视觉侧，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕问题清单 B5：原 `VictoryChecker.kt:86-101` DEFEND 分支只查场上有生力量，不判
 * 目标点失守；本内核把守备判定拆成三条互斥失守路径——守方撤出目标点 / 守方被击溃 / 超时未合围，
 * 任一成立即落对应 [DefendOutcome.Lost] 子类，不静默按「仍在守备」兜底。
 *
 * 〔只读衔接既有契约〕目标点实体只读复用 [MapFocusContract.FocusEntity] 的公开字段（id / name /
 * lat / lng / tier）；图层开关是渲染闸门（见 [MapLayerContract] 关闭语义），不参与失守判定，
 * 本内核不持有图层状态。
 *
 * 〔自建轻量类型说明〕仓内既有士气枚举 `io.legado.app.ui.map.crossing.model.Morale` 位于
 * app/ui 包下，core 纯度闸禁止反向依赖 ui；故本文件内建同序镜像 [MoraleGrade]（HIGH / STEADY /
 * WAVERING / BROKEN），字段顺序与原枚举一一对应，B 段接战役引擎时由上层做枚举映射，core 不移植
 * 原枚举的降级 / 升级方法。
 *
 * 〔边界口径·冻结〕指令无法识别、快照字段越界（负规模 / 负日数 / 达成度越出 [0,1]）时返回
 * [DefendOutcome.Unspecified]，不抛异常、不猜最近条目、不用默认值凑成守备态。
 */
interface DefendHoldContract {

    /**
     * 士气等级镜像枚举：顺序与 `app/.../crossing/model/Enums.kt` 的 Morale 一致，BROKEN 为溃散档。
     *
     * 为什么自建：既有 Morale 在 ui 包，core 不可依赖；条目本身不散落系数，判据常量集中在
     * [Contract]。
     */
    enum class MoraleGrade {
        /** 高昂：守备士气满档。 */
        HIGH,

        /** 平稳：可正常作战。 */
        STEADY,

        /** 动摇：战力受损但尚未溃散。 */
        WAVERING,

        /** 溃散：士气下限档，触及即按被击溃判定。 */
        BROKEN,
    }

    /** 守备指令封闭枚举：当前只认据守目标点一种指令；外部标签经 [Contract.parseDirective] 解析。 */
    enum class DefendDirective {
        /** 据守目标点：守方须留在点位，撑到合围完成或时限届满。 */
        HOLD_POINT,
    }

    /**
     * 守备快照：不可变纯数据；判定函数只持引用读取，不就地改任何字段。
     *
     * @param target 守备目标点实体；复用 [MapFocusContract.FocusEntity]，只读其公开字段
     * @param defenderStrength 可战守军规模（人 / 队计）；必须 ≥ 0，0 即无可战之兵
     * @param defenderMorale 守军当前士气档；[MoraleGrade.BROKEN] 触及溃散下限
     * @param defenderOnSite 守方是否仍在目标点位；false = 已撤出点位（与「被击溃」分态的唯一依据）
     * @param daysHeld 已守日数；必须 ≥ 0，供超时口径比对
     * @param encirclement 包围达成度，闭区间 [0.0, 1.0]；1.0 = 合围完成
     */
    data class DefendSnapshot(
        val target: MapFocusContract.FocusEntity,
        val defenderStrength: Int,
        val defenderMorale: MoraleGrade,
        val defenderOnSite: Boolean,
        val daysHeld: Int,
        val encirclement: Double,
    )

    /** 守备判定封闭结果：仍在守备 / 失守三态 / 数据未定，禁 null 兜底。 */
    sealed interface DefendOutcome {

        /**
         * 仍在守备：未命中任一失守路径；[encirclement] 回源快照达成度，供上层画合围进度。
         *
         * @param targetId 守备目标点标识（回源核对用）
         * @param daysHeld 已守日数（回源核对用）
         * @param encirclement 当前包围达成度
         */
        data class Holding(
            val targetId: String,
            val daysHeld: Int,
            val encirclement: Double,
        ) : DefendOutcome

        /** 失守封闭父类：三条失守路径互斥，按 [Contract] 固定优先级取首条命中。 */
        sealed interface Lost : DefendOutcome {
            /**
             * 撤出失守：守方已离开目标点位（[DefendSnapshot.defenderOnSite] = false）。
             *
             * @param targetId 被撤出的目标点标识
             * @param remainingStrength 撤出时残留可战规模（撤离前快照，不二次折算）
             * @param reason 失守理由（中文短句，可直接展示）
             */
            data class Withdrawn(
                val targetId: String,
                val remainingStrength: Int,
                val reason: String,
            ) : Lost

            /**
             * 击溃失守：守军规模归零，或士气触及溃散下限。
             *
             * @param targetId 被击溃的目标点标识
             * @param strength 溃败时可战规模（回源核对用）
             * @param morale 溃败时士气档（回源核对用）
             * @param reason 失守理由（中文短句，可直接展示）
             */
            data class Routed(
                val targetId: String,
                val strength: Int,
                val morale: MoraleGrade,
                val reason: String,
            ) : Lost

            /**
             * 超时未合围失守：已守日数达到守备时限，而包围达成度未到合围门槛。
             *
             * @param targetId 超时失守的目标点标识
             * @param daysHeld 超时当日已守日数
             * @param encirclement 超时当日包围达成度
             * @param reason 失守理由（中文短句，可直接展示）
             */
            data class TimeoutUnencircled(
                val targetId: String,
                val daysHeld: Int,
                val encirclement: Double,
                val reason: String,
            ) : Lost
        }

        /**
         * 数据未定：指令无法识别，或快照字段越界；上层必须走待补数据 / 重判分支，
         * 不得把本态解释为「守备正常」。
         */
        data class Unspecified(val reason: String) : DefendOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 守备时限（日）：超过该日数即进入超时口径。 */
        const val MAX_HOLD_DAYS: Int = 12

        /**
         * 合围达成度门槛：达到该值才算合围完成。
         *
         * 依据：合围是离散完成态，达成度区间 [0,1]，满值 1.0 方算封死；门槛集中此处，
         * 不在分支里散落 1.0 魔法数。
         */
        const val REQUIRED_ENCIRCLEMENT: Double = 1.0

        /** 士气溃散下限：达到本档即按被击溃判定。 */
        val ROUTED_MORALE: MoraleGrade = MoraleGrade.BROKEN

        /**
         * 外部标签解析守备指令：接受中文别名、英文别名与枚举名；识别不出返回 null
         * （交 [evaluate] 走 [DefendOutcome.Unspecified] 分支），不抛异常、不猜最近条目。
         */
        fun parseDirective(label: String?): DefendDirective? {
            val key = label?.trim().orEmpty()
            return DefendDirective.entries.firstOrNull { entry ->
                entry.name == key || DIRECTIVE_ALIASES[entry].orEmpty().contains(key)
            }
        }

        /**
         * 由守备快照 + 指令判定目标点是否失守。
         *
         * 校验顺序：指令识别 → 快照字段合法性 → 按固定优先级逐条比对失守路径；任一前置边界
         * 命中即返回对应封闭态。本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         *
         * @param snapshot 守备快照，不可变
         * @param directive 已解析指令；null = 未知指令，落 Unspecified
         */
        fun evaluate(
            snapshot: DefendSnapshot,
            directive: DefendDirective?,
        ): DefendOutcome {
            if (directive == null) {
                return DefendOutcome.Unspecified("守备指令无法识别，不按据守口径判定")
            }
            if (snapshot.defenderStrength < 0) {
                return DefendOutcome.Unspecified("守军规模为负（${snapshot.defenderStrength}），数据异常")
            }
            if (snapshot.daysHeld < 0) {
                return DefendOutcome.Unspecified("已守日数为负（${snapshot.daysHeld}），数据异常")
            }
            if (snapshot.encirclement !in 0.0..1.0) {
                return DefendOutcome.Unspecified(
                    "包围达成度越出 [0,1]（${snapshot.encirclement}），数据异常",
                )
            }

            val targetId = snapshot.target.id

            // 优先级①：守方撤出点位。人已离开战场时，规模 / 士气是撤离前残留快照，
            // 不再重复按击溃口径记账。
            if (!snapshot.defenderOnSite) {
                return DefendOutcome.Lost.Withdrawn(
                    targetId = targetId,
                    remainingStrength = snapshot.defenderStrength,
                    reason = "守方已撤出目标点「${snapshot.target.name}」",
                )
            }

            // 优先级②：被击溃。无可战之兵，或士气触及溃散下限。
            if (snapshot.defenderStrength <= 0 || snapshot.defenderMorale == ROUTED_MORALE) {
                return DefendOutcome.Lost.Routed(
                    targetId = targetId,
                    strength = snapshot.defenderStrength,
                    morale = snapshot.defenderMorale,
                    reason = "守方在目标点「${snapshot.target.name}」被击溃",
                )
            }

            // 优先级③：超时未合围。时限届满而合围未完成；合围已完成则仍在守备。
            if (snapshot.daysHeld >= MAX_HOLD_DAYS &&
                snapshot.encirclement < REQUIRED_ENCIRCLEMENT
            ) {
                return DefendOutcome.Lost.TimeoutUnencircled(
                    targetId = targetId,
                    daysHeld = snapshot.daysHeld,
                    encirclement = snapshot.encirclement,
                    reason = "守满 ${MAX_HOLD_DAYS} 日仍未合围，目标点「${snapshot.target.name}」超时失守",
                )
            }

            return DefendOutcome.Holding(
                targetId = targetId,
                daysHeld = snapshot.daysHeld,
                encirclement = snapshot.encirclement,
            )
        }

        /** 指令别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val DIRECTIVE_ALIASES: Map<DefendDirective, List<String>> = mapOf(
            DefendDirective.HOLD_POINT to listOf(
                "守备", "守点", "据守", "防守", "守",
                "defend", "hold", "hold_point", "defend_point",
            ),
        )
    }
}

/**
 * 守备判定纯函数顾问（归功能侧）：规则全部收口在 [DefendHoldContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.MapLayerReducer]：实现体内一律用
 * 全限定名 [DefendHoldContract.DefendSnapshot] / [DefendHoldContract.DefendOutcome.X]，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object DefendHoldAdvisor : DefendHoldContract {

    /** 判定门面：委托 [DefendHoldContract.Contract.evaluate]，纯函数无附加状态。 */
    fun evaluate(
        snapshot: DefendHoldContract.DefendSnapshot,
        directive: DefendHoldContract.DefendDirective?,
    ): DefendHoldContract.DefendOutcome =
        DefendHoldContract.Contract.evaluate(snapshot, directive)

    /** 标签解析门面：委托 [DefendHoldContract.Contract.parseDirective]。 */
    fun parseDirective(label: String?): DefendHoldContract.DefendDirective? =
        DefendHoldContract.Contract.parseDirective(label)
}
