package io.legado.app.ui.map.sandbox

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * 沙盘 GOTY 候选 A 四层氛围叠加（绢帛纸纹 / 大气雾 / 等高线 / 墨爆粒子）。
 *
 * 为什么只出 DrawScope 扩展：本层只负责把已落盘的纯 JVM 零件（颜色 token、大气衰减、
 * 等高线几何、墨爆曲线）画到画布上，不持有场景、不绑渲染壳；坐标 / 深度 / 粒子参数全部
 * 由调用方以原始类型传入，不引用既有渲染壳内部的任何类与符号。
 *
 * 颜色铁律：色值只取自 [SandboxTokens] 与其 [ColorMath] 派生，以及 [SandboxContourLayer]
 * 的分层档色出口；本文件不写任何十六进制。
 */

// ─────────────────────────── 绢帛纸纹常数 ───────────────────────────

/** 竖线条数：24 条等距经线，模拟绢帛织纹竖向纱缕。 */
private const val WASH_VERTICAL: Int = 24

/** 横线条数：12 条等距纬线，与经线交错成细密织物底。 */
private const val WASH_HORIZONTAL: Int = 12

/** 织纹线宽（px）：发丝细线，只在底面上浮一层肌理。 */
private const val WASH_LINE_PX: Float = 1f

/** intensity 取 0 时的织纹 alpha 下限。 */
private const val WASH_ALPHA_MIN: Float = 0.05f

/** intensity 取 1 时的织纹 alpha 上限。 */
private const val WASH_ALPHA_MAX: Float = 0.09f

/** lighten 靠拢比例：bgPage 已是调色板最亮纸白，此值固定派生档位，便于后续微调色调。 */
private const val WASH_TONE_T: Float = 0.12f

/** 绢帛织纹色（顶层算定一次；原实现每帧每调用都重新 lighten）。 */
private val WASH_COLOR: Color = Color(ColorMath.lighten(SandboxTokens.bgPage, SandboxTokens.bgPage, WASH_TONE_T))

// ─────────────────────────── 大气雾常数 ───────────────────────────

/** 雾带分段数：12~16 段之间取 14 段等高等宽矩形叠加，模拟垂直渐变而不用画笔渐变。 */
private const val HAZE_SEGMENTS: Int = 14

/** 雾色（顶层缓存一次：hazeColor 本身只是 token 常量，原实现每帧重复包 Color）。 */
private val HAZE_COLOR: Color = Color(SandboxAtmosphere.hazeColor())

// ─────────────────────────── 等高线常数 ───────────────────────────

/** 每升一档的线宽增量系数：0 档 1.0×，其余 1.0 + 0.25×levelIndex。 */
private const val CONTOUR_LEVEL_WIDTH_STEP: Float = 0.25f

/** 每升一档的 alpha 衰减倍率：档间逐档变淡。 */
private const val CONTOUR_ALPHA_DECAY: Float = 0.85f

/** 等高线 alpha 地板：最低不低于基准 alpha 的 40%，避免高线消失成空白。 */
private const val CONTOUR_ALPHA_FLOOR: Float = 0.40f

/** 等高线 alpha 衰减查表：档位非负整数，原实现每段每帧调 Math.pow；超出表长才回退现算。 */
private val CONTOUR_DECAY_TABLE: FloatArray =
    FloatArray(64) { Math.pow(CONTOUR_ALPHA_DECAY.toDouble(), it.toDouble()).toFloat() }

// ─────────────────────────── 墨爆粒子常数 ───────────────────────────

/** 墨芯层半径系数：同一进度下墨芯最实最小。 */
private const val INK_CORE_SCALE: Float = 1.0f

/** 墨晕层半径系数：外扩一层半，墨色向纸面渗开。 */
private const val INK_HALO_SCALE: Float = 1.6f

/** 墨雾层半径系数：最外层最散，留雾感余光。 */
private const val INK_MIST_SCALE: Float = 2.4f

/** 横向抖动倍率：sample.jitter 再乘此系数落到屏上，纵向不偏移以免墨点垂直拖尾。 */
private const val INK_JITTER_X: Float = 0.6f

/** 墨晕混色比例：textPrimary 向 bgPage 混 0.35。 */
private const val INK_HALO_MIX: Float = 0.35f

/** 墨雾混色比例：textPrimary 向 bgPage 混 0.6，最淡最虚。 */
private const val INK_MIST_MIX: Float = 0.6f

/** 墨晕派生色（模块初始化一次算定，不在循环内重复混色）。 */
private val INK_HALO_LONG: Long =
    ColorMath.mix(SandboxTokens.textPrimary, SandboxTokens.bgPage, INK_HALO_MIX)

/** 墨雾派生色（同上，顶层缓存一份）。 */
private val INK_MIST_LONG: Long =
    ColorMath.mix(SandboxTokens.textPrimary, SandboxTokens.bgPage, INK_MIST_MIX)

/**
 * 绢帛纸纹：24 竖线 + 12 横线等距织纹，叠在绢帛底上模拟织物肌理。
 *
 * 为什么零随机：静态纹理每帧抖动会变成噪点闪烁，所以线位由序号等分算出、同输入同输出；
 * intensity <= 0 直接不画，把底面完整让给地形。
 */
fun DrawScope.drawSandboxPaperWash(intensity: Float = 1f) {
    // 非有限入参按不画处理：NaN / Infinity 进坐标或 alpha 会让整帧画布崩成空白，比不画更糟
    if (!intensity.isFinite()) return
    if (intensity <= 0f) return

    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val k = intensity.coerceIn(0f, 1f)
    // bgPage 经 lighten 派生；调色板无更白 token，靠拢目标仍取 bgPage，不另造色值
    val washColor = WASH_COLOR
    val washAlpha = (WASH_ALPHA_MIN + (WASH_ALPHA_MAX - WASH_ALPHA_MIN) * k).coerceIn(0f, 1f)

    // 竖线：序号在 1..N 之间等分，两端留边不压画布边缘
    for (i in 1..WASH_VERTICAL) {
        val x = w * i / (WASH_VERTICAL + 1)
        drawLine(
            color = washColor,
            start = Offset(x, 0f),
            end = Offset(x, h),
            strokeWidth = WASH_LINE_PX,
            alpha = washAlpha,
        )
    }
    // 横线：与经线同口径等分，交织成细密织物底
    for (j in 1..WASH_HORIZONTAL) {
        val y = h * j / (WASH_HORIZONTAL + 1)
        drawLine(
            color = washColor,
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = WASH_LINE_PX,
            alpha = washAlpha,
        )
    }
}

/**
 * 大气雾：自上而下 14 段等高等宽矩形叠加，逐段按深度取雾浓度。
 *
 * 为什么分段模拟渐变：不走画笔渐变 API，保持本层只用基础 draw API；
 * 段深在 [near, far] 间线性插值，雾浓度交 [SandboxAtmosphere.fogFactor] 套 smoothstep。
 * 上下边界相等或反序就互换；都为 0 时用默认视距兜底，调用方还没接视距也有确定画面。
 */
fun DrawScope.drawSandboxHaze(
    depthTopUnits: Double,
    depthBottomUnits: Double,
    strength: Float = 1f,
) {
    // 非有限入参一律不画：脏深度不得把雾染成 NaN 或数值炸开
    if (!depthTopUnits.isFinite() || !depthBottomUnits.isFinite()) return
    if (!strength.isFinite() || strength <= 0f) return

    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    var near = depthTopUnits
    var far = depthBottomUnits
    // 两边都为 0：调用方尚未接视距，回落到默认起雾距离与最远相机距离
    if (near == 0.0 && far == 0.0) {
        near = SandboxConfig.FOG_START_UNITS
        far = SandboxConfig.CAMERA_MAX_DISTANCE
    }
    // 反序或相等：互换保证 far >= near，避免零宽度区间算出无定义值
    if (far < near) {
        val tmp = near
        near = far
        far = tmp
    }

    val hazeColor = HAZE_COLOR
    val segH = h / HAZE_SEGMENTS

    for (i in 0 until HAZE_SEGMENTS) {
        // 段中点深度：近边界 → 远边界线性归一，送大气层取雾浓度
        val mid = (i + 0.5) / HAZE_SEGMENTS
        val depth = near + (far - near) * mid
        val fog = SandboxAtmosphere.fogFactor(depth, near, far)
        val alpha = (fog * strength).coerceIn(0f, 1f)
        if (alpha <= 0f) continue

        val top = i * segH
        drawRect(
            color = hazeColor,
            topLeft = Offset(0f, top),
            size = Size(w, segH),
            alpha = alpha,
        )
    }
}

/**
 * 等高线（贴地投影重载）：归一 (x, y) 先映射回网格局部 km 域、双线性取高程，再按 [rig]
 * 投影上屏。与 [drawSandboxTerrain] 共用同一 [SandboxRigProjection] 口径——yaw / tilt /
 * 平移 / 距离变化时等高线贴住坡面隆起，不再把归一坐标直乘画布尺寸（旧重载只配平面绢底示意）。
 *
 * 坐标口径：[ContourSegment] 的 x 沿列西→东、y 沿行北→南；网格顶点 east/north 是局部 km
 * （以 focus 为原点），不是经纬度。投影器每帧只构造一次；循环内只做标量插值，不新建集合。
 * 档色按段中点高程走 [SandboxContourLayer.bandColor] 分层设色；峰值网格拿不到有效高程时
 * 回落墨色 token，线宽 / alpha 分级仍按 levelIndex 原逻辑。
 *
 * @param mesh 地形网格；vertices 行优先，行 0 北缘、列 0 西缘
 * @param rig 相机姿态镜像（yaw / tilt / distance / pan）
 */
internal fun DrawScope.drawSandboxContours(
    segments: List<ContourSegment>,
    mesh: SandboxTerrainMesh,
    rig: CameraRig,
    strokeWidthPx: Float = 1f,
    alpha: Float = 0.22f,
    scratch: SandboxRenderScratch? = null,
) {
    if (segments.isEmpty()) return
    if (!strokeWidthPx.isFinite() || !alpha.isFinite()) return
    if (strokeWidthPx <= 0f || alpha <= 0f) return

    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val cols = mesh.cols
    val rows = mesh.rows
    val verts = mesh.vertices
    // 空网格 / 维度不足：没有可贴的地表，宁可不出线也不画浮空线段
    if (cols < 2 || rows < 2 || verts.isEmpty()) return

    val proj = SandboxRigProjection(w, h, rig)
    // 角点 km 锚：列 0 西缘 / 列 cols-1 东缘；行 0 北缘 / 行 rows-1 南缘。
    val westEast = verts[0].east
    val eastEast = verts[cols - 1].east
    val northNorth = verts[0].north
    val southNorth = verts[(rows - 1) * cols].north

    // 全网格高程峰值：网格上 lazy 一次算定（原实现每帧遍历全部顶点）；bandColor 按海拔归一到 0..1 取档色。
    val maxUp = mesh.peakUp
    // 全平 / 脏网格拿不到有效峰值时回落墨色 token：bandColor 在 maxElevation<=0 时回
    // bgSurface，贴在同色地形上会整条隐没，故本层自己兜底保住低地形示意线可见。
    val bandValid = maxUp.isFinite() && maxUp > 0.0
    val fallbackColor = Color(SandboxTokens.textPrimary)
    val floorAlpha = (alpha * CONTOUR_ALPHA_FLOOR).coerceIn(0f, 1f)

    // 暂存器惰性复用：调用方（Screen）持有一份跨帧传入；测试/其他调用方未传时本次调用内复用。
    val s = scratch ?: SandboxRenderScratch()
    val buf0 = s.contourBufA
    val buf1 = s.contourBufB
    val outUp = s.contourUp

    for (seg in segments) {
        // 段内坐标非有限：跳过该段，脏几何不许画出乱线
        if (!seg.x0.isFinite() || !seg.y0.isFinite() ||
            !seg.x1.isFinite() || !seg.y1.isFinite()
        ) continue

        // 段两端双线性高程与投影一次算出：up 经预分配 out 回传；结果写进原始类型载体，不 new 对象。
        if (!projectContourPoint(
                seg.x0, seg.y0, cols, rows, verts,
                westEast, eastEast, northNorth, southNorth, proj, buf0, outUp, 0,
            )
        ) continue
        if (!projectContourPoint(
                seg.x1, seg.y1, cols, rows, verts,
                westEast, eastEast, northNorth, southNorth, proj, buf1, outUp, 1,
            )
        ) continue
        val up0 = outUp[0]
        val up1 = outUp[1]

        val level = seg.levelIndex.coerceAtLeast(0)
        // 0 档基准 1.0×；其余档线宽随 levelIndex 递增
        val levelScale = if (level == 0) 1f else 1f + CONTOUR_LEVEL_WIDTH_STEP * level
        val width = (strokeWidthPx * levelScale).coerceAtLeast(0f)
        // 每升一档 alpha ×0.85，地板为基准 alpha 的 40%；档位查表，超表长才现算
        val decay = if (level < CONTOUR_DECAY_TABLE.size) {
            CONTOUR_DECAY_TABLE[level]
        } else {
            Math.pow(CONTOUR_ALPHA_DECAY.toDouble(), level.toDouble()).toFloat()
        }
        val levelAlpha = (alpha * decay).coerceAtLeast(floorAlpha).coerceIn(0f, 1f)

        if (width <= 0f || levelAlpha <= 0f) continue

        // 档色只换 RGB 出处：bandColor 内部已夹紧 0..1 并兜底；原 levelAlpha 分级衰减
        // 仍作为 drawLine 的 alpha 乘数叠在档色自带 alpha 上，线宽 / 透明度分级逻辑不动。
        val lineColor = if (bandValid) {
            val upMid = (up0 + up1) * 0.5
            Color(SandboxContourLayer.bandColor(upMid.toFloat(), maxUp.toFloat()))
        } else fallbackColor

        drawLine(
            color = lineColor,
            start = Offset(buf0.x, buf0.y),
            end = Offset(buf1.x, buf1.y),
            strokeWidth = width,
            alpha = levelAlpha,
        )
    }
}

/**
 * 归一网格点 → 局部 km + 双线性高程 → 投影上屏（写入预分配 [outBuf]）。
 * 坐标越界 / 非有限 / 高程脏值返回 false：坏点不进 drawLine，避免 NaN 把整帧画布洗白。
 * 只做标量插值，不分配对象；调用方保证 cols/rows ≥ 2 且 verts 非空。
 * 双线性高程经 [outUp] 的 [outUpIndex] 位回传，调用方预分配复用，避免端点插值算两遍。
 */
private fun projectContourPoint(
    x: Float,
    y: Float,
    cols: Int,
    rows: Int,
    verts: List<SandboxMeshVertex>,
    westEast: Double,
    eastEast: Double,
    northNorth: Double,
    southNorth: Double,
    proj: SandboxRigProjection,
    outBuf: ProjectedPointBuf,
    outUp: DoubleArray,
    outUpIndex: Int,
): Boolean {
    if (!x.isFinite() || !y.isFinite()) return false
    // 归一坐标越界：线段不属于本网格域，整段跳过而不是外推
    if (x < 0f || x > 1f || y < 0f || y > 1f) return false

    val fx = (x * (cols - 1)).coerceIn(0f, (cols - 1).toFloat())
    val fy = (y * (rows - 1)).coerceIn(0f, (rows - 1).toFloat())
    val c0 = fx.toInt()
    val r0 = fy.toInt()
    val c1 = minOf(c0 + 1, cols - 1)
    val r1 = minOf(r0 + 1, rows - 1)
    val tx = fx - c0
    val ty = fy - r0

    val v00 = verts[r0 * cols + c0]
    val v10 = verts[r0 * cols + c1]
    val v01 = verts[r1 * cols + c0]
    val v11 = verts[r1 * cols + c1]

    val up00 = v00.up
    val up10 = v10.up
    val up01 = v01.up
    val up11 = v11.up
    if (!up00.isFinite() || !up10.isFinite() || !up01.isFinite() || !up11.isFinite()) return false

    // 双线性高程：先沿列向、再沿行向；标量手算，不引 lerp 重载歧义
    val upRow0 = up00 + (up10 - up00) * tx
    val upRow1 = up01 + (up11 - up01) * tx
    val up = upRow0 + (upRow1 - upRow0) * ty
    outUp[outUpIndex] = up

    // 东 / 北向按网格东西缘、南北缘锚点线性插值；规则网格下与双线性位置一致
    val east = westEast + (eastEast - westEast) * x
    val north = northNorth + (southNorth - northNorth) * y

    proj.projectInto(east, north, up, outBuf)
    return outBuf.x.isFinite() && outBuf.y.isFinite()
}

/**
 * 墨爆粒子：一帧内叠 CORE / HALO / MIST 三层墨，不同透明度与半径倍率晕开墨迹。
 *
 * 半径 = baseRadiusPx × sample.radiusScale × 层系数（1.0 / 1.6 / 2.4）；
 * 横向偏移 = sample.jitter × baseRadiusPx × 0.6；层系数固定写死，避免每帧重算档位。
 * 三层共用 [SandboxInkCurve.sample] 的生命曲线，alpha 再乘采样透明度。
 */
internal fun DrawScope.drawSandboxInkParticle(
    centerX: Float,
    centerY: Float,
    baseRadiusPx: Float,
    progress: Float,
    seed: Int,
    scratch: SandboxRenderScratch? = null,
) {
    // 非有限入参一律不画：脏坐标 / 进度会让墨点飞出屏或染成 NaN 空白
    if (!centerX.isFinite() || !centerY.isFinite()) return
    if (!baseRadiusPx.isFinite() || !progress.isFinite()) return
    if (baseRadiusPx <= 0f) return

    // 三层共用同一采样 out（[0]=alpha, [1]=radiusScale, [2]=jitter）；热路径由 Screen 传跨帧 scratch。
    val out = scratch?.inkSample ?: FloatArray(3)
    drawInkLayer(
        centerX = centerX,
        centerY = centerY,
        baseRadiusPx = baseRadiusPx,
        progress = progress,
        seed = seed,
        layer = InkLayer.CORE,
        layerScale = INK_CORE_SCALE,
        tintLong = SandboxTokens.textPrimary,
        out = out,
    )
    drawInkLayer(
        centerX = centerX,
        centerY = centerY,
        baseRadiusPx = baseRadiusPx,
        progress = progress,
        seed = seed,
        layer = InkLayer.HALO,
        layerScale = INK_HALO_SCALE,
        tintLong = INK_HALO_LONG,
        out = out,
    )
    drawInkLayer(
        centerX = centerX,
        centerY = centerY,
        baseRadiusPx = baseRadiusPx,
        progress = progress,
        seed = seed,
        layer = InkLayer.MIST,
        layerScale = INK_MIST_SCALE,
        tintLong = INK_MIST_LONG,
        out = out,
    )
}

/** 单层墨绘制：零装箱采样生命曲线 → 半径 / 抖动 → 画圆；tintLong 为 token 派生 ARGB。 */
private fun DrawScope.drawInkLayer(
    centerX: Float,
    centerY: Float,
    baseRadiusPx: Float,
    progress: Float,
    seed: Int,
    layer: InkLayer,
    layerScale: Float,
    tintLong: Long,
    out: FloatArray,
) {
    SandboxInkCurve.sampleInto(progress, seed, layer, out)
    val radius = baseRadiusPx * out[1] * layerScale
    val dx = out[2] * baseRadiusPx * INK_JITTER_X
    val alpha = out[0].coerceIn(0f, 1f)
    if (radius <= 0f || alpha <= 0f) return

    drawCircle(
        color = Color(tintLong),
        radius = radius,
        center = Offset(centerX + dx, centerY),
        alpha = alpha,
    )
}
