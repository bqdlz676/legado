package io.legado.app.ui.map.guide

/**
 * 引导步骤（资源层模型，纯 JVM）。
 *
 * @param id 步骤稳定标识，便于埋点与顺序追溯
 * @param title 步骤标题（短句，衬线口径）
 * @param body 步骤正文说明
 * @param anchor 语义锚点名（compass / scale / gesture 等）；不写死像素坐标，由 HUD 层按语义定位
 */
data class GuideStep(
    val id: String,
    val title: String,
    val body: String,
    val anchor: String,
)

/**
 * 引导脚本：一次地图新手引导的全部步骤。
 *
 * @param id 脚本标识，区分沙盘 / 地球 / 星空等不同引导包
 * @param version 资源版本号，便于后续内容迁移与缓存比对
 * @param steps 有序步骤列表；空列表由资源层判为 [GuideResourceOutcome.Empty]
 */
data class GuideScript(
    val id: String,
    val version: Int,
    val steps: List<GuideStep>,
)

/**
 * 资源读取结果（kill switch 显式枚举，可断言）。
 *
 * [Ready] 资源可用；[Missing] 文件缺失或读不出；[Invalid] JSON 坏或结构非法；
 * [Empty] 合法但步骤列表为空。后三者一律静默不展示、不阻断进入地图。
 */
sealed class GuideResourceOutcome {

    /** 资源可用：script 为解析后的引导脚本。 */
    data class Ready(val script: GuideScript) : GuideResourceOutcome()

    /** 资源文件缺失 / 读取失败。 */
    object Missing : GuideResourceOutcome()

    /** JSON 解析失败或结构不符合契约。 */
    object Invalid : GuideResourceOutcome()

    /** 结构合法但步骤列表为空。 */
    object Empty : GuideResourceOutcome()
}
