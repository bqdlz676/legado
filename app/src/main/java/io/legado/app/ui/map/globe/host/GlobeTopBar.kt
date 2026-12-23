package io.legado.app.ui.map.globe.host

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.motion.rememberReduceMotion
import io.legado.app.ui.map.mapOverlayCard
import io.legado.app.ui.map.MapShellActivity
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.replay.ReplayActivity

/**
 * 地球仪顶栏签排（从 [GlobeScreenHost] 下沉）：返回 / 标题 / 星图 / 回放 / 地图 / 国学签，
 * 以及降档徽记、观测点口径、底图档位三段状态读数。
 *
 * 〔职责〕只装配签排的布局、热区与读屏语义；导航跳转经 [onBack] / [onOpenSky] / [onOpenReplay]
 * 回调或宿主传入的 [context] 起 Activity，观测点 / 姿态标量快照在起 SkyActivity 前从门面拍入 extras。
 *
 * 〔不负责〕不持有帧循环与相机状态，不画画布；道相进入 / 退出由门面 [host] 转发，
 * 本件只在点击时调用门面方法，不自己改快照。
 *
 * 〔壳内口径〕[hostedInShell] 为真时：隐藏自带返回箭头与标题（壳已有一套顶栏），签排改挂底部并横滑，
 * 避免两套顶栏并排出现「点了没反应的 ←」；安全区内距两处都保留，签与读数不被刘海 / 挖孔压住。
 */
@Composable
internal fun GlobeTopBar(
    host: GlobeHostController,
    snapshot: FrameSnapshot,
    context: Context,
    observerIsDefault: Boolean,
    onBack: () -> Unit,
    onOpenSky: (() -> Unit)?,
    onOpenReplay: (() -> Unit)?,
    hostedInShell: Boolean,
    relativityStage: RelativityStageState? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 安全区：顶栏签与读数是可点的，不能被刘海 / 挖孔 / 状态栏压住。
            // 画布本身照旧铺满整屏（沉浸感来自球体顶到边，不来自文字挤到边）。
            .safeDrawingPadding()
            .padding(16.dp)
            // 壳内这排有六段文字（星图 / 回放 / 国学 / 观测点 / 画质降档 L{n} / 底图档位），
            // 320dp 窄屏或 200% 字号下必然超出屏宽；没有滚动容器就是尾部被裁且无从发现。
            // 滚动放在 padding 之后：内距属于视口，不跟着内容一起滚走。
            .then(
                if (hostedInShell) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 壳内不画自己的返回箭头与标题：壳已经有一套顶栏，两套并排会出现「点了没反应的 ←」
        // （壳里传下来的 onBack 是空实现），也会把壳的标题压成两行。适用条件：hostedInShell 为真。
        if (!hostedInShell) {
            BasicText(
                text = "←",
                style = TextStyle(
                    color = Color(GlobeTokens.textSecondary),
                    fontSize = 18.sp,
                ),
                modifier = Modifier
                    // 与壳同口径：读屏要念「返回」，热区要够 48dp，且手势要包住内距。
                    .semantics { contentDescription = "返回" }
                    .pointerInput(Unit) { detectTapGestures { onBack() } }
                    .padding(end = 12.dp, top = 12.dp, bottom = 12.dp),
            )
        }
        if (!hostedInShell) BasicText(
            text = "舆图地球仪",
            style = TextStyle(
                color = Color(GlobeTokens.textPrimary),
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        // W906 闭环入口：顶栏「星图」跳转独立星空天象页（SkyActivity）。
        BasicText(
            text = "星图",
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            // 14sp 纯文字裸热区只有 20dp 左右，小屏点不中；补竖向内距到 48dp 下限。
            // 同一条链上给读屏名字：BasicText 不会自动报无障碍名，视障用户听到的是一片空白。
            modifier = Modifier
                // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）；
                // 磨砂底 / 发丝描边 / 圆角走舆图共用浮层卡规格。
                .padding(start = 16.dp)
                .mapOverlayCard()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "星图" }
                .pointerInput(Unit) {
                    detectTapGestures {
                        // 由壳承载时直接切槽位：同一 canvas 两态，不新起 Activity、不叠一层返回栈。
                        val switchSlot = onOpenSky
                        if (switchSlot != null) {
                            switchSlot()
                            return@detectTapGestures
                        }
                        // 跳转前把地球页当前观测点 / 地平下沉角 / 相机姿态拍一份标量快照塞进 extras：
                        // 口径同 SheetOpenSnapshot 不可变快照；天象页只读本快照，不持门面引用、
                        // 不挂监听器或协程，返回后地球页姿态与观测点由门面原样自持，不被反写。
                        val skyIntent = Intent(context, SkyActivity::class.java).apply {
                            putExtra(SkyActivity.EXTRA_OBSERVER_LAT, host.controller.currentObserver.latDeg)
                            putExtra(SkyActivity.EXTRA_OBSERVER_LON, host.controller.currentObserver.lonDeg)
                            putExtra(SkyActivity.EXTRA_HORIZON_DIP_DEG, host.controller.currentHorizonDipDeg)
                            putExtra(SkyActivity.EXTRA_YAW_DEG, host.controller.handOffPose.yawDeg)
                            putExtra(SkyActivity.EXTRA_PITCH_DEG, host.controller.handOffPose.pitchDeg)
                        }
                        context.startActivity(skyIntent)
                    }
                },
        )
        // W912 闭环入口：顶栏「回放」跳转独立战役回放页（ReplayActivity）。
        BasicText(
            text = "回放",
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            // 14sp 纯文字裸热区只有 20dp 左右，小屏点不中；补竖向内距到 48dp 下限。
            // 同一条链上给读屏名字：BasicText 不会自动报无障碍名，视障用户听到的是一片空白。
            modifier = Modifier
                // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）；
                // 磨砂底 / 发丝描边 / 圆角走舆图共用浮层卡规格。
                .padding(start = 16.dp)
                .mapOverlayCard()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "战役回放" }
                .pointerInput(Unit) {
                    detectTapGestures {
                        // 壳内：切到推演（穿越）槽位，不起 Activity（返回栈只留一层壳）。
                        val switchSlot = onOpenReplay
                        if (switchSlot != null) {
                            switchSlot()
                            return@detectTapGestures
                        }
                        // 透传地球仪当前选中战役的 id；无当前战役 / id 空白时不带 extra，
                        // 回放页按既有口径回落种子战役，不崩、不白屏。
                        val replayIntent = Intent(context, ReplayActivity::class.java)
                        host.currentCampaign?.id?.takeIf { it.isNotBlank() }?.let {
                            replayIntent.putExtra(EXTRA_CAMPAIGN_ID, it)
                        }
                        context.startActivity(replayIntent)
                    }
                },
        )
        // 归位签：姿态 / 俯仰 / 相机距离回初始档；与其余签同 48dp 热区 + 读屏语义。
        BasicText(
            text = context.getString(io.legado.app.R.string.globe_reset_pose),
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier
                .padding(start = 16.dp)
                .mapOverlayCard()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = context.getString(io.legado.app.R.string.globe_reset_pose) }
                .pointerInput(Unit) {
                    detectTapGestures { host.resetPose() }
                },
        )
        // W938 闭环入口：顶栏「地图」跳转五槽舆图壳（球面 / 平面 / 沙盘 / 星空 / 穿越）。
        // 壳内隐藏：已经在壳里再开一个壳，会把返回栈堆成 壳→地球→壳，返回要点三次。
        if (!hostedInShell) BasicText(
            text = "地图",
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            // 14sp 纯文字裸热区只有 20dp 左右，小屏点不中；补竖向内距到 48dp 下限。
            // 同一条链上给读屏名字：BasicText 不会自动报无障碍名，视障用户听到的是一片空白。
            modifier = Modifier
                // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）；
                // 磨砂底 / 发丝描边 / 圆角走舆图共用浮层卡规格。
                .padding(start = 16.dp)
                .mapOverlayCard()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "舆图" }
                .pointerInput(Unit) {
                    detectTapGestures { context.startActivity(Intent(context, MapShellActivity::class.java)) }
                },
        )
        // N-020 道相入口：顶栏新增一枚国学签（与星图 / 回放 / 地图同排；不动既有签的手势与热区）。
        // 选中态明暗过渡走错峰浮入档（InkMotion.revealSpring）；再点回地相走 exitCosmo，快照 cosmo 归 null，图元零残留。
        val reduceMotion = rememberReduceMotion()
        val cosmoActive = snapshot.cosmo != null
        val cosmoTabAlpha by animateFloatAsState(
            targetValue = if (cosmoActive) 1f else CosmoParams.ANCHOR_ALPHA_DORMANT,
            animationSpec = InkMotion.revealSpring<Float>(reduceMotion),
            label = "cosmoTabAlpha",
        )
        BasicText(
            text = "国学",
            style = TextStyle(
                color = Color(GlobeTokens.brandGold).copy(alpha = cosmoTabAlpha),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            // 热区与读屏同其余顶栏签：48dp 下限 + 名字里带当前态，
            // 否则读屏只会念「国学」，用户不知道自己是在道相里还是在地相里。
            modifier = Modifier
                // 先占位再给高度下限：padding 写在 pointerInput 之前会把内距排除在可点区外，
                // 所以横向间距留给 padding，纵向热区交给 heightIn（高度进了可点区）；
                // 磨砂底 / 发丝描边 / 圆角走舆图共用浮层卡规格。
                .padding(start = 16.dp)
                .mapOverlayCard()
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = if (cosmoActive) "国学·道相已开，点击回地相" else "国学·点击进道相"
                }
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (cosmoActive) host.exitCosmo() else host.enterCosmo()
                    }
                },
        )
        // R2 相对论四段序列入口：签与覆盖层下沉 RelativityStageMount，壳内覆盖层不起 Activity
        // （与星图 / 回放 / 国学同排闭环口径）；未传舞台句柄时不占签位。
        relativityStage?.let { RelativityStageTab(it) }
        // 道相降档的可见交代：L1 起画面会少画图元，用户不知道就是「卡了」，只会觉得画面坏了。
        // 只在档位非 L0 时出现，平时不占位；文案与档位一一对应，禁止出现空档。
        // 位置从「读数段」提到「签段」：壳内这排是横滑容器，降档徽记必须落在首屏可见区，
        // 否则画面真降档时用户要横向滑一下才知道原因——状态提示藏在滚动之后等于没有。
        val degradeLevel = host.cosmoDegrade.level
        if (degradeLevel != CosmoDegrade.Level.L0) {
            BasicText(
                text = "画质降档 L${degradeLevel.ordinal}",
                style = TextStyle(
                    color = Color(GlobeTokens.textTertiary),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        // 壳内这排是横滑容器，weight 子项在无限宽约束下不被允许（Compose 会直接抛）；
        // 换成固定 24dp 缝，观测点 / 底图档位这两段读数靠横滑取用。
        if (!hostedInShell) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(24.dp))
        // 观测点口径明示：未取到定位时标长安示意，避免默认观测点被当成真实定位（§十三.5）。
        BasicText(
            text = if (observerIsDefault) "观测点 长安·示意" else "观测点 定位",
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                // 11sp 破 14sp 下限（§4.2.4 字号下限）：字号可以弱化到 tertiary 色，但不能破下限。
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = host.degradationLabel(snapshot.degradation),
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                // 档位徽记也要守字号下限：11sp 在小屏 + 200% 缩放下读不出来，弱化靠颜色不靠字号。
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/**
 * 回放页 Intent extra 键：透传地球仪当前选中战役 id。
 * 接收侧 [io.legado.app.ui.map.replay.ReplayActivity] 暂不读 extra（无战役时按既有口径回落种子战役）；
 * 键名在此单点维护，后续接收侧接线时按同一键名回读，禁止两侧另造键名。
 */
private const val EXTRA_CAMPAIGN_ID: String = "io.legado.app.extra.REPLAY_CAMPAIGN_ID"
