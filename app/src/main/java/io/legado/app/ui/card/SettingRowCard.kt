package io.legado.app.ui.card

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.read.ink.InkFonts

/**
 * 落文 · 设置行卡片（切片-25「十二、设置行卡片」逐字落地）。
 *
 * 规格原文：每行 48dp：标题竖排 14sp 墨色 + 当前值 12sp 石青 + 箭头；分组间隔 16dp，
 * 无卡片框只靠云灰细线分隔；开关行右侧 ToggleButton（暖金 on / 云灰 off）替代箭头。
 *
 * 与其余 11 类卡片不同：本类规格明示「无卡片框」，故不复用 CardBase 阴影 / 圆角 / 颗粒
 * 基座，只在本组件内铺一行无框内容；色值 / 字号常量全部取 [CardTokens]。
 */

/** 分组间隔 16dp：规格「分组间隔 16dp」；适用：组内末行与下一组之间的纵向留白，组内行靠细线分隔。 */
private val groupGap: Dp = 16.dp

/**
 * 单条设置行：左侧竖排标题，右侧当前值 + 开关 / 箭头二选一，底部可挂云灰细线。
 *
 * @param title 行内主标题；适用：竖排 14sp 墨色，逐字正立堆叠。
 * @param value 当前值；适用：12sp 石青，位于右侧控件前；为空时不渲染当前值。
 * @param checked 开关状态；非空时右侧只渲染开关并替代箭头，为 null 时走箭头或纯展示行。
 * @param onCheckedChange 开关回调；适用：宿主把开关状态写回设置项，本卡不自持状态。
 * @param showArrow 导航箭头；适用：checked 为 null 且该行点击进入下级页面时置 true。
 * @param onClick 整行点击回调；适用：导航行拉起下级页面；开关行点击交给右侧开关，不重复触发。
 * @param showDivider 组内分隔线；适用：组内除末行外均为 true，组末行置 false 并留 [groupGap] 分组间隔。
 * @param enabled 禁用态闸；默认 true 保持既有调用零行为变化。false 时整行压淡、轨道压淡、点击与开关回调均不触发，读屏播「不可用」。
 * @param statusDot 成功状态点（云同步成功 / WebDAV 测试连接成功共用）；默认 false 不渲染、不占常驻槽位；true 时在当前值前渲染一枚暖金圆点（既有 success 语义 token，直径取 [CardTokens.statusDotSize] 单源）。
 */
@Composable
fun SettingRowCard(
    title: String,
    value: String? = null,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    showArrow: Boolean = false,
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = true,
    // 禁用态：默认 true 保持既有宿主调用零行为变化；宿主在依赖项缺失 / 级联未满足时置 false，
    // 行整体压淡（CardTokens.disabledAlpha 同源）、轨道压淡、吞掉点击，读屏播「不可用」。
    enabled: Boolean = true,
    statusDot: Boolean = false,
    // H-12：危险动作标识；true 时标题走朱砂色（cinnabar），与普通墨色标题拉开风险层级。
    danger: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 左右 12dp 边距：沿用卡片栅格同值气口；适用：行内容与屏幕边缘不贴死。
            .padding(horizontal = 12.dp)
            // 分组间隔：仅组末行（无分隔线）在底部留 16dp；适用：与下一组拉开距离，组内不额外加空行。
            .then(if (!showDivider) Modifier.padding(bottom = groupGap) else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 48dp 行高为下限：规格给的是常态节奏，字号 200% 时竖排标题（14sp×1.25/字）两字就 70dp，
                // 固定 48dp 会把标题裁成半个字（八关之极端字号）；改 heightIn 后常态仍 48dp。
                .heightIn(min = 48.dp)
                // 禁用压淡 30%：与卡片域基座同源系数，不用另写 0.3f。
                .then(if (enabled) Modifier else Modifier.alpha(CardTokens.disabledAlpha))
                // 读屏语义：禁用行必须能被播报「不可用」，否则读屏用户会以为开关无效是 bug。
                .semantics { if (!enabled) stateDescription = "不可用" }
                // 整行可点：仅导航行（onClick 非空）且未禁用时挂点击；开关行点击交给右侧 Toggle，避免双重触发。
                .then(
                    if (onClick != null && enabled) {
                        // role = Button：导航行通向下级页面；不声明角色时读屏只会说「双击以激活」。
                        Modifier.clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 标题竖排：规格「标题竖排 14sp 墨色」；适用：行内主标题，逐字正立从上到下阅读。
            VerticalText(
                text = title,
                // 14sp：规格标题字号；取 CardTokens.text14 唯一来源。
                fontSize = CardTokens.text14,
                // 墨色：规格标题色；危险行走朱砂 cinnabar（H-12），普通行保持墨色。
                color = if (danger) CardTokens.cinnabar else CardTokens.ink,
                fontWeight = null,
            )

            // 中间弹性留白：把当前值与控件推到行右侧；适用：标题居左、信息居右的经典设置行结构。
            Spacer(Modifier.weight(1f))

            // 成功状态点：色取既有暖金 success token（Toast 成功同口径），直径走 CardTokens.statusDotSize 单源；
            // 未成功不渲染，不占常驻槽位。读屏给圆点挂独立状态描述，避免纯视觉点被读屏忽略。
            if (statusDot) {
                Box(
                    Modifier
                        .size(CardTokens.statusDotSize)
                        .clip(CircleShape)
                        .background(CardTokens.warmGold)
                        .semantics { stateDescription = "成功" },
                )
                Spacer(Modifier.width(CardTokens.cardGap))
            }

            if (!value.isNullOrBlank()) {
                BasicText(
                    text = value,
                    // 单行省略：设置行的当前值可能是长路径 / 长版本串，换行会把 48dp 行撑成两行。
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        // 12sp：规格当前值字号；取 CardTokens.text12 唯一来源。
                        fontSize = CardTokens.text12,
                        // 石青：规格当前值色；适用：次级标注层级，弱于墨色标题。
                        color = CardTokens.stoneBlue,
                    ),
                )
                // 当前值与控件间隔 12dp：取 CardTokens.cardGap 同值气口；适用：文字与开关 / 箭头不贴死。
                Spacer(Modifier.width(CardTokens.cardGap))
            }

            // 右侧区：开关优先（规格「开关行替代箭头」）；checked 为 null 时才按 showArrow 画箭头。
            when {
                checked != null -> SettingToggle(
                    checked = checked,
                    // 禁用行把回调降级为 null：开关自身走禁用视觉，点了也不会写回设置。
                    onCheckedChange = if (enabled) onCheckedChange else null,
                    // 把行禁用态传进开关：行压淡 30% 后开关本体并没有压淡，读屏若只报「已开启」
                    // 会让用户以为开关可操作，属「看起来不能点却点得动」的镜像版本（能听却不可操作）。
                    enabled = enabled,
                )

                showArrow -> SettingChevron()
            }
        }

        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // 1dp 细线（线宽，非间距）：规格「云灰细线分隔」；适用：组内行与行之间的弱分隔，不构成卡片边框。
                    .height(1.dp)
                    // 云灰 0.08 透明度：规格「0.08 透明度」；适用：分隔线极淡，仅近看可辨。
                    // 本线裁定（规格只说「云灰细线」未给透明度）：云灰 0.08f。
                    // 为什么 0.08f：>0.15f 会变成可见分割线、把设置组切成两半；<0.05f 在纸白上几乎消失。
                    // 0.08f 是「近看有线、远看是气息」的那一档，与卡片阴影 12dp 同属弱分隔语汇。
                    .background(CardTokens.cloudGray.copy(alpha = 0.08f)),
            )
        }
    }
}

/**
 * 自绘开关：圆角胶囊轨道 + 圆形拇指滑块；开启暖金、关闭云灰，滑块位置 200ms 平滑过渡。
 * 不引 Material Switch：本包外围 UI 全部自绘，色值只取 CardTokens。
 */
@Composable
private fun SettingToggle(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    // 默认 true 保持既有调用零行为变化；只有行级禁用时才传 false。
    enabled: Boolean = true,
) {
    // 本线裁定（规格未给自绘开关尺寸）：轨道 40×22dp / 拇指 16dp / 内边距 3dp。
    // 为什么 40×22：与 Material 开关同量级、落在 48dp 行高中央不顶行；拇指 16dp 让轨道上下各留 3dp，
    // 行程 = 40−16−6 = 18dp，够区分开 / 关两态又不显拖沓。若做 44×24 会把行内右区推宽，挤掉当前值文字。
    // 轨道宽 40dp：规格未给具体尺寸，兜底为常见胶囊比例；适用：右侧开关触控块横向占位。
    val trackWidth = 40.dp
    // 轨道高 22dp：与宽度配成胶囊形；适用：轨道纵向高度，圆角取高度一半。
    val trackHeight = 22.dp
    // 拇指 16dp：略小于轨道高度，上下各留 3dp 内边距；适用：开关滑块在轨道内不贴边。
    val knobSize = 16.dp
    // 滑块行程 = 轨道宽 - 拇指宽 - 左右各 3dp 内边距；适用：拇指从左端平移到右端的可用距离。
    val travel = trackWidth - knobSize - 6.dp

    // 0→1 进度插值；200ms 过渡：规格要求开关状态 200ms 动画；适用：轨道变色与滑块位置同步切换。
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "settingToggleProgress",
    )

    // 轨道色：常态开启暖金 / 关闭云灰（规格「暖金 on / 云灰 off」，色值只取 CardTokens）。
    // 禁用态两档与常态一一对应：开启档暖金压淡、关闭档云灰压淡；压淡系数只取单源
    // [CardTokens.disabledAlpha]，不在开关内另写一个 alpha 字面量（避免父子两层两份禁用系数日后漂移）。
    // 二阶交代：Row 已压 disabledAlpha，轨道再叠同系数属父子相乘（≈0.3×0.3），禁用轨道偏淡是已知取舍；
    // 拇指纸白底仍在轨道内保留轮廓，不靠新增第二个透明度系数去补亮度。
    val trackColor = when {
        !enabled && checked -> CardTokens.warmGold.copy(alpha = CardTokens.disabledAlpha)
        !enabled -> CardTokens.cloudGray.copy(alpha = CardTokens.disabledAlpha)
        checked -> CardTokens.warmGold
        else -> CardTokens.cloudGray
    }
    Box(
        modifier = Modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(CircleShape)
            .background(trackColor)
            // 读屏：开关必须报角色与开关态，否则读屏只会念「按钮」而不说现在开着还是关着。
            .semantics {
                role = Role.Switch
                // 禁用优先播「不可用」：开关态此刻不具操作性，先说明不能用再谈状态。
                stateDescription = when {
                    !enabled -> "不可用"
                    checked -> "已开启"
                    else -> "已关闭"
                }
            }
            // 开关可点：仅回调非空时挂点击；适用：只读展示态开关不响应触控。
            // role 直接挂在 clickable 上：读屏把它报成开关，而不是裸按钮。
            .then(
                if (onCheckedChange != null) {
                    Modifier.clickable(role = Role.Switch) { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                // 左端内边距 3dp 为图元间隙（拇指在轨道内的定位留白，非布局气口）：未选态拇指贴左但不压轨道边缘。
                .padding(start = 3.dp)
                // 滑块横向位移：按进度在行程内平移；适用：checked 贴右、未选贴左，过渡连续不跳变。
                .offset(x = travel * progress)
                .size(knobSize)
                .clip(CircleShape)
                // 拇指纸白色：与暖金 / 云灰轨道均形成对比；适用：滑块轮廓清晰可辨。
                .background(CardTokens.cardPaper),
        )
    }
}

/**
 * 自绘右向 chevron：Canvas 两段折线构成「>」，云灰描边；不引 material-icons 依赖。
 */
@Composable
private fun SettingChevron() {
    // 本线裁定（规格未给导航箭头尺寸）：24dp 块 + 2dp 描边。
    // 为什么 24dp：与行内图标同一触控 / 视觉占位，且 ≤ 48dp 行高的可用高；2dp 描边在小屏不发虚，
    // 与断环 1.5dp、细线 1dp 构成「越小的图元线越细」的一贯口径。
    // 箭头块 24dp：规格未给箭头尺寸，兜底与常见行内图标同尺寸；适用：右侧导航提示的触控 / 视觉占位。
    Canvas(modifier = Modifier.size(24.dp)) {
        // 描边宽 2dp：与图标线宽口径一致；适用：折线不至于过细在小屏发虚。
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            // 折线段：左上 → 中右 → 左下，构成「>」；适用：右行进入下级页面的方向暗示。
            moveTo(size.width * 0.30f, size.height * 0.28f)
            lineTo(size.width * 0.62f, size.height * 0.50f)
            lineTo(size.width * 0.30f, size.height * 0.72f)
        }
        drawPath(
            path = path,
            color = CardTokens.cloudGray,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * 竖排文字：逐字自上而下堆叠成一列（写法口径同 ClassicCard 内私有 VerticalText，
 * 本文件内自写一份，不跨文件引用私有实现，也不改动 ClassicCard）。
 *
 * 为什么不用旋转整体文本：旋转会让汉字侧倒，竖排要求字字正立、从上到下阅读；
 * 逐字 Column 堆叠保留正立字形。适用：标题等短文本列。
 *
 * @param text 原始字符串；按字符拆分逐字渲染。
 * @param fontSize 字号；适用：由调用方按规格档位传入。
 * @param color 文字色；适用：取基座语义色，不在此函数内定色。
 * @param fontWeight 字重；适用：需要加粗的标题传入 [FontWeight.Bold]，常规传 null。
 */
@Composable
private fun VerticalText(
    text: String,
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 逐字渲染走码点：按 Char 拆会把 emoji / 扩展汉字的代理对劈成两个「�」。
        CardTextFit.units(text).forEach { unit ->
            BasicText(
                text = unit,
                style = TextStyle(
                    color = color,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    // 宋体族：东方印刷字口径；平台 Serif 兜底，未注入定制字体时不崩。
                    fontFamily = InkFonts.composeTitleFamily,
                    textAlign = TextAlign.Center,
                    // 行高 = 字号 × 1.25 兜底；适用：竖排字距不过挤也不过松，规格未给具体行距。
                    // 本线裁定（规格未给竖排行距）：字号 ×1.25。
                    // 为什么 1.25：CJK 竖排字距低于 1.15 会挤成墨团、高于 1.4 会把「四字标题」拉出 48dp 行高；
                    // 1.25 与卡片标题、专题竖排、典籍竖卡同值，全站竖排只有这一个行距口径。
                    lineHeight = fontSize * 1.25f,
                ),
            )
        }
    }
}
