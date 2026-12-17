package io.legado.app.ui.book.info.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolSectionLabel
import io.legado.app.ui.components.ToolTextField

/**
 * 落文 · 书籍元信息编辑表单（Compose 自绘壳）。
 *
 * 对应旧 `BookInfoEditActivity` 表单：书名 / 作者 / 类型 / 封面链接 / 简介；
 * 换源封面走 `ChangeCoverDialog`，本地封面走文件选择契约，刷新封面回写链接。
 * 封面缩略图暂走素绢占位块（第三方图片库接线留待后续图层）。
 *
 * 布局规则单点读 [BookInfoEditLayoutContract.CURRENT]：字段列权重 / 起始边距、动作行等分
 * 权重 / 48dp 触达 / 单行截断 / 居中、简介 minLines=4 / top|start 对齐，均与旧
 * `activity_book_info_edit.xml` 逐槽位对齐；契约为纯 JVM data class，单测可直接断言。
 */
@Composable
fun BookInfoEditScreen(
    bookName: String,
    bookAuthor: String,
    bookTypeIndex: Int,
    coverUrl: String,
    bookIntro: String,
    onNameChange: (String) -> Unit,
    onAuthorChange: (String) -> Unit,
    onTypeChange: (Int) -> Unit,
    onCoverUrlChange: (String) -> Unit,
    onIntroChange: (String) -> Unit,
    onPickCover: () -> Unit,
    onSelectCover: () -> Unit,
    onRefreshCover: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    val layout = BookInfoEditLayoutContract.CURRENT
    ToolPageScaffold(
        title = "编辑书籍信息",
        onBack = onBack,
        actions = listOf(
            ToolAction(label = "保存", onClick = onSave),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(ComponentTokens.spaceSm),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            HeaderRow(
                bookName = bookName,
                bookAuthor = bookAuthor,
                onNameChange = onNameChange,
                onAuthorChange = onAuthorChange,
            )
            ToolSectionLabel(text = "类型")
            TypeChips(selectedIndex = bookTypeIndex, onSelect = onTypeChange)
            ToolTextField(label = "封面链接", value = coverUrl, onChange = onCoverUrlChange, placeholder = "封面链接")
            ActionRow(
                onPickCover = onPickCover,
                onSelectCover = onSelectCover,
                onRefreshCover = onRefreshCover,
            )
            ToolTextField(label = "简介", value = bookIntro, onChange = onIntroChange, multiLine = true, placeholder = "简介", minLines = layout.intro.minLines, gravityTopStart = true)
        }
    }
}

/** 封面 + 右侧书名/作者字段列；字段列权重与起始边距读契约。 */
@Composable
private fun HeaderRow(
    bookName: String,
    bookAuthor: String,
    onNameChange: (String) -> Unit,
    onAuthorChange: (String) -> Unit,
) {
    val fieldColumn = BookInfoEditLayoutContract.CURRENT.fieldColumn
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(90.dp)
                .height(130.dp)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgOverlay),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "封面",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        Column(
            modifier = Modifier
                .weight(fieldColumn.weight)
                .padding(start = fieldColumn.marginStartDp.dp),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            ToolTextField(label = "书名", value = bookName, onChange = onNameChange, placeholder = "书名")
            ToolTextField(label = "作者", value = bookAuthor, onChange = onAuthorChange, placeholder = "作者")
        }
    }
}

/** 封面动作行：三槽位等分权重、48dp 触达、单行尾部省略、内容居中；规则读契约。 */
@Composable
private fun ActionRow(
    onPickCover: () -> Unit,
    onSelectCover: () -> Unit,
    onRefreshCover: () -> Unit,
) {
    val actionRow = BookInfoEditLayoutContract.CURRENT.actionRow
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InkButton(text = "换源封面", onClick = onPickCover, variant = InkButtonVariant.GHOST, modifier = Modifier.weight(actionRow.shareWeight).heightIn(min = actionRow.minHeightDp.dp), labelMaxLines = actionRow.maxLines, labelOverflow = TextOverflow.Ellipsis)
        InkButton(text = "选择本地封面", onClick = onSelectCover, variant = InkButtonVariant.GHOST, modifier = Modifier.weight(actionRow.shareWeight).heightIn(min = actionRow.minHeightDp.dp), labelMaxLines = actionRow.maxLines, labelOverflow = TextOverflow.Ellipsis)
        InkButton(text = "刷新封面", onClick = onRefreshCover, variant = InkButtonVariant.GHOST, modifier = Modifier.weight(actionRow.shareWeight).heightIn(min = actionRow.minHeightDp.dp), labelMaxLines = actionRow.maxLines, labelOverflow = TextOverflow.Ellipsis)
    }
}

private val typeOptions = listOf(0 to "文本", 1 to "音频", 2 to "图片", 4 to "视频")

@Composable
private fun TypeChips(selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        typeOptions.forEach { (index, label) ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                    .background(if (selected) ComponentTokens.bgOverlay else ComponentTokens.bgSurface)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = label,
                    style = TextStyle(
                        color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    modifier = Modifier
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.width(ComponentTokens.spaceXs))
        }
    }
}
