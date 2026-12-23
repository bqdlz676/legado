package io.legado.app.ui.main.search

import io.legado.app.core.host.searchmerge.MergeEntry
import io.legado.app.core.host.searchmerge.MergeEvent
import io.legado.app.core.host.searchmerge.MergeReport
import io.legado.app.core.host.searchmerge.MergeStage
import io.legado.app.core.host.searchmerge.SearchmergeHost
import io.legado.app.core.host.searchmerge.SearchmergeStats

/**
 * 同书多源归并 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把搜索结果条目翻译成 core [SearchmergeHost] 归并条目；分组、正本优选（信息最全者，
 * 并列简介更长、来源字典序靠前）、副本计数、去重来源数规则收口在 core。本桥只做条目映射与
 * 报告回读，不复制第二份归并规则。
 *
 * 持有方式：归并调用为无状态门面，每次归并经构造缝起一个新桥；Host 为桥内部私有字段，
 * 不在纯函数归约器内长期持有可变实例。
 */
class SearchMergeBridge(
    private val host: SearchmergeHost = SearchmergeHost(),
) {

    /** 源多源条目就绪，替换内部全量。 */
    fun dataReady(entries: List<MergeEntry>) = host.accept(MergeEvent.DataReady(entries))

    /** 按书归并，生成当前报告快照。 */
    fun compile() = host.accept(MergeEvent.Compile)

    /** 复位：清空条目与报告；累计统计不清零。 */
    fun reset() = host.accept(MergeEvent.Reset)

    /** 当前归并报告只读快照。 */
    fun report(): MergeReport = host.report()

    /** 宿主四态。 */
    fun stage(): MergeStage = host.stage()

    /** 累计统计只读快照。 */
    fun stats(): SearchmergeStats = host.stats()
}
