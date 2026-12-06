package io.legado.app.core.reading.state.machine

/**
 * 阅读态六态枚举：加载 / 滚动 / 选区 / 菜单 / 翻译 / 退出。
 *
 * 〔口径〕状态机只认本枚举六值，不散字符串；转移合法性由 [PhaseMachine] 转移表判定，
 * 进入前置条件由 [PhaseGuard] 判定。
 */
enum class ReadPhase {
    /** 章节 / 正文加载中，尚未可翻页。 */
    Loading,

    /** 正常滚动阅读，无选区无菜单。 */
    Scrolling,

    /** 文本选区已落位，起止柄可见。 */
    Selection,

    /** 选区菜单弹出中。 */
    Menu,

    /** 选区译文请求处理中。 */
    Translating,

    /** 退出阅读页，终态。 */
    Exiting
}
