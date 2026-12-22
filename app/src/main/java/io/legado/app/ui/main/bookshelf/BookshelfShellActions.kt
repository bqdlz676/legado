// 书架页眉动作件：标题行与各印信 / 图标 / 视差开关按钮；
// 从 BookshelfScreen.kt 机械拆出，纯搬移未改行为。
package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

@Composable
internal fun ShelfHeader(
    bookCount: Int,
    onSearch: () -> Unit,
    parallaxOn: Boolean,
    parallaxAvailable: Boolean,
    onToggleParallax: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenSeal: () -> Unit = {},
    onSync: () -> Unit = {},
    filterActive: Boolean = false,
    onToggleFilter: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // 朱砂印
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ShelfTokens.textAccent),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "藏",
                    style = TextStyle(
                        color = ShelfTokens.bgPage,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = ShelfTokens.serifTitle,
                    ),
                )
            }
            BasicText(
                text = "落文书架",
                style = TextStyle(
                    color = ShelfTokens.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = ShelfTokens.titleWeight,
                    fontFamily = ShelfTokens.serifTitle,
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Q441：陀螺仪视差两态开关——暖金=开启随倾斜浮动，灰=关闭卡片静止；
            // 无传感器设备时置灰不可点（parallaxAvailable=false）。
            ParallaxToggleButton(
                active = parallaxOn,
                enabled = parallaxAvailable,
                onToggle = onToggleParallax,
            )
            // D25：搜索入口只开这一处（书架页下拉浮层），不再跳独立搜索页。
            SearchGlyphButton(onSearch)
            // R41：本地筛选面板开合；条件生效时「筛」印暖金高亮（filterActive）。
            FilterGlyphButton(filterActive, onToggleFilter)
            // R35 阅读留痕统计：页眉「痕」印拉起统计屏；无留痕由统计页自身空态承接。
            StatsGlyphButton(onOpenStats)
            // R35 军图聚合：页眉「图」印拉起舆图 / 战役 / 星象 / 纪年中枢半屏。
            GalleryGlyphButton(onOpenGallery)
            // R35 分组管理：页眉「组」印拉起分组 CRUD / 移书面板；无分组由面板自身空态承接。
            GroupManageGlyphButton(onOpenGroups)
            // 藏书印：页眉「印」印拉起藏书印半屏；印面 / 泥色 / 落印状态由 Sheet 内桥自持。
            SealGlyphButton(onOpenSeal)
            // B-13：同步链路未就绪（ShelfSyncGate.enabled=false）时不渲染同步环，避免常驻假按钮；
            // 就绪后挂回。点击未开启提示由 ShelfSyncGate 内部收口。
            if (ShelfSyncGate.enabled) {
                SyncGlyphButton(onSync)
            }
            // Y-04 复习微标：开关关闭时组件自隐；无记录显示待复习 0，不崩。
            ReviewBadge()
            BasicText(
                text = "共 ${bookCount} 卷",
                style = TextStyle(
                    color = ShelfTokens.textTertiaryReadable,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
    }
}

/**
 * Q441 视差开关按钮：右上角小「📱」两态——暖金=开启，云灰=关闭 / 无传感器置灰。
 * 为什么用 BasicText 字形：规格指定 📱 图标；配色只取书架 token，不用 Material 蓝紫。
 * @param enabled false（无传感器）时点击不响应，保持卡片静止，不报错。
 */
@Composable
private fun ParallaxToggleButton(
    active: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = when {
        active && enabled -> ShelfTokens.brandGold
        else -> ShelfTokens.textTertiary
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures(onTap = { onToggle() })
                }
            }
            .semantics {
                // 开关类控件的读屏口径：名称 + 角色 + 当前态 + 可点；状态用 stateDescription 表达，
                // 不用「📱」这类 emoji 代替语义（emoji 在不同 OEM 字形不一，且读屏会念成名不符实的物体）。
                contentDescription = "书架视差"
                role = Role.Switch
                stateDescription = if (active) "已开启" else "已关闭"
                if (enabled) {
                    onClick(label = if (active) "关闭" else "开启") {
                        onToggle()
                        true
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 自绘倾角字形：一根竖轴 + 左右两条斜线（倾斜的卡片），与全站细线描边语言一致，不引位图与 emoji。
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val stroke = 1.4.dp.toPx()
            val cx = size.width / 2f
            val top = size.height * 0.22f
            val bottom = size.height * 0.78f
            val halfW = size.width * 0.26f
            val lean = size.width * 0.10f
            // 左右两条斜线（未倾斜 / 倾斜两态用倾角差表达，开启时更斜）
            val dx = if (active) lean else lean * 0.35f
            drawLine(
                color = tint,
                start = androidx.compose.ui.geometry.Offset(cx - halfW, top + dx),
                end = androidx.compose.ui.geometry.Offset(cx - halfW, bottom - dx),
                strokeWidth = stroke,
            )
            drawLine(
                color = tint,
                start = androidx.compose.ui.geometry.Offset(cx + halfW, top - dx),
                end = androidx.compose.ui.geometry.Offset(cx + halfW, bottom + dx),
                strokeWidth = stroke,
            )
        }
    }
}

/** 页眉放大镜按钮：古铜描边圆环 + 斜柄，墨触无 ripple。 */
@Composable
private fun SearchGlyphButton(onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            // 48dp 触控目标：可视字形 20dp 不变，热区按无障碍下限放大，指腹与读屏都能点中。
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onSearch() })
            }
            // 读屏语义：纯 Canvas 字形没有文本可读，必须显式给名称、角色与点击动作，
            // 否则 TalkBack 只会念「按钮」或干脆跳过，搜索入口对看不见的人等于不存在。
            .semantics {
                contentDescription = "搜索书架与书源"
                role = Role.Button
                onClick(label = "打开搜索") {
                    onSearch()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val ring = 6.dp.toPx()
            val stroke = 1.4.dp.toPx()
            val cx = center.x - ring * 0.25f
            val cy = center.y - ring * 0.25f
            drawCircle(
                color = ShelfTokens.brandCopper,
                radius = ring,
                center = androidx.compose.ui.geometry.Offset(cx, cy),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
            )
            val handle = androidx.compose.ui.geometry.Offset(
                cx + ring * 0.72f,
                cy + ring * 0.72f,
            )
            drawLine(
                color = ShelfTokens.brandCopper,
                start = handle,
                end = androidx.compose.ui.geometry.Offset(
                    handle.x + 5.dp.toPx(),
                    handle.y + 5.dp.toPx(),
                ),
                strokeWidth = stroke,
            )
        }
    }
}

/**
 * R41 页眉「筛」印：展开 / 收起本地筛选面板；条件生效（active）时暖金底高亮，
 * 未选回落绢帛面云金字。48dp 触控热区，读屏带开合语义与选中态描述。
 */
@Composable
private fun FilterGlyphButton(active: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggle() })
            }
            .semantics {
                contentDescription = "书架筛选"
                role = Role.Button
                stateDescription = if (active) "筛选生效中" else "未筛选"
                onClick(label = if (active) "收起筛选" else "展开筛选") {
                    onToggle()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (active) ShelfTokens.brandGold.copy(alpha = 0.14f) else ShelfTokens.bgSurface),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "筛",
                style = TextStyle(
                    fontFamily = ShelfTokens.serifBody,
                    fontSize = 12.sp,
                    color = if (active) ShelfTokens.textAccent else ShelfTokens.brandGold,
                ),
            )
        }
    }
}

/**
 * R35 页眉印信按钮通用槽：48dp 触控热区 + 20dp 圆角印面，与搜索 / 视差按钮同一套触控与语义口径。
 * 〔为什么收一个私有件〕三入口仅印文 / 配色 / 读屏名不同，手势与语义样板重复三遍必然漂移；
 * 共用槽内仍逐件给 contentDescription / 角色 / 点击动作，不吞读屏语义。
 *
 * @param seal 印面单字（宋体衬线）
 * @param tint 印字色，只取书架 token
 * @param description 读屏名称
 * @param actionLabel 读屏点击动作
 */
@Composable
private fun ShelfHeaderSealButton(
    seal: String,
    tint: androidx.compose.ui.graphics.Color,
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            // 48dp 触控目标：可视印面 20dp 不变，热区按无障碍下限放大，口径与搜索按钮一致。
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            }
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick(label = actionLabel) {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ShelfTokens.bgSurface),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = seal,
                style = TextStyle(
                    fontFamily = ShelfTokens.serifBody,
                    fontSize = 12.sp,
                    color = tint,
                ),
            )
        }
    }
}

/** R35 阅读留痕统计入口：「痕」印，古铜描色；点击拉起统计页（无留痕空态在统计页内承接）。 */
@Composable
private fun StatsGlyphButton(onOpenStats: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "痕",
        tint = ShelfTokens.brandCopper,
        description = "阅读留痕统计",
        actionLabel = "打开统计页",
        onClick = onOpenStats,
        modifier = modifier,
    )
}

/** R35 军图聚合入口：「图」印，暖金色；点击拉起舆图 / 战役 / 星象 / 纪年中枢半屏。 */
@Composable
private fun GalleryGlyphButton(onOpenGallery: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "图",
        tint = ShelfTokens.brandGold,
        description = "军图舆图入口",
        actionLabel = "打开军图舆图",
        onClick = onOpenGallery,
        modifier = modifier,
    )
}

/** R35 分组管理入口：「组」印，暖金色；点击拉起分组 CRUD / 移书面板（无分组空态在面板内承接）。 */
@Composable
private fun GroupManageGlyphButton(onOpenGroups: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "组",
        tint = ShelfTokens.brandGold,
        description = "书架分组管理",
        actionLabel = "打开分组管理",
        onClick = onOpenGroups,
        modifier = modifier,
    )
}

/** 藏书印入口：「印」印，朱砂色；点击拉起藏书印半屏（印面 / 泥色 / 落印在 Sheet 内经桥驱动）。 */
@Composable
private fun SealGlyphButton(onOpenSeal: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "印",
        tint = ShelfTokens.textAccent,
        description = "藏书印",
        actionLabel = "打开藏书印",
        onClick = onOpenSeal,
        modifier = modifier,
    )
}

/**
 * 书架同步入口：同步环矢量图标（`ShelfActionIcons.sync`）。
 *
 * 为什么是图标而不是汉字印：同步环是切片-24 登记矢量件，与四枚汉字印信分列槽位；
 * 48dp 触控热区，图标 18dp 取古铜色档。云端同步链路未落地（见 [ShelfSyncGate.enabled]），
 * 点击由宿主回调弹未开启提示，本件不读同步状态、不做假接通。
 */
@Composable
private fun SyncGlyphButton(onSync: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            // 48dp 触控目标：与其余页眉印信同一热区下限；可视面 20dp 不变。
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onSync() })
            }
            .semantics {
                contentDescription = "书架同步"
                role = Role.Button
                onClick(label = "触发书架同步") {
                    onSync()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ShelfTokens.bgSurface),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(ShelfActionIcons.sync),
                colorFilter = ColorFilter.tint(ShelfTokens.brandCopper),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
