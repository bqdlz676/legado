package io.legado.app.core.headinglevel.style

// 标题样式数值：层级到字号比/字距/分隔线的纯数据载体，不含绘制逻辑，便于主题替换与单测断言
data class HeadingStyle(
    val level: Int,           // 对应目录层级 1..4，越界值在样式表入口已夹紧
    val sizeRatio: Float,    // 相对正文字号的倍数，层级越浅倍数越大
    val letterSpacing: Float, // 标题字距系数，层级越浅字距越宽以增强仪式感
    val divider: Boolean     // 是否在标题下方绘制分隔线
)
