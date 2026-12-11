package io.legado.app.ui.book.info.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            CoverPane(coverUrl = coverUrl, onPickCover = onPickCover, onSelectCover = onSelectCover, onRefreshCover = onRefreshCover)
            ToolTextField(label = "书名", value = bookName, onChange = onNameChange, placeholder = "书名")
            ToolTextField(label = "作者", value = bookAuthor, onChange = onAuthorChange, placeholder = "作者")
            ToolSectionLabel(text = "类型")
            TypeChips(selectedIndex = bookTypeIndex, onSelect = onTypeChange)
            ToolTextField(label = "封面链接", value = coverUrl, onChange = onCoverUrlChange, placeholder = "封面链接")
            ToolTextField(label = "简介", value = bookIntro, onChange = onIntroChange, multiLine = true, placeholder = "简介")
        }
    }
}

@Composable
private fun CoverPane(
    coverUrl: String,
    onPickCover: () -> Unit,
    onSelectCover: () -> Unit,
    onRefreshCover: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        Box(
            modifier = Modifier
                .width(96.dp)
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgOverlay),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "封面",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
            InkButton(text = "换源封面", onClick = onPickCover, variant = InkButtonVariant.GHOST)
            InkButton(text = "选择本地封面", onClick = onSelectCover, variant = InkButtonVariant.GHOST)
            InkButton(text = "刷新封面", onClick = onRefreshCover, variant = InkButtonVariant.GHOST)
        }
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
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    modifier = Modifier
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.width(ComponentTokens.spaceXs))
        }
    }
}
