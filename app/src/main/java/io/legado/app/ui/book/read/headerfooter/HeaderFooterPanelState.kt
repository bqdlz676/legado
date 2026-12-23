package io.legado.app.ui.book.read.headerfooter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 页眉 / 页脚面板在场协调位（X113）。
 *
 * 〔为什么独立成件〕既有三向互斥位在 `ink/InkPanelMutexState.kt`（样式 / 排版在场位，本批禁改）；
 * 本面板是「更多」菜单下的第四条目，开合位单独持有，不回改既有互斥状态层。宿主 Activity
 * 在打开本面板前收口其余面板（编辑 / 样式 / 排版），不同屏叠加；本类只持开合 1 bit。
 *
 * 纯状态层：不持 Activity / Context / View，普通 JVM 可测；草稿 / 配置 / 引擎读写仍归各原持有者。
 */
class HeaderFooterPanelState {

    /** 面板在场位；false 时半屏不组合遮罩与面板。 */
    var visible by mutableStateOf(false)
        private set

    /** 打开面板（宿主须已先收口其余面板，不同时在场）。 */
    fun open() {
        visible = true
    }

    /** 关闭面板；只清本侧开合位，不连带其余面板。 */
    fun close() {
        visible = false
    }
}
