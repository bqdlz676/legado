package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 阅读壳半屏面板互斥协调位：内容编辑 / 正文样式 / 排版三项同一时刻只允许一面板在场。
 *
 * 〔职责边界〕本类只持有「正文样式面板」「排版面板」两个在场协调位；编辑面板的开合真值在
 * [InkContentEditState.visible]，草稿 / 基线 / 搜索 / 磁盘读写仍归各原持有者，本类不碰。
 * 纯状态层，不持 Activity / Context，普通 JVM 可测。
 *
 * 〔不变式〕
 * 1. 样式面板在场位唯一事实源在本类 [styleVisible]；排版面板在场位在 [typoVisible]；
 *    不再用 Composition-local 布尔自写自读，接缝测试可直接读该真实位做互斥断言。
 * 2. 互斥口径：编辑 / 样式 / 排版三面板不得同时有两面在场。宿主「更多」菜单是唯一场外入口，
 *    打开任一面板前先收菜单；[styleVisible]、[typoVisible] 与 [InkContentEditState.visible]
 *    三个真实开合位不得同时为真，该不变式由接缝层测试钉住（同时打开的错误实现会让断言变红）。
 */
class InkPanelMutexState {

    /** 正文样式面板在场位；false 时样式半屏不组合遮罩与面板。 */
    var styleVisible by mutableStateOf(false)
        private set

    /** 排版面板在场位；false 时排版半屏不组合遮罩与面板。 */
    var typoVisible by mutableStateOf(false)
        private set

    /** 打开正文样式面板（宿主须已先关闭内容编辑 / 排版面板，不同时在场）。 */
    fun openStyle() {
        styleVisible = true
    }

    /** 关闭正文样式面板；只清样式侧开合位，不连带编辑 / 排版面板。 */
    fun closeStyle() {
        styleVisible = false
    }

    /** 打开排版面板（宿主须已先关闭内容编辑 / 正文样式面板，不同时在场）。 */
    fun openTypo() {
        typoVisible = true
    }

    /** 关闭排版面板；只清排版侧开合位，不连带编辑 / 样式面板。 */
    fun closeTypo() {
        typoVisible = false
    }
}
