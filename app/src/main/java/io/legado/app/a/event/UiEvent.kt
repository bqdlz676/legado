package io.legado.app.a.event

/**
 * 界面事件契约：刷新 / 重试 / 关闭 / 文本输入 / 加载。
 *
 * 纯数据契约，不含平台类型，可被纯 JVM 归约与单测；
 * 与 state、format 两包互不引用。
 */
sealed class UiEvent {

    /** 主动刷新当前内容。 */
    data object Refresh : UiEvent()

    /** 失败后重试。 */
    data object Retry : UiEvent()

    /** 关闭当前浮层 / 弹出队顶待处理事件。 */
    data object Dismiss : UiEvent()

    /** 用户文本输入，[text] 为本次提交内容。 */
    data class Input(val text: String) : UiEvent()

    /** 触发一次内容加载。 */
    data object Load : UiEvent()
}
