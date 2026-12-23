package io.legado.app.ui.map.inspect

/**
 * 星图天象与战役域对照面板的路由纯逻辑（纯 JVM，不持 Context、不构造 Intent）。
 *
 * 与 [io.legado.app.ui.map.host.MapShellEntryRouter] 同口径：选壳 key 裁决收口在本对象；
 * Intent 构造口全仓唯一为 [AstroInspectHostActivity.launchIntent]，入口方不自拼 extra 键、
 * 不引入第二种启动方式。非法 / 空白 / 未知 key → null，调用方不启动兜底面板。
 */
object AstroInspectRouter {

    /**
     * 纯裁决：[targetKey] 取 [AstroInspectTarget.key]。
     *
     * @return 合法面板目标；key 为 null / 空白 / 未知时返回 null。
     */
    fun resolve(targetKey: String?): AstroInspectTarget? = AstroInspectTarget.fromKey(targetKey)
}
