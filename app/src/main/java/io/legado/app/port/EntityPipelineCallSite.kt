package io.legado.app.port

/**
 * [io.legado.app.core.port.EntityPipeline] 调用方改造点登记。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径
 * 复核（R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类与具体
 * Provider 实现类名；消费方只持有 core 接口类型。
 */
object EntityPipelineCallSite {

    /**
     * 一条调用点登记。
     *
     * @param location 调用方位置标识（包 / 页面 / 编排器官）。
     * @param consumes 调用方应持有的 core 端口类型全限定名。
     * @param legacyConcrete 改造前直连的具体件（接线后不得在调用方出现）。
     * @param note 改造口径与注意事项。
     */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单；按阅读页实体编排 → 搜索编排顺序登记。 */
    val sites: List<Site> = listOf(
        Site(
            location = "阅读页正文实体编排（待接线）",
            consumes = "io.legado.app.core.port.EntityPipeline",
            legacyConcrete = "EntityProvider / EntityIndex / PersonRelationProvider / MeasureProvider",
            note = "编排调用只拿 List<EntityHit>；调用方不得持有具体 Provider 类型，命中下标按字符下标回切原文。",
        ),
        Site(
            location = "搜索 / 名物切卡编排（待接线）",
            consumes = "io.legado.app.core.port.EntityPipeline",
            legacyConcrete = "EntityIndex / EntityProvider",
            note = "四类识别结果由编排层合并；单类缺件留空态，不拖垮其余类别。",
        ),
    )
}
