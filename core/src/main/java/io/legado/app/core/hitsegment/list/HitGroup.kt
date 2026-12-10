// 分组结果：按章节标题聚合一组窗口，章节内命中顺序由上游列表决定
package io.legado.app.core.hitsegment.list

import io.legado.app.core.hitsegment.context.ContextWindow

data class HitGroup(val chapterTitle: String, val hits: List<ContextWindow>)
