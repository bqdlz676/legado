package io.legado.app.core.shelf.arrange.move

/**
 * 批量移动分组 · 常量档（纯 JVM，零 Android / ui / 时间 / 随机 / IO 依赖）。
 *
 * 为什么集中在本件：兜底目标组名是移动口径的唯一文案来源，集中一处便于单测反例回源；
 * 本件只载不可变文案，不做移动演算、不读系统钟（时间戳由 [ArrangeMoveMover.move] 的 nowMs 注入）。
 */
object ArrangeMoveConstants {

    /**
     * 空白目标组名兜底：目标名为纯空白时归入此名。
     * 为什么必须兜底：空串目标不能作组键，留空名会把书移进无键壳，后续回取不到。
     */
    const val FALLBACK_GROUP_NAME: String = "未分组"
}
