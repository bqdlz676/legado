package io.legado.app.ui.components.list

import android.graphics.ColorMatrixColorFilter
import android.view.MotionEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 漫画页族列表项。
 *
 * 归并自旧布局：`item_book_manga_page`（整页图片 + 加载 / 失败重试覆盖层）、
 * `item_book_manga_edge`（96dp 章节首尾提示横幅）。骨架：图面槽位 + 状态覆盖层。
 *
 * 图片管线：URL 经 [MangaGlideImage] 桥件接既有 Glide 通道（`BookCover.loadManga`），
 * 三态（加载中 / 已出图 / 失败重试）由行件内部状态闭环；位图不批量解码，
 * 预加载窗口沿用旧链 `RecyclerViewPreloader` 磁盘预热口径。
 */
enum class MangaPageState {
    LOADING,
    CONTENT,
    ERROR,
}

enum class MangaVariant {
    /** 整页漫画图（旧 `item_book_manga_page`）。 */
    PAGE,

    /** 章节首尾横幅（旧 `item_book_manga_edge`）。 */
    EDGE,
}

/**
 * @param imageUrl 页图地址；空 / null 时走桥件失败兜底，不崩。
 * @param imagePainter Compose 原生画笔备用槽位；URL 为空时用它出图。
 * @param state 外部固定态（截图 / 预览钉态用）；null 时由行件内部三态机闭环驱动。
 * @param progress 外部固定进度 0..100；null 时取内部进度。
 * @param edgeLabel 横幅文案（EDGE 用）。
 * @param variant 页 / 横幅变体。
 * @param transformation Glide 位图变换（旧链墨水屏 / 灰度变换，可空）。
 * @param colorFilter 旧链 ARGB 反色矩阵滤镜（可空）。
 * @param isHorizontal 是否横向翻页（对齐旧链缩放分支）。
 * @param isLastImage 是否本章末张图（对齐旧链末张高度规则）。
 * @param onRetry 失败重试：先本地重新请求图片，再回调宿主（旧壳重试整章由宿主另行裁决）。
 * @param onLongPressSave 长按图片回调，回传当前页 URL。
 * @param onDoubleTap 双击事件回调；缩放控制器由宿主列表挂载。
 */
@Composable
fun MangaPageRow(
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    imagePainter: Painter? = null,
    state: MangaPageState? = null,
    progress: Int? = null,
    edgeLabel: String? = null,
    variant: MangaVariant = MangaVariant.PAGE,
    transformation: BitmapTransformation? = null,
    colorFilter: ColorMatrixColorFilter? = null,
    isHorizontal: Boolean = false,
    isLastImage: Boolean = false,
    onRetry: () -> Unit = {},
    onLongPressSave: (String) -> Unit = {},
    onDoubleTap: (MotionEvent) -> Unit = {},
) {
    when (variant) {
        MangaVariant.PAGE -> MangaPage(
            imageUrl = imageUrl,
            imagePainter = imagePainter,
            overrideState = state,
            overrideProgress = progress,
            modifier = modifier,
            transformation = transformation,
            colorFilter = colorFilter,
            isHorizontal = isHorizontal,
            isLastImage = isLastImage,
            onRetry = onRetry,
            onLongPressSave = onLongPressSave,
            onDoubleTap = onDoubleTap,
        )

        MangaVariant.EDGE -> MangaEdge(
            label = edgeLabel.orEmpty(),
            modifier = modifier,
        )
    }
}

@Composable
private fun MangaPage(
    imageUrl: String?,
    imagePainter: Painter?,
    overrideState: MangaPageState?,
    overrideProgress: Int?,
    modifier: Modifier,
    transformation: BitmapTransformation?,
    colorFilter: ColorMatrixColorFilter?,
    isHorizontal: Boolean,
    isLastImage: Boolean,
    onRetry: () -> Unit,
    onLongPressSave: (String) -> Unit,
    onDoubleTap: (MotionEvent) -> Unit,
) {
    // 三态闭环：URL 变化（回收复用 / 切章）时复位到加载中；失败点重试后 nonce 自增重新请求。
    // URL 为空但带 Compose 画笔时直接出图，不挂加载覆盖层。
    var internalState by remember(imageUrl, imagePainter) {
        mutableStateOf(
            if (imageUrl.isNullOrBlank() && imagePainter != null) {
                MangaPageState.CONTENT
            } else {
                MangaPageState.LOADING
            },
        )
    }
    var internalProgress by remember(imageUrl) { mutableIntStateOf(0) }
    var retryNonce by remember { mutableIntStateOf(0) }

    val state = overrideState ?: internalState
    val progress = overrideProgress ?: internalProgress

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !imageUrl.isNullOrBlank() -> MangaGlideImage(
                imageUrl = imageUrl,
                retryNonce = retryNonce,
                transformation = transformation,
                colorFilter = colorFilter,
                isHorizontal = isHorizontal,
                isLastImage = isLastImage,
                onOutcome = { isError, pct ->
                    // 进度回调只刷新百分比，加载中保持 LOADING；100% 才落 CONTENT，失败落 ERROR。
                    internalState = when {
                        isError -> MangaPageState.ERROR
                        pct >= 100 -> MangaPageState.CONTENT
                        else -> MangaPageState.LOADING
                    }
                    internalProgress = pct
                },
                onLongPressSave = onLongPressSave,
                onDoubleTap = onDoubleTap,
                modifier = Modifier.fillMaxSize(),
            )

            imagePainter != null -> Image(
                painter = imagePainter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }

        when (state) {
            MangaPageState.LOADING -> LoadingOverlay(progress = progress)

            MangaPageState.ERROR -> RetryOverlay(
                onClick = {
                    retryNonce++
                    onRetry()
                },
            )

            MangaPageState.CONTENT -> Unit
        }
    }
}

/** 加载中覆盖层：金点 + 百分比；口径对齐旧 `fl_progress` 内 ProgressBar / TextView。 */
@Composable
private fun LoadingOverlay(progress: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(ComponentTokens.bgSurface, RoundedCornerShape(18.dp)),
        )
        BasicText(
            text = "$progress%",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
            ),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** 失败覆盖层：可点重试；点击先本地重新请求（nonce 自增），再回调宿主。 */
@Composable
private fun RetryOverlay(onClick: () -> Unit) {
    // J-7 通用触感：重试入口轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    BasicText(
        text = "重新加载",
        style = TextStyle(
            color = ComponentTokens.textSecondary,
            fontSize = 18.sp,
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
            textAlign = TextAlign.Center,
        ),
        modifier = Modifier
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onClick()
            })
            .padding(12.dp),
    )
}

@Composable
private fun MangaEdge(label: String, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(ComponentTokens.bgSurface),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color.White,
                fontSize = 15.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}
