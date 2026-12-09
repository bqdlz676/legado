package io.legado.app.ui.rss.subscription.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.RuleSub
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssCinnabar
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssMonoFamily
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · 规则订阅 Compose 新壳。
 *
 * 书卷条目：规则名 + 地址（等宽）+ 类型标签；自动更新以暖金小点标注。单击按类型拉起
 * 对应导入对话框（书源 / RSS 源 / 替换规则），动作编辑 / 删除交宿主旧对话框逻辑。
 * 排序回写仍在宿主 DAO，壳内不复制顺序状态。
 */
@Composable
fun RuleSubShell(
    subs: List<RuleSub>,
    onAdd: () -> Unit,
    onOpen: (RuleSub) -> Unit,
    onEdit: (RuleSub) -> Unit,
    onDelete: (RuleSub) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(rssPaper)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(rssSurface).padding(rssGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "规则订阅",
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 18.sp, color = rssInk),
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(rssPaper)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onAdd() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                BasicText(
                    text = "新增",
                    style = TextStyle(fontFamily = rssSerifFamily, fontSize = 13.sp, color = rssGold),
                )
            }
        }
        when {
            subs.isEmpty() -> RssEmptyState(
                title = "暂无规则订阅",
                subtitle = "新增一条规则订阅，定期拉取并更新对应规则",
                actionLabel = "新增",
                onAction = onAdd,
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                verticalArrangement = Arrangement.spacedBy(rssGap),
            ) {
                items(subs, key = { it.id }) { sub ->
                    RuleSubRow(
                        sub = sub,
                        onOpen = { onOpen(sub) },
                        onEdit = { onEdit(sub) },
                        onDelete = { onDelete(sub) },
                    )
                }
            }
        }
    }
}

/** 类型标签文案：0 书源 / 1 RSS 源 / 2 替换规则；未知类型回退序号。 */
private fun typeLabel(type: Int): String = when (type) {
    0 -> "书源"
    1 -> "RSS 源"
    2 -> "替换规则"
    else -> "类型 $type"
}

/** 规则条目：书脊 + 名称 / 地址 / 类型；右侧编辑 / 删除动作点。 */
@Composable
private fun RuleSubRow(
    sub: RuleSub,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onOpen() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = sub.name.ifBlank { sub.url },
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssInk),
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = sub.url,
                style = TextStyle(fontFamily = rssMonoFamily, fontSize = 12.sp, color = rssTertiary),
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = typeLabel(sub.type),
                    style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssSecondary),
                )
                if (sub.autoUpdate) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(6.dp).height(6.dp).clip(RoundedCornerShape(50)).background(rssGold))
                    Spacer(Modifier.width(6.dp))
                    BasicText(
                        text = "自动更新",
                        style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssGold),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onEdit() }
                .padding(8.dp),
        ) {
            BasicText(
                text = "编辑",
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssSecondary),
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onDelete() }
                .padding(8.dp),
        ) {
            BasicText(
                text = "删除",
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssCinnabar),
            )
        }
    }
}
