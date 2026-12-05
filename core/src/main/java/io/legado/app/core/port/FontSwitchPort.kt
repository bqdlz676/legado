package io.legado.app.core.port

/**
 * 字体切换端口（FU-218）。
 *
 * 依赖关系：本端口依赖 FU-222 字体端口（同树落盘件为 `Font2Port`，句柄 DTO
 * `FontHandle`）。字体解析 / 加载归 `Font2Port`，本端口只以 [FontRef] 标识对接，
 * 不持有 `Font2Port` 实例；接线阶段由 Host 把 `Font2Port` 解析结果桥到本端口，
 * [FontRef.family] 与 `FontHandle.identity` 同口径。
 *
 * 行高口径：切字后的行高重算在 Host 侧完成；本端口与视觉侧都不重新测量行高，
 * 视觉侧只接收切换结果并按 Host 重排后的版式绘制。
 *
 * 损坏口径：解析失败 / 切换失败时不外抛异常，[switchFont] 在实现内收敛，
 * [alertCode] 留下非空告警码；健康切换后为 `null`。
 *
 * 单位与参数顺序：
 *  - [switchFont] 入参顺序固定为 `font`；
 *  - [FontRef.family] 为字体族标识，[FontRef.variant] 为字形变体标识（粗细 / 斜体等），
 *    具体取值由 FU-222 FontPort 的标识约定解释，端口不绑定平台字体对象类型。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface FontSwitchPort {

    /** 当前生效字体标识；未设置返回 `null`。 */
    fun currentFont(): FontRef?

    /** 请求切到 [font]；空标识 / 同标识按无操作收敛，失败不外抛。 */
    fun switchFont(font: FontRef)

    /** 最近一次切换留下的告警码；健康切换返回 `null`。约定见 [Companion]。 */
    fun alertCode(): String?

    /** 告警码约定：端口与实现 / 测试共用同一套字面量。 */
    companion object {
        /** 字体解析失败，未能定位可用字体。 */
        const val ALERT_UNRESOLVED: String = "FONT_UNRESOLVED"

        /** 切换请求执行失败（写入或应用被 Host 拒绝）。 */
        const val ALERT_SWITCH_FAILED: String = "FONT_SWITCH_FAILED"
    }
}

/**
 * 字体标识引用；与 FU-222 FontPort 的字体标识字段对齐。
 *
 * @property family 字体族标识。
 * @property variant 字形变体标识（粗细 / 斜体等）；无变体要求为空串。
 */
data class FontRef(
    val family: String,
    val variant: String,
)
