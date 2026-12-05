package io.legado.app.port

import io.legado.app.core.port.FontRef
import io.legado.app.core.port.FontSwitchPort

/**
 * [FontSwitchPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 字体配置写入：
 *    `app/src/main/java/io/legado/app/ui/book/read/config/ReadStyleDialog.kt:219`
 *    `ReadBookConfig.textFont = path`
 *  - 样式重算时取字体：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt:281`
 *    `typeface = getTypeface(ReadBookConfig.textFont)`
 *  - 字体配置字段：
 *    `app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt:469`
 *    `var textFont: String`
 *
 * TODO(R3 接线)：把 `switchFont` 桥到 FU-222 `Font2Port` 的字体解析 / 加载结果，再回写
 * ReadBookConfig.textFont；行高重算留 Host 侧。在核实可调用的既有 API 之前，本类不
 * 臆造仓库 / 配置方法名。当前实现：`switchFont` 静默收束、不外抛；`currentFont` 返回
 * 显式失败态 `null`，[alertCode] 为 `null`。core 侧消费方只依赖 [FontSwitchPort]
 * 接口，grep 不到本实现类名（R4）。
 */
class FontSwitchAdapter : FontSwitchPort {

    override fun currentFont(): FontRef? = null

    override fun switchFont(font: FontRef) {
        // TODO(R3)：接 FU-222 Font2Port 解析与配置回写；无已核实 API 前不落字，失败不外抛。
    }

    override fun alertCode(): String? = null
}
