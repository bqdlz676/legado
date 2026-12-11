package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 整章图集全屏浮层状态机（对账 I-3、E-8）。
 *
 * 口径回源旧面：
 *  - 旧 `PhotoDialog` 为单图弹层，内存缓存 → 本地书源文件 → 网络加载三级回退；
 *  - `PhotoView` 以矩阵捏合缩放 / 拖动；章内图片集合由排版层 `srcList` 收集。
 *
 * 本件承接图集引用列表、当前序号、缩放态与前后翻页夹取；位图解码 / 加载仍走既有
 * `ImageProvider` / 图片加载通道，不在浮层内新造解码器。浮层为 ink 面内 Compose 覆盖层，
 * **不新建平行 Activity**。
 *
 * 不变式：空图集 → 关闭态；翻页越界夹取在首 / 末条；缩放倍率夹取在 [MIN_SCALE]..[MAX_SCALE]；
 * 状态改写只经本件公开方法，外部不直接改 `index` / `scale`。
 */

/** 图集引用：图片 src + 可选图注（标题 / 说明）。 */
data class InkImageRef(
    val src: String,
    val caption: String = "",
)

class InkImageGalleryState(
    initial: List<InkImageRef> = emptyList(),
    initialIndex: Int = 0,
) {
    /** 当前图集引用列表；空列表表示无图集。 */
    var refs by mutableStateOf(initial)
        private set

    /** 当前展示序号，夹取在 `0..refs.lastIndex`。 */
    var index by mutableStateOf(clampIndex(initialIndex, initial))
        private set

    /** 浮层是否可见。 */
    var visible by mutableStateOf(initial.isNotEmpty())
        private set

    /** 当前缩放倍率；翻页后复位为 1。 */
    var scale by mutableStateOf(1f)
        private set

    /** 当前展示序号（只读视图；改写仍走 [open] / [next] / [prev]）。 */
    val position: Int get() = index

    /** 当前条目；空图集 / 越界返回 `null`。 */
    val current: InkImageRef? get() = refs.getOrNull(index)

    /** 是否还有下一张。 */
    val hasNext: Boolean get() = refs.isNotEmpty() && index < refs.lastIndex

    /** 是否还有上一张。 */
    val hasPrev: Boolean get() = refs.isNotEmpty() && index > 0

    /** 打开图集；空列表直接落关闭态，不保留悬空序号。 */
    fun open(refs: List<InkImageRef>, index: Int = 0) {
        this.refs = refs
        this.index = clampIndex(index, refs)
        this.scale = 1f
        visible = refs.isNotEmpty()
    }

    /** 关闭浮层并清空图集引用。 */
    fun close() {
        visible = false
        refs = emptyList()
        index = 0
        scale = 1f
    }

    /** 翻到下一张；已到末张返回 `false`，序号不变。 */
    fun next(): Boolean {
        if (!hasNext) return false
        index += 1
        scale = 1f
        return true
    }

    /** 翻到上一张；已到首张返回 `false`，序号不变。 */
    fun prev(): Boolean {
        if (!hasPrev) return false
        index -= 1
        scale = 1f
        return true
    }

    /** 设置缩放倍率；越界夹取，不接受负倍率。 */
    fun zoomTo(scale: Float) {
        this.scale = scale.coerceIn(MIN_SCALE, MAX_SCALE)
    }

    private fun clampIndex(index: Int, list: List<InkImageRef>): Int =
        index.coerceIn(0, (list.size - 1).coerceAtLeast(0))

    companion object {
        /** 缩放倍率下限。 */
        const val MIN_SCALE = 1f

        /** 缩放倍率上限，对齐旧 `PhotoView.MAX_SCALE` 口径。 */
        const val MAX_SCALE = 3f
    }
}

/**
 * 图集全屏浮层（ink 面内覆盖层，不拉起新 Activity）。
 *
 * 位图渲染由宿主通过 [imageSlot] 灌入既有图片查看通道；本浮层只承担封面尺寸、图注与
 * 关闭 / 前后翻页控制。点击浮层空白不默认关闭，避免误触退出；关闭走关闭按钮或返回通道。
 */
@Composable
fun InkImageGalleryOverlay(
    state: InkImageGalleryState,
    onDismiss: () -> Unit,
    imageSlot: @Composable (InkImageRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.visible) return
    val current = state.current ?: return
    Box(modifier = modifier.fillMaxSize()) {
        imageSlot(current)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            InkButton(
                text = "上一张",
                onClick = { state.prev() },
                variant = InkButtonVariant.GHOST,
                enabled = state.hasPrev,
            )
            BasicText(
                text = current.caption.ifBlank { "${state.index + 1}/${state.refs.size}" },
                style = androidx.compose.ui.text.TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                ),
            )
            InkButton(
                text = "下一张",
                onClick = { state.next() },
                variant = InkButtonVariant.GHOST,
                enabled = state.hasNext,
            )
            InkButton(
                text = "关闭",
                onClick = onDismiss,
                variant = InkButtonVariant.GHOST,
            )
        }
    }
}
