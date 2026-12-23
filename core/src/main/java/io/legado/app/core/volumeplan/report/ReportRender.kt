// ReportRender：逐行渲染区间为可读文本；卷号从 1 起，章节序号对外展示为从 1 起的 a-b 闭区间。
package io.legado.app.core.volumeplan.report

import io.legado.app.core.volumeplan.plan.VolumeRange

object ReportRender {

    // 行格式固定为「卷N 第a-b章 字数字」；内部 0 基序号对外 +1 展示，与人类阅读习惯一致。
    fun render(ranges: List<VolumeRange>): List<String> {
        val lines = ArrayList<String>(ranges.size)
        for (i in ranges.indices) {
            val r = ranges[i]
            lines.add("卷${i + 1} 第${r.startIndex + 1}-${r.endIndex + 1}章 ${r.chars}字")
        }
        return lines
    }
}
