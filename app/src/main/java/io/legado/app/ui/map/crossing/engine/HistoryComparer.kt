package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.SnapshotDiff
import io.legado.app.ui.map.crossing.model.TurnDiff
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * M2 史实对照分支线比较器（纯 JVM：无状态持有、无时钟、无随机数）。
 *
 * 为什么独立成件：与既有 B10 分支对比共用 [SnapshotDiff.diff] 的差异口径，但输入是「玩家推演线」
 * 对照「史载基线线」；基线线由壳层 / 装配层参数注入，本件不持有战役台账、不回写控制器，
 * 也不内置任何一场战役的史载结局（引擎层不写死历史事件）。
 *
 * 对齐口径：按快照在各自线内的下标逐回合对齐，与 [BranchCompareAssembly] 的下标对齐一致；
 * 不按回合号二次归并——回放线本就顺序连续，两侧推进节奏不同造成的回合号错位，交给
 * [TurnDiff.missingSide] / [TurnDiff.resultDiff] 表达，本件不擅自重排快照。
 *
 * 降级口径：基线线为 null / 空表时，本机制静默降级为「只看玩家线」，返回空对比列表；
 * 不伪造任何史载快照、不补造基线回合。基线回合数少于玩家线时，缺侧回合沿用
 * [TurnDiff.missingSide] 既有口径出「未推进」占位；玩家线短于基线线时对称处理。
 */
object HistoryComparer {

    /**
     * 逐回合对比玩家线 [player] 与史载基线线 [baseline]。
     *
     * 入参两条线均为不可变快照列表；本件只读取引用，不修改快照、不做防御性拷贝。
     * 战役级载入告警台账（`warningsLeft` / `warningsRight`）由壳层另行装配，本件不持台账，
     * 透传 [SnapshotDiff.diff] 的 null 缺省，壳层按既有「未知」口径渲染，不臆造空告警。
     *
     * @param player 玩家当前推演线，可为 null / 空表（壳层尚未推进）。
     * @param baseline 史载基线快照线，可为 null / 空表；只读注入，不参与推演裁决。
     * @return 每回合一条 [TurnDiff]；两线皆空或基线缺失时返回空列表（降级占位，不抛异常）。
     */
    fun compare(
        player: List<TurnSnapshot>?,
        baseline: List<TurnSnapshot>?,
    ): List<TurnDiff> {
        val current = player.orEmpty()
        val history = baseline.orEmpty()
        // 两侧都无快照：对照无从谈起，静默降级；基线缺失时不出占位卡，避免把「无史载」渲染成「史载一致」。
        if (current.isEmpty() || history.isEmpty()) return emptyList()

        val turnCount = maxOf(current.size, history.size)
        return List(turnCount) { index ->
            // 下标越界即缺侧：传 null 给 [SnapshotDiff.diff]，由既有口径出 missingSide 占位结论。
            val playerSnapshot = current.getOrNull(index)
            val baselineSnapshot = history.getOrNull(index)
            SnapshotDiff.diff(left = playerSnapshot, right = baselineSnapshot)
        }
    }
}
