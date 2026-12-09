package io.legado.app.ui2.reading.state

import io.legado.app.core.host.readprogress.ProgressEvent
import io.legado.app.core.host.readprogress.ProgressMark
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ProgressState
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.ReadProgressStats
import io.legado.app.core.host.readprogress.VolumePlan

/**
 * 在读进度 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把分卷计划与当前章页位置调用面翻译成 core [ReadProgressHost] 事件；总进度 / 剩余页 /
 * 分卷进度加权、越界钳制、缺卷占位、四态迁移规则全部收口在 core，本桥不抄第二份。
 *
 * 持有方式：进度装配为无状态门面，每次计算经构造缝起新桥；Host 为桥内部私有字段，
 * 不在纯函数归约器内长期持有可变实例。
 */
class ReadProgressBridge(
    private val host: ReadProgressHost = ReadProgressHost(),
) {

    /** 给出分卷阅读计划；空清单表示未设计划。 */
    fun setPlan(volumes: List<VolumePlan>): ProgressState =
        host.dispatch(ProgressEvent.SetPlan(volumes))

    /** 报告当前全局章下标与章内页下标；越界下标由 Host 钳到合法域。 */
    fun update(chapterIndex: Int, pageInChapter: Int): ProgressState =
        host.dispatch(ProgressEvent.Update(chapterIndex, pageInChapter))

    /** 数据源报缺 / 报错，携带原因。 */
    fun dataMissing(reason: String): ProgressState =
        host.dispatch(ProgressEvent.DataMissing(reason))

    /** 当前进度只读快照。 */
    fun snapshot(): ProgressState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): ProgressStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): ProgressMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadProgressStats = host.stats
}
