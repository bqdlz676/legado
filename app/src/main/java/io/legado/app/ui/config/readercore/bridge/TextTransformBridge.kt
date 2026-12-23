package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.texttransform.TextTransformEvent
import io.legado.app.core.host.texttransform.TextTransformHost
import io.legado.app.core.host.texttransform.TextTransformMark
import io.legado.app.core.host.texttransform.TextTransformStage
import io.legado.app.core.host.texttransform.TextTransformStats
import io.legado.app.core.host.texttransform.TransformKind
import io.legado.app.core.host.texttransform.TransformState

/**
 * 文本变换 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把原文载入 / 繁简 / 全半角 / 大小写变换翻译成 core [TextTransformHost] 事件；
 * 查表未命中保留、同种类幂等、Undo 栈回退、全半角区间收口、四态迁移规则全部在 core，
 * 本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - app 繁简控件（`ChineseConverter`）类型口：0 = 不转换；1 = 简体（繁→简）；
 *   2 = 繁体（简→繁）。桥层 [applyConverterType] 映射到 core [TransformKind]：
 *   1 → [TransformKind.SIMPLIFIED]，2 → [TransformKind.TRADITIONAL]，0 / 其他不动作。
 * - core 繁简表为包内 20 条常用字，未命中原样保留；app 侧全量繁简仍交系统 / 字典链路，
 *   core 路径用于小表对照与未命中计数观测，两套口径互不覆盖。
 */
class TextTransformBridge(
    private val host: TextTransformHost = TextTransformHost(),
) {

    /** 载入原文：清空已应用变换栈。 */
    fun load(text: String): TransformState = host.dispatch(TextTransformEvent.Load(text))

    /** 应用一种变换。 */
    fun apply(kind: TransformKind): TransformState = host.dispatch(TextTransformEvent.Apply(kind))

    /**
     * app 繁简控件类型入口：1 → 简（繁→简），2 → 繁（简→繁），其余不动作。
     * @return 变换后快照；未映射类型返回当前快照。
     */
    fun applyConverterType(type: Int): TransformState = when (type) {
        1 -> apply(TransformKind.SIMPLIFIED)
        2 -> apply(TransformKind.TRADITIONAL)
        else -> host.state
    }

    /** 回退上一步变换；空栈由 core 计 rejected。 */
    fun undo(): TransformState = host.dispatch(TextTransformEvent.Undo)

    /** 清空原文与全部变换状态。 */
    fun reset(): TransformState = host.dispatch(TextTransformEvent.Reset)

    /** 当前变换快照（原文 / 当前文本 / 已应用变换栈）。 */
    fun state(): TransformState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): TextTransformStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): TextTransformMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): TextTransformStats = host.stats
}
