package io.legado.app.ui.main.gallery

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.book.read.ink.InkTimelineActivity
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.main.BattleActivity
import io.legado.app.ui.main.PlaceMapActivity
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.chronicle.ChronicleHostActivity
import io.legado.app.ui.map.chronicle.ChronicleTarget
import io.legado.app.ui.map.globe.host.GlobeActivity
import io.legado.app.ui.map.inspect.AstroInspectHostActivity
import io.legado.app.ui.map.inspect.AstroInspectTarget
import io.legado.app.ui.map.projroute.ProjRouteHostActivity
import io.legado.app.ui.map.projroute.ProjRouteTarget
import io.legado.app.ui.skin.spec.SpecBookHostActivity
import io.legado.app.utils.toastOnUi

/**
 * 军图聚合半屏（主界面舆图 / 战役 / 星象 / 纪年唯一中枢入口）。
 *
 * 〔接线口径〕
 *  - 条目全部直拉既有已注册 Activity，不建空壳中转页，不压第二级返回栈；
 *  - 视觉走组件库冻结令牌 [EasternTokens]：绢帛磨砂底 / 暖金描边 / 朱砂印信，不自造色值；
 *  - 拉起失败（目标页缺失 / 进程受限等极端情况）回可读 toast，不崩、不留空白态。
 *
 * 〔条目落点〕
 *  - 舆图地球仪 → [GlobeActivity]：原生 3D 地球仪宿主，进入即 3D 球面，无二维沙盘中间档；
 *  - 古今地图 → [PlaceMapActivity]：目录级地名地图（不带实体名，页面按空名兜底）；
 *  - 战役推演 → [BattleActivity]：战役缺省 `gaixia`，年取共享时空锚点 [ContextAnchor]；
 *  - 星象天象 → [SkyActivity]：天文投影独立星空页，观测点缺省回落中原锚点；
 *  - 纪年编年 → [InkTimelineActivity]：名物年代三槽年表，目录级进入。
 */
@Composable
fun WarGallerySheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "军图舆图",
        content = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GalleryRow(
                seal = "舆",
                title = "舆图地球仪",
                subtitle = "球面地形 · 势力舆图 · 离线兜底",
                accent = true,
                onClick = { launchGlobe(context) },
            )
            GalleryRow(
                seal = "图",
                title = "古今地图",
                subtitle = "都邑山川 · 地名沿革对照",
                onClick = { launchPlaceMap(context) },
            )
            GalleryRow(
                seal = "战",
                title = "战役推演",
                subtitle = "长平之战 · 回合 · 士气 · 告警",
                onClick = { launchBattle(context) },
            )
            GalleryRow(
                seal = "星",
                title = "星象天象",
                subtitle = "天文投影 · 星表 · 节气 · 月建",
                onClick = { launchSky(context) },
            )
            GalleryRow(
                seal = "纪",
                title = "纪年编年",
                subtitle = "名物年代 · 三槽年表 · 时间轴",
                onClick = { launchTimeline(context) },
            )
            GalleryRow(
                seal = "辨",
                title = "星等外观对照",
                subtitle = "AstromarkHost · 半径 / 透明度 / 可见性",
                onClick = { launchAstroInspect(context, AstroInspectTarget.MARK) },
            )
            GalleryRow(
                seal = "损",
                title = "战损推演",
                subtitle = "BattlelossHost · 平方律余量对照",
                onClick = { launchAstroInspect(context, AstroInspectTarget.LOSS) },
            )
            GalleryRow(
                seal = "榜",
                title = "战功榜",
                subtitle = "BattlerankHost · 加权排序对照",
                onClick = { launchAstroInspect(context, AstroInspectTarget.RANK) },
            )
            GalleryRow(
                seal = "编",
                title = "编年事件查阅",
                subtitle = "ChronoscanHost · 按年排布时间轴",
                onClick = { launchChronicle(context, ChronicleTarget.CHRONICLE) },
            )
            GalleryRow(
                seal = "谶",
                title = "谶兆异象查阅",
                subtitle = "OmenreadHost · 征兆词命中判定",
                onClick = { launchChronicle(context, ChronicleTarget.OMEN) },
            )
            GalleryRow(
                seal = "算",
                title = "投影换算",
                subtitle = "MercprojHost · 经纬 ↔ 世界像素",
                onClick = { launchProjRoute(context, ProjRouteTarget.PROJ) },
            )
            GalleryRow(
                seal = "巡",
                title = "巡游路径",
                subtitle = "MapRouteHost · 航点成线与游标",
                onClick = { launchProjRoute(context, ProjRouteTarget.ROUTE) },
            )
            GalleryRow(
                seal = "装",
                title = "装帧规格",
                subtitle = "回纹 / 烫银 / 装订 / 拱架构造规格对照",
                onClick = { launchSpecBook(context) },
            )
        }
        }
    )
}

/** 舆图地球仪：3D 球面宿主直达；失败回可读提示，不谎报已打开。 */
private fun launchGlobe(context: Context) = runCatching {
    context.startActivity(Intent(context, GlobeActivity::class.java))
}.onFailure {
    context.toastOnUi("地球仪暂时打不开，稍后再试")
}

/** 古今地图：目录级进入，不带实体名；页面空名兜底。 */
private fun launchPlaceMap(context: Context) = runCatching {
    context.startActivity(Intent(context, PlaceMapActivity::class.java))
}.onFailure {
    context.toastOnUi("地图暂时打不开，稍后再试")
}

/** 战役推演：战役缺省 `gaixia`；年取共享锚点，缺省回落页面自身锚点。 */
private fun launchBattle(context: Context) = runCatching {
    context.startActivity(Intent(context, BattleActivity::class.java).apply {
        putExtra("campaign", "gaixia")
        ContextAnchor.getYear()?.let { putExtra("year", it) }
    })
}.onFailure {
    context.toastOnUi("战役推演暂时打不开，稍后再试")
}

/** 星象天象：观测点 / 姿态 extra 全部缺省，页面回落中原锚点默认档。 */
private fun launchSky(context: Context) = runCatching {
    context.startActivity(Intent(context, SkyActivity::class.java))
}.onFailure {
    context.toastOnUi("星象页暂时打不开，稍后再试")
}

/** 纪年编年：目录级进入，不带年槽 / 名物锚点。 */
private fun launchTimeline(context: Context) = runCatching {
    context.startActivity(Intent(context, InkTimelineActivity::class.java))
}.onFailure {
    context.toastOnUi("纪年页暂时打不开，稍后再试")
}

/** 星图天象对照面板：Intent 仅由 [AstroInspectHostActivity.launchIntent] 构造，不自拼 extra。 */
private fun launchAstroInspect(context: Context, target: AstroInspectTarget) = runCatching {
    context.startActivity(AstroInspectHostActivity.launchIntent(context, target))
}.onFailure {
    context.toastOnUi("对照面板暂时打不开，稍后再试")
}

/** 编年 / 谶兆查阅器：面板目标经 [ChronicleHostActivity.launchIntent] 构造。 */
private fun launchChronicle(context: Context, target: ChronicleTarget) = runCatching {
    context.startActivity(ChronicleHostActivity.launchIntent(context, target))
}.onFailure {
    context.toastOnUi("编年页暂时打不开，稍后再试")
}

/** 投影 / 巡游查看器：面板目标经 [ProjRouteHostActivity.launchIntent] 构造。 */
private fun launchProjRoute(context: Context, target: ProjRouteTarget) = runCatching {
    context.startActivity(ProjRouteHostActivity.launchIntent(context, target))
}.onFailure {
    context.toastOnUi("投影页暂时打不开，稍后再试")
}

/** 装帧规格展览：唯一启动口 [SpecBookHostActivity.launchIntent]。 */
private fun launchSpecBook(context: Context) = runCatching {
    context.startActivity(SpecBookHostActivity.launchIntent(context))
}.onFailure {
    context.toastOnUi("装帧规格暂时打不开，稍后再试")
}

/**
 * 聚合条目行：朱砂印信 + 标题 + 副标题 + 右向箭头；绢帛磨砂底、暖金细边。
 *
 * @param seal 印信单字（东方美学成体系，不用裸 emoji）。
 * @param title 条目名，宋体半粗。
 * @param subtitle 一句话说明， muted 小字。
 * @param accent 首行（地球仪）箭头用暖金，其余走 muted。
 */
@Composable
private fun GalleryRow(
    seal: String,
    title: String,
    subtitle: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(12.dp))
            .background(EasternTokens.paperFrost, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(EasternTokens.goldStroke, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = seal,
                style = TextStyle(
                    color = EasternTokens.gold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = EasternTokens.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                ),
            )
            BasicText(
                text = subtitle,
                style = TextStyle(
                    color = EasternTokens.muted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        BasicText(
            text = "›",
            style = TextStyle(
                color = if (accent) EasternTokens.gold else EasternTokens.muted,
                fontSize = 18.sp,
            ),
        )
    }
}
