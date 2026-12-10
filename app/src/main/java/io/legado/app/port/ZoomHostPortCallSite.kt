package io.legado.app.port

/**
 * [io.legado.app.core.port.ZoomHostPort] 调用方改造点登记（FU-303）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径复核
 * （R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类与旧视图缩放通道类名；
 * 消费方只认 [ZoomHostPort]，上下限取自设置，越界回弹到端点。
 *
 * 清单来源：2026-12-05 基线 `grep -n "onScale\\|setMaxScale\\|coerceIn"
 * app/src/main/java/io/legado/app/ui/widget/image app/src/main/java/io/legado/app/ui/book/manga
 * app/src/main/java/io/legado/app/ui/map/globe --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object ZoomHostPortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单。 */
    val sites: List<Site> = listOf(
        Site(
            location = "app/src/main/java/io/legado/app/ui/widget/image/PhotoView.kt:183",
            consumes = "io.legado.app.core.port.ZoomHostPort",
            legacyConcrete = "PhotoView.setMaxScale(mMaxScale)",
            note = "上限由设置注入；下限设置槽无先例，接线前 minBoundWired=false（TODO(R3)）。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/widget/image/PhotoView.kt:1242",
            consumes = "io.legado.app.core.port.ZoomHostPort",
            legacyConcrete = "PhotoView.ScaleGestureListener.onScale(detector)",
            note = "捏合系数与 focusX/focusY(:1250) 透传端口；聚焦点转归一坐标，不携 PointF 句柄。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/manga/recyclerview/WebtoonRecyclerView.kt:209",
            consumes = "io.legado.app.core.port.ZoomHostPort",
            legacyConcrete = "WebtoonRecyclerView.onScale(scaleFactor)",
            note = "条漫系数回弹口径改走端口；:211-214 私有常量钳位不再各自复算。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/map/globe/scene/GlobeScene.kt:87",
            consumes = "io.legado.app.core.port.ZoomHostPort",
            legacyConcrete = "GlobeScene.zoom(scaleFactor) / cameraDistance coerceIn",
            note = "地球相机距离比钳位对照件；端口只承系数 + 聚焦点快照，不改其仪态曲线。",
        ),
    )
}
