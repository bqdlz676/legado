package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readpos.PosEvent
import io.legado.app.core.host.readpos.PosMark
import io.legado.app.core.host.readpos.PosStage
import io.legado.app.core.host.readpos.PosState
import io.legado.app.core.host.readpos.ReadPosHost
import io.legado.app.core.host.readpos.ReadPosStats

/**
 * 阅读位置步进 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把切章 / 翻页 / 跳页动作翻译成 core [ReadPosHost] 事件；章内页钳制、章末章首挡回、
 * 非法空章 / 页数缺失判定全部收口在 core，本桥只回读位置快照、显式状态与统计。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - 章内页合法域 [0, pageCount - 1]；越界步进由 core 钳回并记 [PosMark.CLAMPED]。
 * - 章末 NextPage / 章首 PrevPage 不自动跨章，只置 atChapterEnd / atChapterStart。
 * - `pageCount == 0` 进 Failed；`pageCount < 0` 退化按 1 处理进 Degraded；空态翻页拒绝不崩。
 */
class ReadPosBridge(
    private val host: ReadPosHost = ReadPosHost(),
) {

    /** 切到指定章节并给出本章页数；页数非法 / 缺失的判定见 Host。 */
    fun setChapter(index: Int, pageCount: Int): PosState =
        host.dispatch(PosEvent.SetChapter(index = index, pageCount = pageCount))

    /** 向后翻一页；章末不自动跨章。 */
    fun nextPage(): PosState = host.dispatch(PosEvent.NextPage)

    /** 向前翻一页；章首不向跨章方向回退。 */
    fun prevPage(): PosState = host.dispatch(PosEvent.PrevPage)

    /** 直接跳到章内指定页；非法页不动作。 */
    fun jumpPage(page: Int): PosState = host.dispatch(PosEvent.JumpPage(page))

    /** 数据源报缺 / 报错，携带原因。 */
    fun dataMissing(reason: String): PosState = host.dispatch(PosEvent.DataMissing(reason))

    /** 当前位置只读快照。 */
    fun state(): PosState = host.pos

    /** 宿主显式状态枚举。 */
    fun stage(): PosStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): PosMark = host.lastMark

    /** 最近一次 NextPage 是否被章末挡住。 */
    fun atChapterEnd(): Boolean = host.atChapterEnd

    /** 最近一次 PrevPage 是否被章首挡住。 */
    fun atChapterStart(): Boolean = host.atChapterStart

    /** 失败 / 退化携带的原因；常规态为 null。 */
    fun reason(): String? = host.reason

    /** 累计统计只读快照。 */
    fun stats(): ReadPosStats = host.stats
}
