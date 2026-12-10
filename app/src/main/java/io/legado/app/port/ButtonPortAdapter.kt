package io.legado.app.port

import io.legado.app.core.port.ButtonAction
import io.legado.app.core.port.ButtonPort
import io.legado.app.core.port.ButtonState

/**
 * [ButtonPort] 的 app 侧桥接实现：把端口三态 / 动作接到既有 InkButton 视觉件。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/components/InkButton.kt:78-91` 主重载：
 *   text / onClick / modifier / variant / enabled / loading / offline / empty / state 入参；
 * - `InkButton.kt:93-104` 禁用 / 加载 / 离线闸：effectiveDisabled / effectiveLoading /
 *   effectiveOffline 并入 rememberInkGesture 拦回调；
 * - `InkButton.kt:201-215` 尾随 lambda 重载转发主重载。
 *
 * 〔接线口径〕本 Adapter 只做端口快照 ↔ InkButton 入参的映射；点击回调里只发
 * [ButtonAction.Tap]，不写跳转 / 存盘 / 联网等业务。Compose 绑定点（把映射结果喂给
 * InkButton 调用点）留待调用方改造单按 R3 处理；本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有件未提供错误文案入参槽：[ButtonState.error] 暂只经
 * [errorLabel] 透出，视觉挂载留 TODO；不在 Adapter 内自造色值 / 文案。
 */
class ButtonPortAdapter(
    private val actionTag: String,
    private val onAction: (ButtonAction) -> Unit,
) : ButtonPort {

    private var state: ButtonState = ButtonState(enabled = true, pressed = false, error = null)

    override fun snapshot(): ButtonState = state

    override fun dispatch(action: ButtonAction) {
        // 回调只转发动作；业务裁决在上游调用方，Adapter 不执行。
        onAction(action)
    }

    /** 由视觉手势更新三态快照；pressed 由按压起止事件分别置位。 */
    fun updateState(next: ButtonState) {
        state = next
    }

    /**
     * 映射到 InkButton 可用闸：禁用 = 快照 enabled 为 false；错误态不并入禁用闸。
     * 对照 InkButton.kt:93 `effectiveDisabled = !enabled || state == DISABLED`。
     */
    fun mappedEnabled(): Boolean = state.enabled

    /** 错误提示文案；`null` = 无错误，对应既有件未暴露的错误槽（TODO 接线）。 */
    fun errorLabel(): String? = state.error

    /** 登记一次点击：只发 [ButtonAction.Tap]，tag 取构造标识。 */
    fun onTap() {
        dispatch(ButtonAction.Tap(actionTag))
    }
}
