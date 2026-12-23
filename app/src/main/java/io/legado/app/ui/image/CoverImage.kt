package io.legado.app.ui.image

import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import io.legado.app.help.config.AppConfig
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.ui.book.read.ink.InkFonts
// 为什么保留 ComponentTokens：圆角阶梯 cardRadius 仍走组件库尺寸契约，不随皮肤色板切换
import io.legado.app.ui.components.ComponentTokens
// 为什么引 LocalSkin：纸底/墨/金/次阶字色一律走当前皮肤色板，旧东方四色 token 整体退出，不再硬编码旧绢帛底色
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 落文 · 统一封面图片件（X65）。
 *
 * 三态口径（与规格一致，不留灰块）：
 *  - 加载中：素绢占位——纸色底 + 种子化极淡纤维细点 + 暖金细描边 / 淡金印章环；
 *  - 无图：封面地址空白 → 素绢底 + 「无封面」字样占位；
 *  - 失败：请求失败 → 素绢底 + 失败提示 + 点按重试（点按只触发重试，不冒泡到外层点击）；
 *  - 成功：Glide 通道位图直出（CENTER_CROP 铺满）。
 *
 * 加载通道：沿用既有 Glide 门面 [ImageLoader]，不新引图片库；本地文件 / content / data: /
 * 网络地址由门面内部判定。降采样口径：Glide 按目标 ImageView 布局尺寸解码，
 * [DownsampleStrategy.AT_LEAST]，位图不按整图进内存；列表快速滑动按稳定键绑定，
 * 复绑前比对地址未变不重发请求，不错位不错配。
 *
 * 本件持 Android 视图依赖，纯 JVM 不可测；状态裁决（三态切换）收敛在本件 Compose 层。
 */

/** 槽位状态：加载中 / 已成图 / 无图 / 失败可重试。 */
private enum class CoverSlot { Loading, Ready, Empty, Failed }

/** 复绑持有件：记录最近绑定的封面地址与重试序号，视图复用时不重复发请求。 */
private class CoverBindHolder(var url: String?, var tick: Int)

@Composable
fun CoverImage(
    coverUrl: String?,
    name: String? = null,
    author: String? = null,
    sourceOrigin: String? = null,
    modifier: Modifier = Modifier,
    // 圆角仍取组件库 cardRadius：封面比例与圆角口径不变，只换颜色来源
    shape: Shape = RoundedCornerShape(ComponentTokens.cardRadius),
    /** 无图态占位文案。 */
    noImageLabel: String = "无封面",
    /** 失败态标题文案。 */
    failedTitle: String = "封面加载失败",
    /** 失败态重试引导文案。 */
    retryLabel: String = "点按重试",
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    var slot by remember { mutableStateOf(CoverSlot.Loading) }
    var tick by remember { mutableStateOf(0) }
    val url = coverUrl?.takeIf { it.isNotBlank() }

    Box(modifier = modifier.clip(shape)) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    tag = CoverBindHolder(null, 0)
                    setOnClickListener { onClick?.invoke() }
                    setOnLongClickListener { onLongClick?.invoke(); true }
                }
            },
            update = { view ->
                val holder = view.tag as CoverBindHolder
                if (url == null) {
                    // 无图：清掉复用视图上残留的旧位图，落无图占位态。
                    view.setImageDrawable(null)
                    slot = CoverSlot.Empty
                    return@AndroidView
                }
                // 地址未变且重试序号未推进 → 复用已绑请求，不重发。
                if (holder.url == url && holder.tick == tick) return@AndroidView
                holder.url = url
                holder.tick = tick

                val context = view.context
                var options = RequestOptions()
                    .set(OkHttpModelLoader.loadOnlyWifiOption, AppConfig.loadCoverOnlyWifi)
                if (!sourceOrigin.isNullOrBlank()) {
                    options = options.set(OkHttpModelLoader.sourceOriginOption, sourceOrigin)
                }
                ImageLoader.load(context, url)
                    .apply(options)
                    // 降采样：按目标视图尺寸解码，AT_LEAST 保证铺满不超采；磁盘缓存走 AUTOMATIC。
                    .downsample(DownsampleStrategy.AT_LEAST)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .listener(object : RequestListener<Drawable> {
                        override fun onLoadFailed(
                            e: GlideException?,
                            model: Any?,
                            target: Target<Drawable>?,
                            isFirstResource: Boolean,
                        ): Boolean {
                            slot = CoverSlot.Failed
                            return false
                        }

                        override fun onResourceReady(
                            resource: Drawable,
                            model: Any,
                            target: Target<Drawable>?,
                            dataSource: DataSource,
                            isFirstResource: Boolean,
                        ): Boolean {
                            slot = CoverSlot.Ready
                            return false
                        }
                    })
                    // B-15：封面就绪 250ms 淡入交叉叠化，避免下载图硬切弹入；缺图 / 失败态由槽位自隐。
                    .transition(DrawableTransitionOptions.withCrossFade(250))
                    .centerCrop()
                    .into(view)
            },
            modifier = Modifier.fillMaxSize(),
        )

        when (slot) {
            CoverSlot.Loading -> SilkSurface(seedText = url ?: name ?: "silk")
            CoverSlot.Empty -> SilkSurface(seedText = url ?: name ?: "silk", label = noImageLabel)
            CoverSlot.Failed -> SilkSurface(
                seedText = url ?: name ?: "silk",
                title = failedTitle,
                hint = retryLabel,
                onRetry = { tick++ },
            )
            CoverSlot.Ready -> Unit
        }
    }
}

/**
 * 素绢占位面：纸色底 + 种子化纤维细点 + 淡金印章环；可叠加单行 / 双行文案与重试回调。
 *
 * @param label 居中主文案（无图态）。
 * @param title 失败态标题；与 [hint] 同显时上行标题、下行引导。
 * @param hint 失败态重试引导；[onRetry] 非空时整面可点按触发重试。
 */
@Composable
private fun SilkSurface(
    seedText: String,
    label: String? = null,
    title: String? = null,
    hint: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    // 为什么从 LocalSkin 取色：封面是书架/详情/搜索/目录多屏共用的大面积件，颜色必须随皮肤切换，不能锁死旧绢帛四色
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 纸底取 paperBase：对应旧绢帛底，占位/失败态保底纸面；不允许退化成裸纯色块
            .background(Color(palette.paperBase))
            // 为什么挂无涟漪：失败态重试只做墨触点按，按落文契约不挂 Material ripple；interactionSource 自存一份、indication 置空，使能/禁用口径与原 plain clickable 一致
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = onRetry != null,
                onClick = { onRetry?.invoke() },
            )
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // 种子化 xorshift：纤维点位置确定性生成，滚动 / 重组不漂移；初值零值兜底为 1，避免退化解。
            var state = seedText.hashCode().toLong().let { if (it == 0L) 1L else it }
            fun nextLong(): Long {
                state = state xor (state shl 13)
                state = state xor (state shr 7)
                state = state xor (state shl 17)
                return state
            }
            repeat(26) {
                val x = (nextLong().ushr(1).toDouble() / Long.MAX_VALUE) * size.width
                val y = (nextLong().ushr(1).toDouble() / Long.MAX_VALUE) * size.height
                drawCircle(
                    // 纤维细点取 ink1（最深墨阶），保留旧 3.5% 淡墨透明度；alpha 不动以免纤维观感变重
                    color = Color(palette.ink1).copy(alpha = 0.035f),
                    radius = 0.6f + (nextLong().ushr(1).toFloat() / Long.MAX_VALUE.toFloat()) * 0.9f,
                    center = Offset(x.toFloat(), y.toFloat()),
                )
            }
            // 淡金印章环：无封面 / 失败态的印章式兜底，描边不填充。
            val ringRadius = size.minDimension * 0.30f
            drawCircle(
                // 印章环取 gold2（主暖金描边阶，贴近旧契约暖金），保留旧 12% 淡金透明度；只描边不填充
                color = Color(palette.gold2).copy(alpha = 0.12f),
                radius = ringRadius,
                center = Offset(size.width / 2f, size.height * 0.42f),
                style = Stroke(width = 1.2f),
            )
        }

        val primary = title ?: label
        if (primary != null) {
            androidx.compose.foundation.text.BasicText(
                text = primary,
                style = TextStyle(
                    // 占位/标题次阶字取 textSecondary：随皮肤明暗自适应，替代旧 mutedSoft 柔次阶墨
                    color = Color(palette.textSecondary),
                    fontSize = if (title != null) 12.sp else 13.sp,
                    fontFamily = InkFonts.composeFamily,
                    fontWeight = FontWeight.Normal,
                ),
            )
        }
        if (hint != null) {
            androidx.compose.foundation.text.BasicText(
                text = hint,
                style = TextStyle(
                    // 重试引导金句取 gold2（与印章环同主暖金阶），替代旧 gold 暖金前景
                    color = Color(palette.gold2),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
