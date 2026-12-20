package io.legado.app.ui.map.crossing.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.crossing.engine.CampaignController
import io.legado.app.ui.map.crossing.engine.RiskPreviewCardView
import io.legado.app.ui.map.crossing.engine.buildRiskPreviewCard
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.terrain.GeoProjection

/**
 * 名册 + 意图面板表壳（P1 选中态经回调上浮）。
 *
 * 职责：在册存活军队逐行陈列，三条手势通道（拖拽罗盘 / 长按静置 / 面板命中区）汇总于此；
 * 长按展开风险预演只读卡与 12 意图面板。纯展示子组件：不回写控制器，选中态（paletteFor）
 * 只在本壳内持有，抬手 / 点选后经 [onPickIntent] 回调上浮意图。
 */
@Composable
internal fun CorpsRoster(
    host: CampaignController,
    snapshot: TurnSnapshot,
    overrides: Map<String, Intent>,
    weatherCondition: String?,
    projection: GeoProjection,
    onPickIntent: (String, Intent) -> Unit,
) {
    // 空/缺失兜底：军队列表为空或全部溃散 → 明示「该回合无可选意图」，不崩不空白。
    val aliveCorps = snapshot.corps.filter { it.alive }
    if (aliveCorps.isEmpty()) {
        BasicText(
            text = "该回合无可选意图",
            style = TextStyle(
                color = Color(CrossingTokens.textTertiary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.semantics {
                contentDescription = "该回合无可选意图：军队列表为空或均已溃散"
            },
        )
        return
    }

    // 长按选中态随战役宿主键复位：换仗 / 重置换新控制器后旧 corpsId 不残留到新册。
    var paletteFor by remember(host) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        aliveCorps.take(6).forEach { corps ->
            CorpsRow(
                corps = corps,
                override = overrides[corps.id],
                onPickIntent = onPickIntent,
                onLongPress = { paletteFor = corps.id },
            )
        }

        // P2-9 风险预演只读卡：挂长按面板通道（与 paletteFor 同一选中军），只读投影——
        // 不写快照、不触 host.step、不改意图；与点选详情卡（detailFor）是第三套独立选中态，
        // 互不覆盖。预演卡在面板层级之上并列陈列，意图面板紧随其后。
        paletteFor?.let { corpsId ->
            val selectedCorps = aliveCorps.firstOrNull { it.id == corpsId }
                ?: snapshot.corps.firstOrNull { it.id == corpsId }
            // 风险预演只算一次：选中军 + 其余在册军交同一纯函数，卡片与摘要共用这份结论；
            // 快照 / 天候 / 投影任一变化才重算，面板内不再双重预估。
            val riskPreview = remember(selectedCorps, snapshot, weatherCondition, projection) {
                RiskPreviewWire.assessSelection(
                    selected = selectedCorps,
                    all = snapshot.corps,
                    weatherCondition = weatherCondition,
                    projection = projection,
                )
            }
            val riskCard = selectedCorps?.let { buildRiskPreviewCard(riskPreview) }
            riskCard?.let { card ->
                RiskPreviewCard(card = card, corpsId = corpsId, onDismiss = { paletteFor = null })
            }

            // 长按展开的意图面板：12 意图命中区全列，点选直改，不再走点按循环。
            val selected = overrides[corpsId]
                ?: aliveCorps.firstOrNull { it.id == corpsId }?.intent
            BasicText(
                text = RiskPreviewWire.summarize(riskPreview),
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 10.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .semantics {
                        contentDescription = "风险预演：${RiskPreviewWire.summarize(riskPreview)}"
                    },
            )
            IntentPalette(
                selected = selected,
                onPick = { intent ->
                    onPickIntent(corpsId, intent)
                    paletteFor = null
                },
                onDismiss = { paletteFor = null },
            )
        }
    }
}

/**
 * 单支军队名册行：拖拽预览向量为行内局部状态，手指拖动只触发本行重组；
 * 抬手 / 取消时把最终意图交回调上浮，不在名册壳层状态挂每帧写入。
 */
@Composable
private fun CorpsRow(
    corps: CorpsView,
    override: Intent?,
    onPickIntent: (String, Intent) -> Unit,
    onLongPress: () -> Unit,
) {
    // 行内拖拽预览向量：仅本行读取，避免拖动帧上抬整支名册壳层重组；按部队 id 键复位，
    // 换仗 / 册内换军后旧向量不残留到新条目。
    var dragVector by remember(corps.id) { mutableStateOf<Offset?>(null) }
    // 数据层口径：未观测敌军 intent 已掩码为 null（见 CampaignController.toView）；
    // 壳层不另建一套视野 / 情报判断，只按 `observed` 单一分支渲染未探明态或真实意图。
    val current = override ?: corps.intent
    val spec = IntentGestureMap.entries[current]
    val dialPreview = dragVector?.let { dialIntent(it.x, it.y) }
    // 意图改写高亮走 spring（复用对比行 reveal 口径）；禁固定 delay 硬切，连拖不跳帧。
    val intentAlpha by animateFloatAsState(
        targetValue = if (override != null) 1f else 0f,
        animationSpec = springFor(SpringRole.INTENT_OVERRIDE),
        label = "intent-override-alpha",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = buildString {
                    append("${corps.name}，")
                    if (!corps.observed) {
                        // 未探明态：数据层已不下发意图，无障碍描述同样只读盲区占位文案。
                        append(corps.blindZoneLabel ?: DEFAULT_BLIND_ZONE_LABEL)
                    } else {
                        append("当前意图${current?.label() ?: "未知"}。")
                        if (corps.routeDegraded) append("本回合侧翼路线被迫降级绕行。")
                        if (spec != null) append("上下左右拖拽调整方向，长按展开意图面板。")
                    }
                }
            }
            // 长按通道：静止按住展开意图面板（不改写意图）。
            .pointerInput(corps.id) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                )
            }
            // 拖拽通道：累积向量，抬手时交纯函数按八向罗盘归位。
            .pointerInput(corps.id) {
                detectDragGestures(
                    onDragStart = { dragVector = Offset.Zero },
                    onDragEnd = {
                        dragVector?.let { v ->
                            when (val r = resolveGesture(GestureInput(v.x, v.y, 0L, 1))) {
                                is GestureResult.Pick -> onPickIntent(corps.id, r.intent)
                                else -> Unit
                            }
                        }
                        dragVector = null
                    },
                    onDragCancel = { dragVector = null },
                    onDrag = { change, amount ->
                        change.consume()
                        // 预览向量钳到 maxDragPx：超长拖不放大预览，判定仍只看角度。
                        val next = (dragVector ?: Offset.Zero) + amount
                        val cap = DefaultGestureThresholds.maxDragPx
                        dragVector = Offset(
                            next.x.coerceIn(-cap, cap),
                            next.y.coerceIn(-cap, cap),
                        )
                    },
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = corps.name,
            style = TextStyle(
                color = pieceColor(corps.role),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.width(72.dp),
        )
        BasicText(
            text = "兵力 ${corps.strength.round1()}｜${corps.morale.label()}",
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 11.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        if (!corps.observed) {
            // 单一展示分支：数据层已把未观测敌军的 intent / 目标点掩码为 null，此处只渲染
            // 未探明占位文案；不再在壳层二次推断敌方意图，避免两层遮罩互相打架。
            BasicText(
                text = corps.blindZoneLabel ?: DEFAULT_BLIND_ZONE_LABEL,
                style = TextStyle(
                    color = Color(CrossingTokens.textTertiary),
                    fontSize = 10.sp,
                ),
            )
        } else {
            BasicText(
                text = (dialPreview ?: current)?.label() ?: "未知",
                style = TextStyle(
                    color = Color(CrossingTokens.brandGold),
                    fontSize = 11.sp,
                ),
                modifier = Modifier.alpha(0.55f + 0.45f * intentAlpha),
            )
            // B8R4：侧翼路线被迫降级（加价绕行 / 折线兜底）时挂朱砂小标识，与战役级
            // 「演示降级」（host.degraded，载入兜底）作用域不同：本条只标单支军队本回合路线。
            if (corps.routeDegraded) {
                BasicText(
                    text = "降级·绕行",
                    style = TextStyle(
                        color = Color(CrossingTokens.textAccent),
                        fontSize = 10.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

/**
 * 意图面板：12 枚命中区两排陈列；每枚带一句话无障碍语义，点选经纯函数校验区码后落定。
 */
@Composable
private fun IntentPalette(
    selected: Intent?,
    onPick: (Intent) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IntentGestureMap.entries.keys.chunked(6).forEach { rowIntents ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowIntents.forEach { intent ->
                    val spec = IntentGestureMap.entries.getValue(intent)
                    val active = intent == selected
                    val chipAlpha by animateFloatAsState(
                        targetValue = if (active) 1f else 0f,
                        animationSpec = springFor(SpringRole.PALETTE_CHIP),
                        label = "intent-chip-alpha",
                    )
                    BasicText(
                        text = intent.label(),
                        style = TextStyle(
                            color = if (active) {
                                Color(CrossingTokens.brandGold)
                            } else {
                                Color(CrossingTokens.textSecondary)
                            },
                            fontSize = 11.sp,
                        ),
                        modifier = Modifier
                            .semantics { contentDescription = spec.semantics }
                            .background(
                                Color(CrossingTokens.brandGold).copy(alpha = 0.10f + 0.25f * chipAlpha),
                                RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .pointerInput(intent) {
                                detectTapGestures {
                                    val zone = IntentGestureMap.zoneLabel(intent)
                                    when (val r = resolveGesture(GestureInput(0f, 0f, 0L, 1, zone))) {
                                        is GestureResult.Pick -> onPick(r.intent)
                                        GestureResult.Ignored -> onDismiss()
                                        GestureResult.OpenPalette -> Unit
                                    }
                                }
                            },
                    )
                }
            }
        }
    }
}

/**
 * P2-9 风险预演只读卡：只读展示预演结论（档位 / 接触预判 / 疲劳走向 / 士气风险 / 日行预算 /
 * 敌我观测计数 / 旗标）；不持有引擎状态、不回写控制器。关闭只清 paletteFor 长按选中态，
 * 不动 detailFor 点选详情态。无障碍描述与可见文案同口径（[RiskPreviewCardView.semantics]）。
 */
@Composable
private fun RiskPreviewCard(
    card: RiskPreviewCardView,
    corpsId: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.94f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(12.dp)
            .semantics { contentDescription = card.semantics },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = card.tierLabel,
                style = TextStyle(
                    color = Color(CrossingTokens.brandGold),
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "关闭",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.pointerInput(corpsId) {
                    detectTapGestures { onDismiss() }
                },
            )
        }
        card.lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = line.label,
                    style = TextStyle(
                        color = Color(CrossingTokens.brandGold),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.width(72.dp),
                )
                BasicText(
                    text = line.value,
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
        if (card.flagLabels.isNotEmpty()) {
            BasicText(
                text = "旗标：${card.flagLabels.joinToString("、")}",
                style = TextStyle(
                    color = Color(CrossingTokens.textAccent),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}
