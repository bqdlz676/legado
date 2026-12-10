// 上下文窗口：把一段命中连同前后文切片打包，供列表层统一渲染与省略号处理
package io.legado.app.core.hitsegment.context

import io.legado.app.core.hitsegment.find.HitRange

data class ContextWindow(
    val range: HitRange,
    val prefix: String,
    val hit: String,
    val suffix: String
)
