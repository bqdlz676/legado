package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 阅读页「更多」轻菜单 ↔ 壳手势桥接位（X4 接线）。
 *
 * 〔为什么需要本桥〕壳层长按手势落在 [ReaderShellHost] 协议内（控制器侧），而更多菜单 /
 * 样式半屏挂载在 Activity `setContent` 组合层；装配件 [InkReaderBook] 本批不在改动域，
 * 不为传一个布尔额外穿越装配层。本件把「菜单在场」这一位提为同包可观察状态：壳侧长按
 * 写入，Activity 侧组合读取并挂载 [InkMoreMenuSheet]。
 *
 * 〔职责边界〕
 *  - 本件只持菜单开合一 bit；正文样式开合真值在 [InkPanelMutexState]（Activity 字段），
 *    内容编辑真值在 [InkContentEditState.visible]，草稿 / 配置 / 引擎读写仍归各原持有者；
 *  - 纯状态层，不持 Activity / Context / View，普通 JVM 可测；
 *  - 菜单与 D20 汇总面板的不同屏裁决在 Activity 组合层（开其一时收另一），本件不复制该裁决。
 */
object InkReaderMenuBridge {

    /** 「更多」轻菜单在场位；false 时 [InkMoreMenuSheet] 不组合遮罩与条目。 */
    var moreMenuVisible by mutableStateOf(false)
        private set

    /** 抬起菜单（壳长按手势入口调用）。 */
    fun openMoreMenu() {
        moreMenuVisible = true
    }

    /** 收起菜单：遮罩 / 返回 / 条目跳转后由 Activity 收口调用。 */
    fun closeMoreMenu() {
        moreMenuVisible = false
    }
}
