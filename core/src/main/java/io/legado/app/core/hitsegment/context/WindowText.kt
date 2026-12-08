// 渲染器：命中段用左右标记包裹，前后文原样拼接；标记符可注入以适配不同主题
package io.legado.app.core.hitsegment.context

object WindowText {

    fun render(w: ContextWindow, markLeft: String = "«", markRight: String = "»"): String {
        return w.prefix + markLeft + w.hit + markRight + w.suffix
    }
}
