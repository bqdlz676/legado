package io.legado.app.ui.widget.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 图片查看全屏面板（对应旧 `dialog_photo_view.xml`）。
 *
 * 旧链路口径（PhotoDialog.kt）：全屏缩放图片控件，茶玻遮罩压底；点按图片关闭。
 * 图片来源（缓存位图 / 本地书图片 / 网络封面）、Glide 加载与错误兜底全部归宿主；
 * 图片控件由宿主经 [content] 槽注入（既有缩放 PhotoView 走 AndroidView 承载）。
 *
 * 本组件形参只收关闭回调与内容槽，不持 Context / VM / SP / DAO / 位图。
 *
 * @param onDismiss 点按图片 / 遮罩关闭。
 * @param content 图片控件槽（宿主注入缩放视图）。
 */
@Composable
fun PhotoViewerPanel(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    // 当前皮肤色板：茶玻遮罩取皮肤 scrim 槽（自带 alpha）；缺省回落绢帛墨金，组件内不钉死浅色值。
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 茶玻遮罩：压暗整屏；点按图片 / 遮罩走 onDismiss，色值不写裸 hex。
            .background(Color(palette.scrim))
            .clickable(
                // 墨触手势源：不挂 Material ripple（indication = null），按压不另起涟漪。
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        content()
    }
}
