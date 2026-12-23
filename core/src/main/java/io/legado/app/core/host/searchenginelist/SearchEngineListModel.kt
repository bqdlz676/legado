package io.legado.app.core.host.searchenginelist

/**
 * 一个搜索引擎条目（纯数据，不含网络 / 平台类型）。
 *
 * @param id 引擎唯一标识，稳定不变
 * @param name 展示名；空白时由 Host 用 [id] 占位兜底
 * @param enabled 是否可用；禁用态不可被选中
 * @param order 排序序号；序号冲突时按 id 字典序稳定排序
 */
data class EngineItem(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val order: Int,
)

/**
 * 引擎列表只读快照：引擎条目 + 当前选中引擎 id。
 *
 * @param engines 上屏引擎，按 order 升序、序号冲突按 id 字典序
 * @param currentId 当前选中引擎；无选中为 null
 */
data class EngineState(
    val engines: List<EngineItem>,
    val currentId: String?,
)

/**
 * 引擎列表状态机输入事件封闭集合。
 *
 * 视觉层只把用户操作翻译成这些事件；启用 / 排序 / 选中规则全部收口在
 * [SearchEngineListHost]，渲染层不得自行拼装引擎清单。
 */
sealed interface EngineEvent {

    /** 数据就绪：替换内部全量引擎列表；空白名以 id 占位。 */
    data class DataReady(
        val list: List<EngineItem>,
    ) : EngineEvent

    /** 切换指定引擎启用态；引用不存在引擎则驳回。 */
    data class SetEnabled(
        val id: String,
        val on: Boolean,
    ) : EngineEvent

    /** 调整指定引擎排序序号；引用不存在引擎则驳回。 */
    data class Reorder(
        val id: String,
        val newOrder: Int,
    ) : EngineEvent

    /** 选中指定引擎；禁用态 / 全禁用时驳回。 */
    data class Select(
        val id: String,
    ) : EngineEvent

    /** 复位：回到空列表初始态；累计统计不清零。 */
    data object Reset : EngineEvent
}
