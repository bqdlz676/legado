package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.core.host.exportrange.ExportrangeHost
import io.legado.app.core.host.exportrange.ExportrangeStats
import io.legado.app.core.host.exportrange.RangeEntry
import io.legado.app.core.host.exportrange.RangeEvent
import io.legado.app.core.host.exportrange.RangeResult
import io.legado.app.core.host.exportrange.RangeStage
import io.legado.app.core.host.exportrange.RangeVerdict

/**
 * 导出范围过滤 app ↔ core 接线桥（纯 JVM，无容器 / 时钟 / IO 依赖）。
 *
 * 职责：把面板收集的划线条目、章节区间与勾选标记翻译成 core [ExportrangeHost]
 * 解析事件；区间倒置交换归一、负章钳零、命中排序、勾选交集与首尾锚点全部收口在 core，
 * 本桥不抄第二份范围规则。Host 为桥内部私有字段，构造缝可在测试替换。
 *
 * 口径边界：本桥只服务「备份与导入工具」面板；既有划线 / 批注导出分支保留未动，
 * 两者互不替换。
 */
class ExportRangeBridge(
    private val host: ExportrangeHost = ExportrangeHost(),
) {

    /**
     * 按章节区间 + 勾选交集解析条目。
     *
     * @param entries 参与范围计算的划线条目。
     * @param fromChapter 请求区间起章（core 负章钳 0）。
     * @param toChapter 请求区间止章（core 倒置时交换归一）。
     * @param selectedOnly 为真时先与 [selectedKeys] 取交。
     * @param selectedKeys 勾选条目键集（`bookId#chapter#start#end`）。
     */
    fun resolve(
        entries: List<RangeEntry>,
        fromChapter: Int,
        toChapter: Int,
        selectedOnly: Boolean,
        selectedKeys: Set<String>,
    ): RangeResult = host.dispatch(
        RangeEvent.Resolve(entries, fromChapter, toChapter, selectedOnly, selectedKeys),
    )

    /** 数据源缺失 / 无法装载，落 Failed 并回告原因。 */
    fun dataMissing(reason: String): RangeResult = host.dispatch(RangeEvent.DataMissing(reason))

    /** 复位：清空范围结果。 */
    fun reset(): RangeResult = host.dispatch(RangeEvent.Reset)

    /** 当前范围结果快照（不可变，外部只读）。 */
    fun result(): RangeResult = host.result

    /** 当前宿主显式状态枚举。 */
    fun stage(): RangeStage = host.stage

    /** 最近一次事件的处置标记。 */
    fun lastMark(): RangeVerdict = host.lastMark

    /** 失败原因；常规态为空串。 */
    fun reason(): String = host.reason

    /** 只读累计统计。 */
    fun stats(): ExportrangeStats = host.stats
}
