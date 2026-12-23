package io.legado.app.ui.main.search

import io.legado.app.core.host.searchinput.InputEvent
import io.legado.app.core.host.searchinput.InputMark
import io.legado.app.core.host.searchinput.InputStage
import io.legado.app.core.host.searchinput.QueryState
import io.legado.app.core.host.searchinput.SearchInputHost
import io.legado.app.core.host.searchinput.SearchInputStats
import io.legado.app.core.port.ClockPort

/**
 * 搜索输入与防抖 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 行为均不改）：
 * - 上限：core 内圈上限 [SearchInputHost.MAX_QUERY_LEN] = 200、历史上限
 *   [SearchInputHost.MAX_HISTORY] = 20；app 外圈上限取既有常量
 *   [SearchTokens.QUERY_MAX_LEN] / [SearchTokens.HISTORY_LIMIT]，由构造缝注入，
 *   默认值即 app 现状常量，不在桥内另写第二套默认。
 * - 空查询 / 组合态：core 提交被拒时记 [InputMark.REJECTED]（EMPTY / COMPOSING）；
 *   app 归约器既有的空查询守卫（[SearchReducer] Submit 分支）原样保留，本桥只做
 *   回执观测，不替换守卫。
 * - 基：历史 / 查询序列两侧均 0 基，桥内不做下标平移。
 *
 * 持有方式：桥实例由 [InkSearchViewModel] 持有；Host 为桥内部私有字段，构造缝可在
 * 测试替换。事件单向流进 [host.dispatch]，快照经只读访问器回读。
 */
class SearchInputBridge(
    private val clock: ClockPort,
    private val host: SearchInputHost = SearchInputHost(),
    /** app 外圈查询长度上限（默认取既有 [SearchTokens.QUERY_MAX_LEN]）。 */
    private val appQueryMaxLen: Int = SearchTokens.QUERY_MAX_LEN,
    /** app 外圈历史条数上限（默认取既有 [SearchTokens.HISTORY_LIMIT]）。 */
    private val appHistoryMax: Int = SearchTokens.HISTORY_LIMIT,
) {

    /** 输入文本变化：原文透传，归一化仍由 app 归约器既有口径完成。 */
    fun type(text: String?, composing: Boolean) {
        host.dispatch(InputEvent.Type(text, composing))
    }

    /** 组合上屏确认：落定已定型文本，结束组合态。 */
    fun commit(raw: String) {
        host.dispatch(InputEvent.Commit(raw))
    }

    /** 提交检索：返回 core 处置标记；空串 / 组合态由 core 驳回。 */
    fun submit(): InputMark {
        host.dispatch(InputEvent.Submit)
        return host.lastMark
    }

    /** 清空输入框；历史词与已提交记录保留。 */
    fun clear() {
        host.dispatch(InputEvent.Clear)
    }

    /** 用历史词清单回填；损坏条目 core 跳过，超上限由 core 截断。 */
    fun restoreHistory(list: List<String?>) {
        host.dispatch(InputEvent.RestoreHistory(list))
    }

    /** 当前输入只读快照。 */
    fun query(): QueryState = host.query

    /** 当前历史词只读序列。 */
    fun history(): List<String> = host.history

    /** 宿主三态。 */
    fun stage(): InputStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): InputMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): SearchInputStats = host.stats

    /** app 外圈查询上限（观测用，桥内不改写 core 内圈上限）。 */
    fun appQueryMaxLen(): Int = appQueryMaxLen

    /** app 外圈历史上限（观测用）。 */
    fun appHistoryMax(): Int = appHistoryMax
}
