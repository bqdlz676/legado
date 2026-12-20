package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * M2 史载基线快照线生成器（纯 JVM：无状态持有、无时钟、无随机数、不引 Android / Compose 类型）。
 *
 * 口径定位（适用条件）：基线不是引擎内置的历史结局，而是「同一战役资产在无头控制器上按默认规则、
 * 无玩家干预推演到底」得到的确定性参考轨迹。快照内容全部来自战役 JSON 真实字段 + 既有引擎规则；
 * 引擎 / 壳层不写死任何一场战役的史实事件、胜负归属或兵力数字，也不伪造史载回合。
 *
 * 为什么用无头回放而不是静态拼基线：model 层未解析 phases 段，逐军状态无法从 JSON 静态映射成
 * 快照；回放复用既有回合主循环与触发器，事件 / 士气 / 损耗全部按规则真实结算，基线与玩家线
 * 同口径可比。
 *
 * 降级口径：资产缺失 / 坏 JSON / 空 armies 由仓库兜底链装配成空战场；此时本件返回 null，
 * 交壳层走原「无史实基线」提示句——不补造基线回合、不拿默认值冒充史载快照。
 */
object HistoryBaselineFactory {

    /**
     * 以战役 [key] 经 [repository] 装配无头控制器，跑满战役时长回合，产出与玩家线同形
     * （首份为第 0 回合初始快照）的基线快照线。
     *
     * 入参仓库只读引用：本件只调 [CampaignRepository.load] 取独立实例，不回写仓库、
     * 不与玩家线共享控制器运行态。
     *
     * @return 不可变快照线；资产残缺 / 空战场 / 首回合无可视军队时返回 null。
     */
    fun build(repository: CampaignRepository, key: String): List<TurnSnapshot>? {
        // 读取 / 装配任一环节异常都由仓库兜底为降级控制器；此处再包一层 runCatching，
        // 边界（端口实现自行抛错）下不把异常穿透到壳层，按缺基线处理。
        val controller = runCatching { repository.load(key) }.getOrNull() ?: return null

        // 空战场闸门：资产缺 armies / 解析失败兜底时军册为空，快照无可视军队，凑出的基线无对照意义，
        // 直接回 null 走原提示句，不在基线侧保留空壳快照。
        if (controller.corps.isEmpty()) return null
        val initial = controller.snapshot()
        if (initial.corps.isEmpty()) return null

        // 玩家线首份即第 0 回合初始快照（见 CrossingShellState 历史链起手）；基线同形对齐，
        // 避免 HistoryComparer 按下标逐回合错位。
        val line = ArrayList<TurnSnapshot>(1 + controller.definition.duration.coerceAtLeast(1))
        line += initial
        line += controller.runToEnd()
        return line
    }
}
