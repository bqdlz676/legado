package io.legado.app.core.notesidebar.anchorline

/**
 * 引线锚定请求：一枚侧栏槽位要连到正文哪一行（不可变纯数据）。
 *
 * 为什么独立成件：请求只携带槽位序、身份与目标行中线位置，不携带避让后的落点；
 * 锚点解析内核只消费本件字段，纯 JVM 侧可单测。
 *
 * @param slotIndex 侧栏槽位序号（避让排序键；<0 为脏请求，内核剔除留痕）
 * @param noteId 注记身份 id；空白无法回显，内核剔除留痕
 * @param targetLineY 目标正文行中线 y 坐标（版心顶为 0，向下为正，单位与版面一致）
 */
data class LineAnchor(
    val slotIndex: Int,
    val noteId: String,
    val targetLineY: Float,
)
