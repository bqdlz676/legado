package io.legado.app.ui.components.material

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 磨砂毛玻璃材质（三屏 / 卡片 / 阅读页气泡之外的公共悬浮面统一入口）。
 *
 * 取色口径：底色 / 暖染 / 描边全部经 [LocalSkin.current] 当前皮肤色板槽位取色，不再钉旧静态色板；
 * 换肤触发重组，分层底色随当前皮肤走。材质档位（模糊半径 / 暖染 alpha / 受光 alpha / 噪点 alpha）
 * 收口皮肤材质档与同包 [MaterialTokens]，本件不内联裸色值。
 *
 * 三层口径：
 *  1. 真模糊：API 31（S）及以上挂 [Modifier.blur] 高斯层模糊；旧版本 / 低端档位不挂模糊层，
 *     由分层半透底色 + 种子颗粒叠层兜底，不用一块不透明纯色冒充磨砂。
 *  2. 分层底色：浮起面板纸底（`palette.paperRaised`）+ 暖金暖染（`palette.gold1`）+ 顶部受光渐变，三层
 *     半透叠加，避免单层平涂的塑料感。
 *  3. 颗粒：[PaperGrain] 种子化噪点叠层，雾面质感。
 *
 * 〔EF 核查 · 模糊对象口径〕Android 公共 API 没有「按视图读取背后已合成像素」的 backdrop 通道：
 *  - Compose 官方模糊文档明确：`Modifier.blur` 模糊的是该 composable 自己画出的内容（图片 / 文字 /
 *    形状 / 子 composable），称 surface / layer blur，与 backdrop blur（模糊画在 composable 背后
 *    的内容）是两回事；
 *  - [android.graphics.RenderEffect] `createBlurEffect` 不传 inputEffect 时，只模糊安装它的
 *    RenderNode 上发出的绘制命令，即本层自身；
 *  - 窗口级模糊（`Window.setBackgroundBlurRadius` / `blurBehindRadius`）作用于整个窗口后方，
 *    不是同窗口内某个兄弟视图的背板。
 * 因此本件提供两条路径：
 *  - [BackdropFrostPanel]：显式 `backdrop` 槽，模糊对象是背景副本像素（背景采样层 → 毛玻璃叠层
 *    → 锐利前景，层序对齐 core `FrostedBlurSpecContract.BlurLayerRole`）；背景槽只放无状态声明式
 *    装饰（色条 / 渐变 / 静态图），不持有手势与滚动状态。
 *  - [frostMaterial] / [FrostPanel]：旧 surface 路径，模糊本层 wash；面板前景已拆到独立图层保持
 *    锐利，但它拿不到面板之外兄弟层的背板像素，属近似磨砂，不伪造背后采样。
 *
 * 快照降级：Paparazzi / layoutlib 静态渲染不执行 RenderEffect 高斯模糊，帧内模糊层不生效；
 * 此时分层半透底色 + 颗粒等效方案仍在，磨砂观感在帧内成立（见回执「帧说明」）。
 */
object FrostMaterial {

    /** 当前系统是否具备层模糊能力（API 31+）；版本判断收口此处，避免各屏写成不同比较式。 */
    fun supportsBlur(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.S

    /** 三屏统一模糊半径：取当前皮肤材质档 `material.blurRadius`（dp 语义），负值夹 0 保底；不再钉旧静态色板的固定 12dp。 */
    // LocalSkin 是 CompositionLocal，读它必须发生在组合期，故 getter 标 @Composable；默认参数里用同样合法（与 MaterialTheme.colors 同款写法）。
    val blurRadius: Dp @Composable get() = LocalSkin.current.material.blurRadius.coerceAtLeast(0f).dp
}

/**
 * 磨砂分层底色：浮起面板纸底 + 暖金暖染 + 顶部受光渐变；不含模糊层与颗粒，供修饰链拼装。
 */
// 内层读 palette 属组合期求值，修饰链工厂因此必须是 @Composable；调用点均在组合期内。
@Composable
private fun Modifier.frostBase(shape: Shape): Modifier {
    // 皮肤色板组合期读一次：LocalSkin 缺省回落绢帛墨金、未提供皮肤不抛异常；只读一次，不进绘制回调。
    val palette = LocalSkin.current.palette
    return this
        // 第一层浮起纸底：取色槽 paperRaised（浮起面板面），承担原绢帛半透底的保底 tint 职责。
        .background(Color(palette.paperRaised), shape)
        // 第二层暖金暖染：取色槽 gold1（浅金暖染基准）；暖染 alpha 档位 FROST_WASH_ALPHA 原样保留。
        .background(Color(palette.gold1).copy(alpha = MaterialTokens.FROST_WASH_ALPHA), shape)
        // 第三层顶部受光：中性白 6% 渐变到透明；色板暂无中性高光槽，白保留平台常量，受光 alpha 档位 FROST_SHEEN_ALPHA 原样保留。
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = MaterialTokens.FROST_SHEEN_ALPHA),
                    Color.Transparent,
                ),
            ),
            shape,
        )
}

/**
 * 磨砂修饰链：圆角裁剪 + 真高斯模糊（API 31+）+ 分层底色。
 *
 * 注意（EF）：本修饰挂在自身图层上，模糊对象是本层 wash 与经本层绘制的子内容；需要「背景被
 * 柔化透出、前景文字锐利」的背板场景，改用 [BackdropFrostPanel]，不要在本修饰上叠前景内容后
 * 指望背板被模糊。
 *
 * @param shape 面板圆角。
 * @param radius 模糊半径，默认三屏统一档；变体不得另传私有值，真要分档先在皮肤材质档 / [MaterialTokens] 立档。
 * @param enabled 低端机传 false 不挂模糊层，底色由分层半透 + 颗粒保底，保帧预算。
 */
@Composable
fun Modifier.frostMaterial(
    shape: Shape,
    radius: Dp = FrostMaterial.blurRadius,
    enabled: Boolean = true,
): Modifier = this
    .clip(shape)
    .then(
        if (enabled && FrostMaterial.supportsBlur()) {
            // 真高斯模糊层：边缘 Unbounded，半径取统一档；低端 / 旧版本由分层底色兜底。
            Modifier.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
        } else {
            Modifier
        },
    )
    .frostBase(shape)

/**
 * 背板磨砂面板：背景副本采样模糊 + 分层半透叠层 + 锐利前景。
 *
 * 层序（自下而上，对齐 core `FrostedBlurSpecContract.BlurLayerRole`）：
 *  1. 背景采样层：`backdrop` 槽内容裁剪到面板形状，API 31+ 在此副本上挂真高斯——模糊对象是
 *     背景像素，不是面板 wash，也不是前景内容；
 *  2. 毛玻璃叠层：[frostBase] 分层半透底 + [PaperGrain] 颗粒 + 暖金描边；
 *  3. 前景内容：独立图层，不进模糊层，文字 / 图标保持锐利。
 *
 * 口径边界：`backdrop` 是面板组合内自带的背景声明式副本（做法 B：背景内容复制一份到模糊层下，
 * 视觉等价）；它不读取面板之外由调用方兄弟层合成的实时背板像素——Android 公共 API 无此通道，
 * 父层级 `View.draw(Canvas)` 离屏截获需每帧整树遍历并耦合父层失效，本批不采用，留观察项。
 * 背景槽只放无状态装饰（色条 / 渐变 / 静态图案）；含滚动 / 手势 / 动画状态的背景不要复制进槽，
 * 否则双份组合会各自维护状态。
 *
 * @param backdrop 被采样模糊的背景副本槽（无状态声明式装饰）。
 * @param modifier 外层修饰。
 * @param shape 面板圆角，默认组件库 sheet 圆角。
 * @param radius 背景副本模糊半径，默认三屏统一档。
 * @param enabled 低端机传 false 不挂模糊层，叠层半透 + 颗粒保底。
 * @param content 磨砂面之上的锐利内容槽。
 */
@Composable
fun BackdropFrostPanel(
    backdrop: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ComponentTokens.sheetRadius),
    radius: Dp = FrostMaterial.blurRadius,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 皮肤色板组合期读一次：描边槽随当前皮肤走；不进绘制回调。
    val palette = LocalSkin.current.palette
    Box(modifier = modifier) {
        // 背景采样层：高斯只作用于这份背景副本。
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .then(
                    if (enabled && FrostMaterial.supportsBlur()) {
                        Modifier.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    } else {
                        Modifier
                    },
                ),
        ) {
            backdrop()
        }
        // 毛玻璃叠层 + 前景：前景独立图层，不被模糊层带走。
        Box(
            Modifier
                .matchParentSize()
                .frostBase(shape)
                // 颗粒叠层：噪点 alpha 档位 FROST_GRAIN_ALPHA 原样保留，不减弱雾面强度。
                .paperGrain(alpha = MaterialTokens.FROST_GRAIN_ALPHA)
                // 暖金描边：取色槽 strokeHairline（细线金描边），描边宽度 1dp 原样保留。
                .border(1.dp, Color(palette.strokeHairline), shape),
        ) {
            content()
        }
    }
}

/**
 * 磨砂面板盒：圆角 + 分层底色 + 颗粒 + 暖金描边；背景为调用方在盒外合成的既有背板（surface
 * 路径，近似磨砂），前景内容拆到独立图层保持锐利。
 *
 * 需要背景副本被真高斯柔化的背板场景，用 [BackdropFrostPanel]。
 *
 * 形参只有配置（modifier / shape / enabled）与内容槽，不带交互回调。
 *
 * @param shape 面板圆角，默认组件库 sheet 圆角。
 * @param enabled 是否挂模糊层（低端机可关）。
 */
@Composable
fun FrostPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ComponentTokens.sheetRadius),
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 皮肤色板组合期读一次：描边槽随当前皮肤走；不进绘制回调。
    val palette = LocalSkin.current.palette
    Box(modifier = modifier) {
        Box(
            Modifier
                .matchParentSize()
                .frostMaterial(shape = shape, enabled = enabled)
                // 颗粒叠层：噪点 alpha 档位 FROST_GRAIN_ALPHA 原样保留。
                .paperGrain(alpha = MaterialTokens.FROST_GRAIN_ALPHA)
                // 暖金描边：取色槽 strokeHairline（细线金描边），描边宽度 1dp 原样保留。
                .border(1.dp, Color(palette.strokeHairline), shape),
        )
        Box(Modifier.matchParentSize()) {
            content()
        }
    }
}
