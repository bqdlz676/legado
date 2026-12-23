package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.chronicle.calendar.CalendarFacade
import io.legado.app.core.host.moonphase.MoonphaseEvent
import io.legado.app.core.host.moonphase.MoonphaseHost
import io.legado.app.core.host.moonphase.MoonphaseStage
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin
import java.time.LocalDate
import kotlin.math.abs

/**
 * 书架域 · 当日月相槽位（书封徽记 / 隔板刻度共用）。
 *
 * 口径对齐编年页 [io.legado.app.ui.main.chrono.ChronoScreen]：朔望结论只走
 * [CalendarFacade.describe] 的 `lunarPhase` 字段，四态阶段收口在 [MoonphaseHost]；
 * 本层不二次推算月龄、不联网、不建缓存层，表装载 / 脏行 / 表外日期各有可读兜底。
 *
 * @property phaseName 八段月相名；缺件 null
 * @property ageDays 月龄（日）；缺件 null
 * @property brightness 照面比例 0–1；缺件 null
 * @property waxing 是否盈（盈月亮面在右，亏月亮面在左）
 * @property visible 主机可见度判定：新月不可见，其余可见
 * @property stage 四态：Ready / Degraded / Empty / Failed
 * @property solarTerm 最近节气名；facade 未带候次，候文字留待物候表另单接入
 * @property reason 缺件中文原因；可读态副行承接
 */
// 为什么放开为 public：ShelfBookCard 是 public Composable，其形参不能暴露 internal 类型
 // （Kotlin 报 'public' function exposes its 'internal' parameter type），故本数据类对外可见；
 // 构造仍由 resolveShelfMoonPhase() 统一收口，外部不得绕过解析直接造值。
 data class ShelfMoonPhase(
    val phaseName: String?,
    val ageDays: Double?,
    val brightness: Double?,
    val waxing: Boolean,
    val visible: Boolean,
    val stage: MoonphaseStage,
    val solarTerm: String?,
    val reason: String?,
)

/** 盈侧八段名（与 core LunarPhaseCalendar.stageNames 前四档同序）；用于判亮面在右。 */
private val WAXING_NAMES = setOf("朔月", "蛾眉月", "上弦月", "盈凸月")

/** 朔望月均值（日）：与 core LunarPhase 兜底档同值；只用于月龄越界裁剪，不做相位推算。 */
private const val LUNATION_DAYS = 29.5306

/**
 * 解析当日月相：先过 host 状态机定阶段，再取 facade 日级朔望结论；任一缺件落可读兜底。
 * 为什么不直读朔望表：表装载 / 脏行口径已收口在 CalendarTables，界面层只走公开门面，不另造适配层。
 *
 * 边界（与编年页同口径）：
 *  - 日期未定 → Empty，不查注册表、不抛空指针；
 *  - 表未装载 / 注册表异常 → Failed；
 *  - 朔望表未覆盖本日 / 最近朔为空 → Failed，原因回写 facade 在 reasons 留的中文；
 *  - 月龄越界裁到 [0, 朔望月]，照面裁到 [0, 1]；
 *  - 相位名按 facade 八段结论原样展示；同名重复时取分段首档（facade `indexOfFirst` 口径），不自行消歧。
 */
internal fun resolveShelfMoonPhase(date: LocalDate?): ShelfMoonPhase {
    // 兜底①缺日：日期未定落 Empty；不查注册表、不抛空指针。
    if (date == null) {
        return ShelfMoonPhase(null, null, null, false, false, MoonphaseStage.Empty, null, "日期未定，月相暂缺")
    }
    // 状态机事件索引取公历日序；负索引由主机拒收并落 Empty（越界兜底）。
    val host = MoonphaseHost()
    host.dispatch(MoonphaseEvent.SetDay(date.toEpochDay()))

    // 表未装载按 Failed 可读态承接；注册表查询本身异常也兜住，不冒泡崩屏。
    val facade = runCatching { CalendarFacade.fromRegistry() }.getOrNull()
    if (facade == null) {
        return ShelfMoonPhase(null, null, null, false, false, MoonphaseStage.Failed, null, "历法表未装载，月相暂缺")
    }
    val profile = runCatching { facade.describe(date) }.getOrNull()
    val phase = profile?.lunarPhase
    if (phase == null || phase.nearestNewMoon == null) {
        // 朔望表未覆盖本日：Failed 可读态；原因回写 facade 在 reasons 留的中文。
        val reason = profile?.reasons?.get("lunarPhase") ?: "朔望表未覆盖本日，月相暂缺"
        return ShelfMoonPhase(
            phaseName = null,
            ageDays = null,
            brightness = null,
            waxing = false,
            visible = false,
            stage = MoonphaseStage.Failed,
            solarTerm = profile?.solarTerm?.term?.name,
            reason = reason,
        )
    }
    // 兜底③月龄越界：裁到 [0, 朔望月]；跨朔望边界按归一比例判盈亏侧，不归一直接分段会判反。
    val age = phase.ageDays?.coerceIn(0.0, LUNATION_DAYS)
    val brightness = phase.brightness?.coerceIn(0.0, 1.0)
    val waxing = WAXING_NAMES.contains(phase.phaseName)
    return ShelfMoonPhase(
        phaseName = phase.phaseName,
        ageDays = age,
        brightness = brightness,
        waxing = waxing,
        visible = (brightness ?: 0.0) > 0.02,
        stage = host.stage,
        solarTerm = profile?.solarTerm?.term?.name,
        reason = null,
    )
}

/** 月相小圆盘：Compose 自绘，不引第三方图；暗墨底盘 + 暖金亮面，金边 1dp 收口。 */
@Composable
internal fun ShelfMoonDisc(phase: ShelfMoonPhase, size: Dp, modifier: Modifier = Modifier) {
    // 为什么在组合期取色：LocalSkin.current 是 CompositionLocal，只能在 @Composable 组合期求值，
    // 非组合期读取会脱离皮肤订阅；轮廓槽位取皮肤 strokeHairline，盘面墨 / 金走 ComponentTokens。
    val palette = LocalSkin.current.palette
    Canvas(modifier = modifier.size(size)) {
        // 半径取 Dp 参数转 px：DrawScope.size 是画布像素尺寸，这里的 size 入参是 Dp，不能混用 minDimension。
        val r = size.toPx() / 2f
        val c = center
        // 暗面整月：墨三级 18% 透明，作未受光底；新月也保留轮廓盘，不整枚消失。
        drawCircle(ComponentTokens.textTertiary.copy(alpha = 0.18f), r, c)
        if (phase.visible) {
            drawMoonLit(
                // 为什么 toFloat：brightness 是 Double?，形参 brightness 为 Float；显式收敛到 Float，保留 0..1 夹取，避免 Double/Float 重载不匹配。
                brightness = (phase.brightness ?: 0.5).toFloat().coerceIn(0f, 1f),
                litOnRight = phase.waxing,
                r = r,
                center = c,
            )
        }
        // 描金细线：整盘收口，缺件态同样保留轮廓。
        drawCircle(Color(palette.strokeHairline), r, c, style = Stroke(width = 1f))
    }
}

/**
 * 书封月相徽记：挂卡片角落；缺件 / 空态 / 失败态不组合徽记、不留占位槽，避免封面抖动。
 * 尺寸 18dp、不带相位名文字，不压过竖排书名主视觉。
 */
@Composable
internal fun ShelfCoverMoonBadge(phase: ShelfMoonPhase?, modifier: Modifier = Modifier) {
    // 兜底②：宿主返回 null / Empty / Failed 直接不画，不加固定尺寸占位盒，封面布局不跳动。
    if (phase == null) return
    if (phase.stage == MoonphaseStage.Empty || phase.stage == MoonphaseStage.Failed) return
    Box(modifier = modifier.padding(6.dp), contentAlignment = Alignment.Center) {
        ShelfMoonDisc(phase = phase, size = 18.dp)
    }
}

/**
 * 书架隔板月相刻度：窄条一行——小圆盘 + 相位名 + 最近节气名 + 延伸发丝线。
 * 色阶与隔板底纹同色系：相位名取副文二级，节气 / 候文字降一档用三级云灰；缺件整条不组合。
 */
@Composable
internal fun ShelfDividerMoonStrip(phase: ShelfMoonPhase?, modifier: Modifier = Modifier) {
    // 兜底②：facade 缺件 / 表未装载 / 朔望未覆盖时整条隐藏，不留空行占位。
    if (phase == null) return
    if (phase.stage == MoonphaseStage.Empty || phase.stage == MoonphaseStage.Failed) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        ShelfMoonDisc(phase = phase, size = 14.dp)
        BasicText(
            text = phase.phaseName ?: "月相",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 11.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
        // 节气名：facade.solarTerm 提供；候次未进日级画像，缺省留空不拼占位词。
        phase.solarTerm?.takeIf { it.isNotBlank() }?.let { term ->
            BasicText(
                text = term,
                style = TextStyle(
                    // 低一档明度：节气字走三级云灰，不与相位名抢层级。
                    color = ComponentTokens.textTertiary,
                    fontSize = 10.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
        // 隔板发丝线：取分隔线槽色，权重延伸撑满剩余行宽，同色系弱分隔不打断阅读节奏。
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(ComponentTokens.colorDivider),
        )
    }
}

/**
 * 亮面裁形：照面比例 k=(1−cos i)/2，终止线半横轴 a=R·|cos i|（cos i=1−2k）。
 * 盈亏侧：盈月亮面在右，亏月亮面在左；新月 / 满月由照面比例自然收束成暗盘 / 金盘。
 */
private fun DrawScope.drawMoonLit(brightness: Float, litOnRight: Boolean, r: Float, center: Offset) {
    val cosT = (1f - 2f * brightness).coerceIn(-1f, 1f)
    val a = r * abs(cosT)
    val limb = Rect(center.x - r, center.y - r, center.x + r, center.y + r)
    val term = Rect(center.x - a, center.y - r, center.x + a, center.y + r)
    val path = Path()
    path.moveTo(center.x, center.y - r)
    // 肢体半圆弧：顶 → 侧 → 底；亏月走左侧半弧。
    path.arcTo(limb, -90f, if (litOnRight) 180f else -180f, forceMoveTo = false)
    // 终止线椭圆弧：底 → 顶；按 cos i 符号取椭圆对侧半弧。
    path.arcTo(term, 90f, if (cosT >= 0f) 180f else -180f, forceMoveTo = false)
    path.close()
    drawPath(path, ComponentTokens.brandGold)
}
