package io.legado.app.ui.book.read.ink

/**
 * 图集浮层位图槽位的纯 JVM 裁决件（对账「imageSlot 可真正上屏」）。
 *
 * 职责边界：
 *  - 只裁决「当前槽该出图还是出占位」以及目标 ref / 去空白后的 src；不引用 View / Context /
 *    Bitmap / 加载器，不做网络 / 文件解码；
 *  - 位图解码 / 加载归既有 [ImageProvider] / [ImageLoader] 通道（见 [InkGalleryImageSlot]），
 *    本件不新造解码器、不改既有加载器口径；
 *  - 越界 / 空图集 / 空白 src 一律归类到对应兜底态，不抛异常、不返回悬空 ref。
 *
 * 三类兜底与 [InkSlotState] 一一对应：
 *  - 空图集（refs 为空）→ [InkSlotState.Empty]；
 *  - 索引越界（<0 或 ≥ refs.size）→ [InkSlotState.Out]；
 *  - 地址空白（src trim 后为空）→ [InkSlotState.Blank]；
 *  - 其余 → [InkSlotState.Ready]，交加载通道取图。
 */

/** 图集槽位态。 */
enum class InkSlotState {
    /** 图集 refs 为空：无可展示图片。 */
    Empty,

    /** 序号越界：状态机本应夹取在首末条，本件对未夹取 / 失效序号兜底归类。 */
    Out,

    /** 目标 ref 的 src 为空白：图片地址缺失。 */
    Blank,

    /** 可上屏：src 非空，交既有加载通道取位图。 */
    Ready,
}

/**
 * 槽位裁决结果。
 *
 * @param state 槽位态。
 * @param ref 目标图集引用；空图集 / 越界时为 `null`，空白 src 态保留原 ref 供文案追溯。
 * @param src 去空白后的图片地址；空图集 / 越界 / 空白 src 态为 `""`。
 */
data class InkGallerySlotTarget(
    val state: InkSlotState,
    val ref: InkImageRef?,
    val src: String,
)

object InkGallerySlotCore {

    /**
     * 按图集 refs 与当前序号裁决槽位目标。
     *
     * @param refs 图集引用列表（来自 `InkImageGalleryState.refs`）。
     * @param index 当前展示序号（来自 `InkImageGalleryState.index`）。
     */
    fun resolve(refs: List<InkImageRef>, index: Int): InkGallerySlotTarget {
        if (refs.isEmpty()) return InkGallerySlotTarget(InkSlotState.Empty, null, "")
        if (index < 0 || index >= refs.size) return InkGallerySlotTarget(InkSlotState.Out, null, "")
        val ref = refs[index]
        val src = ref.src.trim()
        if (src.isEmpty()) return InkGallerySlotTarget(InkSlotState.Blank, ref, "")
        return InkGallerySlotTarget(InkSlotState.Ready, ref, src)
    }

    /** src 是否可交加载通道（非空判定，与 [resolve] 的 Ready 口径一致）。 */
    fun displayable(src: String?): Boolean = !src.isNullOrBlank()
}
