package io.legado.app.core.fontfallback.chain

// 字体回退候选：纯内存数值模型，不触碰磁盘、不解析真实字体文件。
data class FontCandidate(
    val name: String,       // 字体显示名，同时作为三级兜底排序键，保证任意两候选可全序比较
    val weight: Int,        // 字重（如 400 常规 / 700 粗体），与目标字重差值越小越优先
    val priority: Int,      // 同字重差时的次级排序键，数值越小越靠前选用
    val coverage: Set<Int>  // 该字体可渲染的码点集合；纯内存集合，不含字体资源引用
)
