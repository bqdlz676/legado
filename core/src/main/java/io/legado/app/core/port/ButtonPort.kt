package io.legado.app.core.port

/**
 * 按钮行为端口（FU-201，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕按钮的「可用 / 按压 / 错误」三态与点击动作若直绑既有视觉件
 * （`app/src/main/java/io/legado/app/ui/components/InkButton.kt:78` 主重载签名、
 * `InkButton.kt:201` 尾随 lambda 重载），功能编排无法在纯 JVM 单测里模拟禁用 / 按压 /
 * 错误三态，也无法断言「点击回调只发动作、不在回调里做业务」。本端口只出 [ButtonState]
 * 快照与封闭动作 [ButtonAction]；生产实现桥既有 InkButton，测试实现落内存假件。
 *
 * 〔职责边界〕
 * - 本件：三态快照 + 动作封闭集合 + 内存假件；不解析点击后的跳转 / 持久化 / 联网。
 * - 视觉侧（app/ui/components）：按快照画样式；回调里只把手势翻译成 [ButtonAction.Tap]。
 * - 业务编排（调用方）：收到 Action 后再决定跳哪、存什么；端口与 Adapter 都不做业务。
 *
 * 〔对照组·查重留痕〕同域既有件：`core/host/card/CardHostContract.kt:18`（卡片交互
 * reducer，非按钮域）、`core/a2/tapzone2/Zone.kt:4` `enum class TapZone`（手势分区
 * 统计，非按钮态）；全仓无既有 `*ButtonPort` / `*TapPort` / `*ClickPort`，故本件
 * 不挂 2 后缀（R5：同域已有端口才并挂 2 后缀作对照组）。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变，异常入参落
 * 字段约定，不抛异常穿透、不返回 `null` 快照。
 */
interface ButtonPort {

    /** 当前按钮三态快照；不可变，视觉侧只读它画，不得就地改字段。 */
    fun snapshot(): ButtonState

    /**
     * 登记一次点击动作；实现只记录 / 转发 [ButtonAction]，不在本方法内执行业务。
     *
     * @param action 封闭动作集合内的一项；空白 tag 由实现拒收并留痕。
     */
    fun dispatch(action: ButtonAction)
}

/**
 * 按钮三态快照（纯数据，不携平台句柄）。
 *
 * @param enabled 是否可用；`false` 时视觉侧压淡并拦回调，端口自身不改写该标志。
 * @param pressed 是否处于按压瞬时（touchstart / mousedown 未抬）；只供按压反馈，不改选中结论。
 * @param error 错误提示口径；`null` = 无错误；非空串 = 出错待恢复。错误态不与禁用态合并。
 */
data class ButtonState(
    val enabled: Boolean,
    val pressed: Boolean,
    val error: String?,
)

/** 按钮动作封闭集合：点击只发动作，动作携带的是标识而不是业务指令。 */
sealed interface ButtonAction {

    /**
     * 主入口点击。
     *
     * @param tag 调用方登记的动作标识（如「确认」「重试」）；实现不解释其语义，仅原样转发。
     */
    data class Tap(val tag: String) : ButtonAction
}

/**
 * 内存假件：快照可脚本切换，动作按发生序留痕；供纯 JVM 单测注入，不是生产实现。
 *
 * @param initial 初始三态快照。
 */
class FakeButtonPort(initial: ButtonState) : ButtonPort {

    private var state: ButtonState = initial
    private val recorded: MutableList<ButtonAction> = mutableListOf()

    override fun snapshot(): ButtonState = state

    override fun dispatch(action: ButtonAction) {
        if (action is ButtonAction.Tap && action.tag.isBlank()) {
            // 空白标识属坏入参：拒收并以占位项留痕，不把空动作登记进业务队列。
            recorded += ButtonAction.Tap("<rejected-blank-tag>")
            return
        }
        recorded += action
    }

    /** 脚本切换三态快照；整体替换而非就地改字段。 */
    fun setSnapshot(next: ButtonState) {
        state = next
    }

    /** 已登记动作快照（发生序）；只读。 */
    fun recordedActions(): List<ButtonAction> = recorded.toList()
}
