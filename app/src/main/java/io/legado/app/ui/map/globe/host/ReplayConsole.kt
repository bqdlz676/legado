package io.legado.app.ui.map.globe.host

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.SimControl
import io.legado.app.ui.map.SimControlIcons
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.render.FrameSnapshot

/**
 * 底部回放控制台（D45 从 [GlobeScreenHost] 下沉）：战役信息卡 + 横选 chips +
 * 金线时间轴 + 播放 / 暂停 / 重置 / 自转控制行 + 势力图例。
 *
 * 状态全部由宿主提升后经 [host] / [snapshot] 入参传入，本文件不自建同源状态；
 * 闭包回调走门面转发，不直接引用宿主私有 remember。
 */
@Composable
internal fun ReplayConsole(
    host: GlobeHostController,
    snapshot: FrameSnapshot,
    modifier: Modifier,
    /**
     * 紧凑态：由五槽舆图壳承载时为真。
     * 壳内底部要同时放「星图 / 回放 / 国学」签排与六层图层 chips，纵向只够一行回放控制；
     * 战役片、横选 chips、时间轴三项在壳里的真身在穿越槽（CrossingCampaignShell 自带回合与时间轴），
     * 保留它们只会把控制行挤出屏幕——壳内只留控制行 + 图例，功能不丢，位置不叠。
     */
    compact: Boolean = false,
) {
    Column(
        modifier = modifier,
    ) {
        if (!compact) {
            CampaignInfo(host)
            Spacer(Modifier.height(8.dp))
            CampaignChips(host)
            Spacer(Modifier.height(8.dp))
            TimelineRow(host, snapshot)
            Spacer(Modifier.height(8.dp))
        }
        ControlRow(host, snapshot)
        Spacer(Modifier.height(4.dp))
        PowerLegend()
    }
}

/** 战役信息卡：标题 / 年代 / 双方 / 叙述（切片 18 信息卡；无战役时回退不空白）。 */
@Composable
private fun CampaignInfo(host: GlobeHostController) {
    val campaign = host.currentCampaign ?: return
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = campaign.title,
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = campaign.era,
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    // 14sp 是字号下限（§4.2.4）：回放控制台的信息密度不能靠压字号换，
                    // 12sp 在 200% 系统字号下仍会比正文小一档、并且读屏与视觉都吃亏。
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        Spacer(Modifier.height(2.dp))
        BasicText(
            text = host.sidesLabel(),
            style = TextStyle(
                color = Color(GlobeTokens.textSecondary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = campaign.context,
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 势力图例：己方暖金 / 敌方石青 / 盟友古铜 / 中立灰褐，颜色全走 token。 */
@Composable
private fun PowerLegend() {
    val items = listOf(
        "己方" to GlobeTokens.brandGold,
        "敌方" to GlobeTokens.stoneBlue,
        "盟友" to GlobeTokens.brandCopper,
        "中立" to GlobeTokens.textTertiary,
    )
    // 可横滑 + 8dp 定距：四组图例在 320dp 窄屏或 200% 字号下放不下，
    // 原先靠手工 Spacer 摆放，一放大就挤出屏幕且看不出来被裁；
    // 横滑容器让它溢出时可滚，8dp 定距替掉手写 4/12dp 两种间距。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (label, token) ->
            BasicText(
                text = "●",
                // 图例圆点与文字同档 14sp：10sp 既不达下限，也读不清（图例是判势力的唯一线索）。
                style = TextStyle(color = Color(token), fontSize = 14.sp),
            )
            BasicText(
                text = label,
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 战役横选 chips：选中暖金，未选茶褐；超出可横滑。 */
@Composable
private fun CampaignChips(host: GlobeHostController) {
    val currentId = host.currentCampaign?.id
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        host.campaigns.forEach { campaign ->
            val active = campaign.id == currentId
            BasicText(
                text = campaign.title,
                style = TextStyle(
                    color = Color(if (active) GlobeTokens.brandGold else GlobeTokens.textSecondary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .pointerInput(campaign.id) {
                        detectTapGestures { host.selectCampaign(campaign.id) }
                    },
            )
        }
    }
}

/** 金线时间轴：进度朱砂圆点 + 阶段篆章铜点；点按时间轴跳到对应回合。 */
@Composable
private fun TimelineRow(host: GlobeHostController, snapshot: FrameSnapshot) {
    val campaign = host.currentCampaign
    val rounds = campaign?.rounds ?: 0
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "回合 ${host.turn.toInt()}/$rounds",
                style = TextStyle(
                    color = Color(GlobeTokens.brandGold),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            Spacer(Modifier.width(12.dp))
            BasicText(
                text = host.phaseLabel().orEmpty(),
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .pointerInput(rounds) {
                    detectTapGestures { offset ->
                        if (rounds > 0) {
                            val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            host.seekTurn((ratio * rounds).toDouble())
                        }
                    }
                },
        ) {
            drawLine(
                color = Color(GlobeTokens.brandCopper),
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 1f,
            )
            val progress = snapshot.routeProgress.coerceIn(0.0, 1.0).toFloat()
            drawCircle(
                Color(GlobeTokens.textAccent),
                radius = 4f,
                center = Offset(size.width * progress, size.height / 2),
            )
        }
    }
}

/** 播放 / 暂停 / 重置 / 自动旋转 控制行，外加路线与素材汇总。 */
@Composable
private fun ControlRow(host: GlobeHostController, snapshot: FrameSnapshot) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 播放/暂停：推演控制条首槽位，图标随运行态取播放/暂停两枚；读屏名由 semantics 承担。
        // 外层 Box 保 48dp 可点区（基线触控口径），内层图标 20dp 居中，避免固定尺寸把触控面压到字形大小。
        Box(
            modifier = Modifier
                .semantics { contentDescription = if (host.playing) "暂停回放" else "播放回放" }
                .heightIn(min = 48.dp)
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (host.playing) host.pause() else host.play()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(
                    SimControlIcons.iconFor(if (host.playing) SimControl.PAUSE else SimControl.PLAY)
                ),
                colorFilter = ColorFilter.tint(Color(GlobeTokens.brandGold)),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        BasicText(
            text = "↺",
            style = TextStyle(
                color = Color(GlobeTokens.textSecondary),
                fontSize = 16.sp,
            ),
            modifier = Modifier
                .semantics { contentDescription = "重播" }
                .heightIn(min = 48.dp)
                .pointerInput(Unit) {
                    detectTapGestures { host.resetReplay() }
                },
        )
        Spacer(Modifier.width(16.dp))
        // 自转开关：前置自动旋转图标，文案随开关态取金饰 / 云灰。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .semantics {
                    contentDescription = if (host.autoRotate) "自转开关·开，点击关闭" else "自转开关·关，点击开启"
                }
                .heightIn(min = 48.dp)
                .pointerInput(Unit) {
                    detectTapGestures { host.toggleAutoRotate() }
                },
        ) {
            Image(
                painter = painterResource(SimControlIcons.iconFor(SimControl.AUTOROT)),
                colorFilter = ColorFilter.tint(
                    Color(if (host.autoRotate) GlobeTokens.brandGold else GlobeTokens.textTertiary)
                ),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            BasicText(
                text = if (host.autoRotate) "自转·开" else "自转·关",
                style = TextStyle(
                    color = Color(if (host.autoRotate) GlobeTokens.brandGold else GlobeTokens.textTertiary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        Spacer(Modifier.weight(1f))
        // 路线汇总：前置行军路线图标，与汇总文案同档云灰。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Image(
                painter = painterResource(SimControlIcons.iconFor(SimControl.ROUTE)),
                colorFilter = ColorFilter.tint(Color(GlobeTokens.textTertiary)),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            BasicText(
                text = host.routeSummary(snapshot),
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}
