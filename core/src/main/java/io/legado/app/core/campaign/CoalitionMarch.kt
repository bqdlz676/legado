package io.legado.app.core.campaign

/**
 * 战役沙盘 · 多方合兵与并进编排内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本单定位〕多支部队自各自出发地向同一合兵点机动：求合兵点位置、判谁迟到谁待命、
 * 编排并进队列顺序、合兵后合并兵力并择主帅、迟到方到位补位。只出不可变快照与封闭结论，
 * 不持有运行时状态、不读时钟、不抛运行时异常。
 *
 * 〔与既有切片的分工·冻结〕
 * - W34 行军路线 [MarchRouteContract]：判**单支部队**逐路段可行进性、断粮折返与宿营；本件不算
 *   路况系数与余粮天数，只消费各方给定的行军日数做会合编排。
 * - W60 回放时间轴 [BattleReplayTimelineContract]：逐回合帧编回放轴并标关键帧；本件不记录历史帧、
 *   不标关键帧，会合结论（合兵点 / 队列 / 主帅）供上层回放轴与地图层消费。
 * - 沙盘动画、箭头推进、队列配色、镜头联动归上层视觉侧；core 零 `android.*` /
 *   `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔合兵点口径·推演〕路线为有序里程碑表；行军日数最大公约值 g 映射为路线第 g 个里程碑
 * （1 基 → 下标 g-1）。规格未给逐日扎营与多点会合明细，此映射为本件推演，规则集中在
 * [Contract]，供 B 段对照战例复核。
 *
 * 〔队列顺序·写死〕军令优先级升序 → 兵力降序 → 衔级降序 → 部队标识升序（标识兜底确定性，禁抽签）。
 *
 * 〔将帅择定·写死〕衔级高者为主帅；同级取先到者；同级且到达日相同属不可消歧歧义，落
 * [CoalitionOutcome.Failed]，不猜主帅、不按标识偷定先后。
 *
 * 〔结论优先级·写死〕数据闸门 → 出发地在路径校验 → 合兵点越界校验 → 迟到分流 → 将帅歧义；
 * 前置边界命中即返回对应封闭态，不改下游字段。
 *
 * 〔边界口径·冻结〕部队数 0、日数 ≤ 0、兵力 ≤ 0 → [CoalitionOutcome.InsufficientData]；
 * 出发地不在路径、合兵点超路径、同级同日歧义 → [CoalitionOutcome.Failed]；全员同日 →
 * [CoalitionOutcome.Converged]；有迟到方 → [CoalitionOutcome.Delayed]。不抛异常、不补默认值、
 * 不猜合兵点、不出空白态。
 */
interface CoalitionMarchContract {

    /**
     * 将帅衔级：level 越大衔越高；主帅择定先比 level。
     * @param level 衔级名次（0 最低，3 最高）；名次表集中在 [Contract]，不散落比较魔法数。
     */
    enum class OfficerRank(val level: Int) {
        /** 偏将：最低衔，Level 0。 */
        LIEUTENANT(0),

        /** 校尉：Level 1。 */
        CAPTAIN(1),

        /** 副将：Level 2。 */
        COLONEL(2),

        /** 统帅：最高衔，Level 3。 */
        GENERAL(3),
    }

    /**
     * 路线里程碑（不可变）；[index] 为 0 基有序下标，合兵点按下标取点。
     * @param milestoneId 标识；空白落 InsufficientData
     * @param name 可读名（仅回源描述，不参与裁决）
     * @param index 路线有序下标；重复由路线闸门拒绝
     */
    data class RouteMilestone(
        val milestoneId: String,
        val name: String,
        val index: Int,
    )

    /**
     * 单支部队合兵请求快照（不可变）。
     * @param armyId 部队标识；空白 / 重复落 InsufficientData
     * @param armyName 可读名（可直接展示）
     * @param originId 出发地里程碑标识；必须在路线内登记，否则落 Failed
     * @param marchDays 行军日数；必须 ≥ [Contract.MIN_MARCH_DAYS]，≤ 0 为显式边界分支
     * @param strength 可战兵力；必须 > [Contract.MIN_STRENGTH]，≤ 0 落 InsufficientData
     * @param rank 本队将帅衔级
     * @param orderPriority 军令优先级（越小越靠前）；负数按原值参与排序
     */
    data class CoalitionArmy(
        val armyId: String,
        val armyName: String,
        val originId: String,
        val marchDays: Int,
        val strength: Double,
        val rank: OfficerRank,
        val orderPriority: Int,
    )

    /**
     * 合兵点（不可变）；[plannedDay] 为原定合兵日（最早到达日），[convergeDay] 为实际合兵日
     * （最晚到达日）；迟到顺延即 convergeDay > plannedDay。
     * @param milestoneId 合兵里程碑标识
     * @param milestoneName 合兵里程碑可读名
     * @param index 合兵点路线下标
     * @param plannedDay 原定合兵日（到达日最小值）
     * @param convergeDay 实际合兵日（到达日最大值）；Delayed 态顺延至此日
     */
    data class JoinPoint(
        val milestoneId: String,
        val milestoneName: String,
        val index: Int,
        val plannedDay: Int,
        val convergeDay: Int,
    )

    /**
     * 并进队列条目（不可变）；[present] 标记是否已到位，迟到补位前为 false。
     * @param armyId 部队标识
     * @param armyName 可读名
     * @param strength 本队兵力（合并前原值）
     * @param rank 将帅衔级
     * @param orderPriority 军令优先级
     * @param arrivalDay 到达合兵点日（= 行军日数）
     * @param present 是否已到位；待命方 true、迟到方 false
     */
    data class QueueEntry(
        val armyId: String,
        val armyName: String,
        val strength: Double,
        val rank: OfficerRank,
        val orderPriority: Int,
        val arrivalDay: Int,
        val present: Boolean,
    )

    /**
     * 合兵指挥归属：主帅标识 + 合兵后总兵力；仅 Converged 态形成，Delayed 态主帅未定。
     * @param commanderId 主帅部队标识
     * @param commanderName 主帅可读名
     * @param mergedStrength 合兵后总兵力（各方兵力之和）
     */
    data class CoalitionCommand(
        val commanderId: String,
        val commanderName: String,
        val mergedStrength: Double,
    )

    /** 合兵编排封闭结论：会合 / 延迟待命 / 编排失败 / 数据不足，四态互斥，禁 null 兜底。 */
    sealed interface CoalitionOutcome {

        /** 会合：全员同日到位；[order] 为并进队列，[command] 为合兵指挥归属。 */
        data class Converged(
            val join: JoinPoint,
            val order: List<QueueEntry>,
            val command: CoalitionCommand,
        ) : CoalitionOutcome

        /** 延迟待命：有迟到方，合兵点顺延至 [JoinPoint.convergeDay]；[waiting] 先到待命，[pending] 迟到未到位。 */
        data class Delayed(
            val join: JoinPoint,
            val waiting: List<QueueEntry>,
            val pending: List<QueueEntry>,
            val reason: String,
        ) : CoalitionOutcome

        /** 编排失败：路径容不下合兵点 / 出发地不在路径 / 将帅歧义不可消歧；上层须改路线或补数据。 */
        data class Failed(val reason: String) : CoalitionOutcome

        /** 数据不足：空部队表 / 字段越界 / 标识空白重复；上层走待补分支，不得解释为顺利会合。 */
        data class InsufficientData(val reason: String) : CoalitionOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 行军日数合法下界（闭区间）：≤ 本值即数据异常，不按「当日抵达」兜底。 */
        const val MIN_MARCH_DAYS: Int = 1

        /** 兵力合法下界（开区间）：≤ 本值即数据异常；0 兵不进合兵队列。 */
        const val MIN_STRENGTH: Double = 0.0

        /** 纯函数编排：部队表 + 路线 → 四态结论；校验顺序见接口 KDoc，不读时钟、不抛异常。 */
        fun plan(armies: List<CoalitionArmy>, route: List<RouteMilestone>): CoalitionOutcome {
            val dataIssue = validate(armies, route)
            if (dataIssue != null) return CoalitionOutcome.InsufficientData(dataIssue)

            val originIssue = validateOrigins(armies, route)
            if (originIssue != null) return CoalitionOutcome.Failed(originIssue)

            val join = locateJoin(armies, route)
                ?: return CoalitionOutcome.Failed(
                    "合兵点按行军日数最大公约映射后超出行军路径（路线 ${route.size} 个里程碑），" +
                        "需另选会合点或补路线",
                )

            val plannedDay = armies.minOf { it.marchDays }
            val convergeDay = armies.maxOf { it.marchDays }
            val lateArmies = armies.filter { it.marchDays == convergeDay }
            val waitingArmies = armies.filter { it.marchDays < convergeDay }

            // 全员同日到位：直接成军择主帅；将帅歧义在此显式落 Failed。
            if (waitingArmies.isEmpty()) {
                val command = pickCommand(armies)
                    ?: return CoalitionOutcome.Failed(
                        "存在衔级相同且到达日相同的将帅，主帅不可消歧，需上层补衔级或调整抵达次序",
                    )
                return CoalitionOutcome.Converged(
                    join = join,
                    order = buildOrder(armies, presentAll = true),
                    command = command,
                )
            }

            // 有迟到方：合兵点顺延至最晚到达日；先到待命，迟到挂起待补位。
            val reason = "部队「${lateArmies.joinToString("、") { it.armyName }}」迟到至第 " +
                "$convergeDay 日，合兵点由第 $plannedDay 日顺延；先到方待命待补位"
            return CoalitionOutcome.Delayed(
                join = join,
                waiting = buildOrder(waitingArmies, presentAll = true),
                pending = buildOrder(lateArmies, presentAll = false),
                reason = reason,
            )
        }

        /**
         * 迟到方到位补位：Delayed 态下把 [arrivedIds] 登记的迟到方转入队列；pending 清空后
         * 重算 Converged（队列与主帅按同一口径重排 / 重择），仍有迟到方则更新 Delayed。
         * 非 Delayed 态不接受补位；登记未知标识按 Failed 拒绝，不静默忽略。
         */
        fun admitLate(previous: CoalitionOutcome, arrivedIds: List<String>): CoalitionOutcome {
            if (previous !is CoalitionOutcome.Delayed) {
                return CoalitionOutcome.Failed(
                    "当前编排态非延迟待命（${previous::class.simpleName}），不接受迟到方补位",
                )
            }
            if (arrivedIds.isEmpty()) return CoalitionOutcome.Failed("无到位部队登记，补位请求为空")

            val knownIds = (previous.waiting + previous.pending).map { it.armyId }.toSet()
            val unknown = arrivedIds.filter { it !in knownIds }
            if (unknown.isNotEmpty()) {
                return CoalitionOutcome.Failed("到位登记存在未知部队标识：${unknown.joinToString("、")}")
            }

            val admitted = previous.pending.filter { it.armyId in arrivedIds }
            val stillPending = previous.pending.filter { it.armyId !in arrivedIds }
            val presentEntries = previous.waiting + admitted.map { it.copy(present = true) }

            if (stillPending.isNotEmpty()) {
                return CoalitionOutcome.Delayed(
                    join = previous.join,
                    waiting = sortEntries(presentEntries),
                    pending = sortEntries(stillPending),
                    reason = "迟到方「${admitted.joinToString("、") { it.armyName }}」已到位补位；" +
                        "仍待：${stillPending.joinToString("、") { it.armyName }}",
                )
            }

            // 迟到方全部到位：还原快照重算队列与主帅，保证补位后口径与首判一致。
            val armies = presentEntries.map { entry ->
                CoalitionArmy(
                    armyId = entry.armyId,
                    armyName = entry.armyName,
                    originId = "",
                    marchDays = entry.arrivalDay,
                    strength = entry.strength,
                    rank = entry.rank,
                    orderPriority = entry.orderPriority,
                )
            }
            val command = pickCommand(armies)
                ?: return CoalitionOutcome.Failed(
                    "补位后存在衔级相同且到达日相同的将帅，主帅不可消歧",
                )
            return CoalitionOutcome.Converged(
                join = previous.join,
                order = sortEntries(presentEntries.map { it.copy(present = true) }),
                command = command,
            )
        }

        /** 数据闸门：返回中文理由即 InsufficientData；null = 字段齐备可进编排比对，不补默认值。 */
        private fun validate(
            armies: List<CoalitionArmy>,
            route: List<RouteMilestone>,
        ): String? {
            if (armies.isEmpty()) return "合兵部队表为空，无法编排多方会合"
            if (route.isEmpty()) return "行军路径里程碑表为空，合兵点无处可取"

            val seenIds = mutableSetOf<String>()
            for (army in armies) {
                val armyId = army.armyId.trim()
                if (armyId.isEmpty()) return "存在部队标识空白的合兵请求，记录无法归属"
                if (!seenIds.add(armyId)) return "部队标识「$armyId」重复登记，合兵数据异常"
                if (army.originId.isBlank()) return "部队「${army.armyName}」出发地标识为空，行军记录无法归属"
                if (army.marchDays < MIN_MARCH_DAYS) {
                    return "部队「${army.armyName}」行军日数为 ${army.marchDays}（≤ 0），数据异常"
                }
                if (army.strength <= MIN_STRENGTH) {
                    return "部队「${army.armyName}」兵力为 ${army.strength}（≤ 0），数据异常"
                }
            }

            val seenMilestoneIds = mutableSetOf<String>()
            for (milestone in route) {
                if (milestone.milestoneId.isBlank()) return "存在里程碑标识空白的路径记录，合兵点无法归属"
                if (!seenMilestoneIds.add(milestone.milestoneId)) {
                    return "里程碑标识「${milestone.milestoneId}」重复登记，路径数据异常"
                }
            }
            return null
        }

        /** 出发地校验：originId 必须在路线里程碑表内；不在路径上落 Failed。 */
        private fun validateOrigins(
            armies: List<CoalitionArmy>,
            route: List<RouteMilestone>,
        ): String? {
            val routeIds = route.map { it.milestoneId }.toSet()
            for (army in armies) {
                if (army.originId !in routeIds) {
                    return "部队「${army.armyName}」出发地「${army.originId}」不在行军路径上，" +
                        "无法编入合兵队列"
                }
            }
            return null
        }

        /** 合兵点定位：公约值 g 映射下标 g-1；越界或缺号返回 null，交调用方落 Failed。 */
        private fun locateJoin(
            armies: List<CoalitionArmy>,
            route: List<RouteMilestone>,
        ): JoinPoint? {
            val g = gcdList(armies.map { it.marchDays })
            val index = g - 1
            if (index < 0 || index >= route.size) return null
            val milestone = route.firstOrNull { it.index == index } ?: return null

            return JoinPoint(
                milestoneId = milestone.milestoneId,
                milestoneName = milestone.name,
                index = milestone.index,
                plannedDay = armies.minOf { it.marchDays },
                convergeDay = armies.maxOf { it.marchDays },
            )
        }

        /** 并进队列编排：按军令 → 兵力 → 衔级 → 标识排序，[presentAll] 标记到位态。 */
        private fun buildOrder(
            armies: List<CoalitionArmy>,
            presentAll: Boolean,
        ): List<QueueEntry> = sortEntries(
            armies.map { army ->
                QueueEntry(
                    armyId = army.armyId,
                    armyName = army.armyName,
                    strength = army.strength,
                    rank = army.rank,
                    orderPriority = army.orderPriority,
                    arrivalDay = army.marchDays,
                    present = presentAll,
                )
            },
        )

        /** 队列排序：军令升序 → 兵力降序 → 衔级降序 → 标识升序；末级标识兜底保证确定性。 */
        private fun sortEntries(entries: List<QueueEntry>): List<QueueEntry> =
            entries.sortedWith(
                compareBy(
                    { it.orderPriority },
                    { -it.strength },
                    { -it.rank.level },
                    { it.armyId },
                ),
            )

        /**
         * 主帅择定：衔级高者；同级取到达日早者；同级且同日返回 null（歧义交调用方落 Failed）。
         * 兵力合并在调用方求和，本函数只定归属。
         */
        private fun pickCommand(armies: List<CoalitionArmy>): CoalitionCommand? {
            val ranked = armies.sortedWith(
                compareBy({ -it.rank.level }, { it.marchDays }, { it.armyId }),
            )
            val top = ranked.first()
            val runnerUp = ranked.getOrNull(1)
            if (runnerUp != null &&
                runnerUp.rank.level == top.rank.level &&
                runnerUp.marchDays == top.marchDays
            ) return null
            return CoalitionCommand(
                commanderId = top.armyId,
                commanderName = top.armyName,
                mergedStrength = armies.sumOf { it.strength },
            )
        }

        /** 整数最大公约（欧几里得算法）；日数已过 > 0 闸门，结果取正值。 */
        private fun gcdList(days: List<Int>): Int = days.reduce { acc, day -> gcd(acc, day) }

        /** 单对 gcd；辅助 [gcdList]，不对外暴露。 */
        private fun gcd(a: Int, b: Int): Int {
            var x = if (a < 0) -a else a
            var y = if (b < 0) -b else b
            while (y != 0) {
                val t = x % y
                x = y
                y = t
            }
            return x
        }
    }
}

/**
 * 多方合兵纯函数顾问（归功能侧）：规则收口在 [CoalitionMarchContract.Contract]，
 * 本对象只做门面转发。写法口径同 [MarchRouteAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object CoalitionMarchAdvisor : CoalitionMarchContract {

    /** 编排门面：委托 [CoalitionMarchContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(
        armies: List<CoalitionMarchContract.CoalitionArmy>,
        route: List<CoalitionMarchContract.RouteMilestone>,
    ): CoalitionMarchContract.CoalitionOutcome =
        CoalitionMarchContract.Contract.plan(armies, route)

    /** 补位门面：委托 [CoalitionMarchContract.Contract.admitLate]。 */
    fun admitLate(
        previous: CoalitionMarchContract.CoalitionOutcome,
        arrivedIds: List<String>,
    ): CoalitionMarchContract.CoalitionOutcome =
        CoalitionMarchContract.Contract.admitLate(previous, arrivedIds)
}
