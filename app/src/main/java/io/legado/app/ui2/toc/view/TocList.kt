package io.legado.app.ui2.toc.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.toc.skeleton.TocMotion
import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.flatten

/**
 * 目录列表：把卷/章树深度优先展平后逐行渲染。
 * - 当前章由 [TocRow] 染描金色并画左侧暖金竖条；卷头加大字号、加深墨色。
 * - 每行按序号错峰入场（延迟上限见 [TocMotion.rowEnter]）。
 * - 点击某章回调其全局序号 [onPick]，由上层跳转阅读位置；本组件不持有选中态。
 * 空树时列表区为纸面底色，上层应叠加空态组件，不在此画占位行。
 */
@Composable
fun TocList(
    nodes: List<ChapterNode>,
    current: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val flat = flatten(nodes)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(spec.palette.paperBase))
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(flat) { index, node ->
            AnimatedVisibility(
                visible = true,
                enter = TocMotion.rowEnter(index),
            ) {
                TocRow(
                    node = node,
                    isCurrent = node.index == current,
                    onClick = { onPick(node.index) },
                )
            }
        }
    }
}
