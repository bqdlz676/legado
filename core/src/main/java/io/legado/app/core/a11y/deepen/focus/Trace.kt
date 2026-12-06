package io.legado.app.core.a11y.deepen.focus

/**
 * 成环锚点留痕载体：读屏焦点链在首尾之间回绕（末项之后回到首项），锚点关系必须可回查。
 *
 * 为什么留痕而非只在内存里绕环：上层回放 / 对账时要确认环确实闭合，以及锚定的是哪两个节点；
 * 时刻由入参 `nowMs` 带入，本层不读系统钟、不引平台焦点 API。
 */
data class Trace(
    /** 链首节点 id；空链为空串。 */
    val firstNodeId: String,
    /** 链尾节点 id；空链为空串。 */
    val lastNodeId: String,
    /** 末项下一焦点是否回绕到首项；空链恒 false。 */
    val wrapsToFirst: Boolean,
    /** 本次规划时刻（毫秒，入参化）。 */
    val nowMs: Long,
    /** 判定分支一句话说明。 */
    val reason: String,
)
