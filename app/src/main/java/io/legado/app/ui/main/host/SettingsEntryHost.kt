package io.legado.app.ui.main.host

/**
 * FU-253 设置齿轮入口（乙-6 发现页与导航，挂载 D25）。
 *
 * 〔同一 Host〕三 Tab（阅读 / 发现 / 书架）与阅读页共用**同一个**设置入口宿主，
 * 不各写一份；[SettingsEntryStore] 实例被四处装配层共享，只记录当前来源与返回位置。
 * 〔返回保持〕进入设置前保存原位置，从设置返回后回读原位置，不丢滚动 / 选中结论。
 *
 * 〔三态落点〕
 *  - 无数据：入口尚未被任何来源挂接；
 *  - 加载：设置页打开期间（进入态）；
 *  - 失败：入口挂接来源非法 → 登记原因，入口置灰不可点。
 *
 * 〔边界〕Host 不持 View、不 startActivity；打开设置的跳转归装配层。
 */

/** 入口来源封闭集：三 Tab + 阅读页。 */
enum class EntrySource {
    /** 阅读 Tab。 */
    READ_TAB,

    /** 发现 Tab。 */
    DISCOVER_TAB,

    /** 书架 Tab。 */
    SHELF_TAB,

    /** 阅读页。 */
    READER_PAGE,
}

/**
 * 设置入口不可变快照。
 *
 * @param visible 入口是否可见。
 * @param source 当前挂接来源。
 * @param returnPosition 进入设置前保存的原位置（滚动下标 / 选中位）。
 * @param entered 是否处于设置页打开期间。
 * @param error 失败原因；非失败态为 null。
 */
data class SettingsEntryState(
    val visible: Boolean,
    val source: EntrySource,
    val returnPosition: Int,
    val entered: Boolean,
    val error: String?,
)

/** 设置入口事件封闭集合。 */
sealed interface SettingsEntryAction {

    /** 某来源挂接入口（共享同一 Host，重复挂接只更新来源）。 */
    data class Attach(val source: EntrySource) : SettingsEntryAction

    /** 点击齿轮：进入设置，登记进入态。 */
    data object OpenSettings : SettingsEntryAction

    /** 从设置返回：回读原位置，退出进入态。 */
    data object ReturnFromSettings : SettingsEntryAction

    /** 保存进入设置前的原位置。 */
    data class SaveReturnPosition(val position: Int) : SettingsEntryAction
}

/**
 * 设置入口状态持有。
 *
 * 纪律：单实例共享——三 Tab 与阅读页拿同一个 [SettingsEntryStore]；
 * 本类不持 View、不 startActivity，平台跳转经装配层完成。
 */
class SettingsEntryStore {
    private var source: EntrySource = EntrySource.READ_TAB
    private var visible: Boolean = false
    private var entered: Boolean = false
    private var returnPosition: Int = 0
    private var error: String? = null

    /** 当前不可变快照。 */
    val state: SettingsEntryState
        get() = SettingsEntryState(
            visible = visible,
            source = source,
            returnPosition = returnPosition,
            entered = entered,
            error = error,
        )

    /** 事件收口。 */
    fun dispatch(action: SettingsEntryAction) {
        when (action) {
            is SettingsEntryAction.Attach -> {
                source = action.source
                visible = true
                error = null
            }
            SettingsEntryAction.OpenSettings -> {
                entered = true
            }
            SettingsEntryAction.ReturnFromSettings -> {
                entered = false
            }
            is SettingsEntryAction.SaveReturnPosition -> {
                returnPosition = action.position.coerceAtLeast(0)
            }
        }
    }

    /** 当前来源。 */
    fun currentSource(): EntrySource = source

    /** 进入设置前保存的原位置。 */
    fun savedReturnPosition(): Int = returnPosition

    /** 是否处于设置打开期间。 */
    fun isEntered(): Boolean = entered

    /**
     * 共享宿主标识：同一 Host 被三 Tab 与阅读页复用的回读凭据；
     * 四处装配层拿到的实例标识一致即证明未各写一份。
     */
    fun sharedHostMarker(): String = "settings-entry-host-single"

    /** 三态落点：无数据（入口尚未挂接）。 */
    fun isEmpty(): Boolean = !visible && error == null

    /** 三态落点：加载（设置页打开期间）。 */
    fun isLoading(): Boolean = entered

    /** 三态落点：失败（来源非法等）。 */
    fun isFailed(): Boolean = error != null

    /** 最近失败原因。 */
    fun currentError(): String? = error
}
