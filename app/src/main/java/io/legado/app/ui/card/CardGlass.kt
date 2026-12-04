package io.legado.app.ui.card

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 卡片磨砂玻璃材质（W-372 统一收口）。
 *
 * 为什么集中在本件：此前战役横卡 / 专题横条卡各自私有一套半透明底 + blur 判断，半径、透明度
 * 散落两处；基座其余卡片走纯色纸白。本件把「模糊能力判定 → 分级半透明底 → 可选暖金描边」
 * 收成一个入口，九张已接卡只经 [Modifier.cardGlass] 取材质，不再各自写 blur 参数。
 *
 * 三档降级（对齐阅读页 [io.legado.app.ui.book.read.ink.InkFrost] 既有惯例，禁止纯透明冒充磨砂）：
 *  - API 31（S）+ 非低端：[BlurEffect] 层模糊 + 半透明纸白；
 *  - API 26-30：无 RenderEffect，抬高清透度半透明底，细噪点由基座 [CardBase] 的纸纹颗粒叠层承担；
 *  - 低端档：近纯色纸白 0.94，不挂模糊与额外叠层，保帧预算；任何档位都不出现全透明 / 全黑 / 卡面看不清字。
 *
 * 性能口径：
 *  - 模糊半径 / 三档透明度全部回 [CardTokens]，列表内所有卡片复用同一组材质参数，不随卡数线性叠加；
 *  - [BlurEffect] 在 graphicsLayer 层块内构造，不进 composition 分配；帧绘制不新建位图；
 *  - 纸纹噪点仍走 [CardBase] 进程级位图缓存，滚动不重复解码。
 *
 * 边界说明：Android RenderEffect 模糊的是图层自身内容，并非截取背后背景做窗口级 backdrop blur；
 * 真正的背景截获模糊由窗口层统一 mediate，本件不伪造 backdrop 采样。
 */

/**
 * 低端档启发式：核数 <4 或 JVM 堆上限 <4GB 视为低端。规则与阅读页 InkSpec.heuristicLowSpec 同源；
 * 本地判定是为保持卡片包自洽，不反向依赖 read/ink 包。判定结果进程内缓存一次，档位运行期不变。
 */
private val lowSpec: Boolean by lazy { detectLowSpec() }

private fun detectLowSpec(): Boolean {
    val cores = Runtime.getRuntime().availableProcessors()
    val heapGb = Runtime.getRuntime().maxMemory() / 1024.0 / 1024.0 / 1024.0
    return cores.coerceAtLeast(0) < 4 || heapGb.coerceAtLeast(0.0) < 4.0
}

/**
 * 统一磨砂玻璃修饰符：裁剪圆角 → 条件 RenderEffect 模糊 → 分级半透明纸白底 → 可选暖金 1dp 描边。
 *
 * @param shape 卡片圆角外形，与基座同一 RoundedCornerShape；底色 / 描边 / 裁剪共用。
 * @param border 是否叠暖金 1dp 描边；默认关——基座常态靠阴影分层，带框变体由调用方显式开启。
 */
fun Modifier.cardGlass(shape: Shape, border: Boolean = false): Modifier {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val surfaceAlpha = when {
        lowSpec -> CardTokens.glassSurfaceAlphaLowSpec
        modern -> CardTokens.glassSurfaceAlphaModern
        else -> CardTokens.glassSurfaceAlphaLegacy
    }

    return this
        .then(
            if (modern && !lowSpec) {
                Modifier.graphicsLayer {
                    val radius = CardTokens.glassBlurRadiusDp.toPx()
                    renderEffect = BlurEffect(
                        radiusX = radius,
                        radiusY = radius,
                        edgeTreatment = TileMode.Clamp,
                    )
                }
            } else {
                Modifier
            },
        )
        // 分级半透明纸白：最暗处仍保住正文墨色对比，不铺实白块压过纸感。
        .background(CardTokens.cardPaper.copy(alpha = surfaceAlpha), shape)
        .then(
            if (border) {
                Modifier.border(CardTokens.glassBorderWidth, CardTokens.warmGold, shape)
            } else {
                Modifier
            },
        )
}
