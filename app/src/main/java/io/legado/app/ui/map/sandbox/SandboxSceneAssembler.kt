package io.legado.app.ui.map.sandbox

/**
 * 场景装配（纯 JVM）：把数据、地形、补丁、布点、高度串成一次渲染需要的全部事实。
 *
 * 为什么必须有这一层：本线已有七八个纯 JVM 小类，各自单独看都对，但没有任何一处
 * 知道「谁先谁后」。装配层是唯一持有顺序知识的地方：
 *
 *   数据 → 地形合成 → 布点 → 每个地点的高度 → 帧快照
 *
 * 少了它，这些类就是一堆孤儿：每个都能单测通过，却谁也接不进画面。
 * 这一层同时是「补丁 PNG 到底怎么参与地形」这个问题的答案——R-020-01 缺的就是这条链。
 *
 * 为什么补丁用灰度数组传、不用文件路径：读文件是 Android 的事，读完就该只剩数据。
 * 装配层只认数组，于是它本身也保持可单测。
 */
object SandboxSceneAssembler {

    /** 补丁灰度载体（解码结果，与 Android 无关）。 */
    class PatchGray(
        val gray: IntArray,
        val w: Int,
        val h: Int,
    ) {
        val valid: Boolean get() = w > 1 && h > 1 && gray.size >= w * h
    }

    /** 装配输入。base 是全市 DEM（可注入），patch 是局部补丁（可缺）。 */
    data class Input(
        val scene: LiteratureScene,
        val canvasW: Float,
        val canvasH: Float,
        val maxOnScreen: Int = 0,
        val base: TerrainElevation = TerrainElevation.Flat,
        val patch: PatchGray? = null,
        val patchBounds: CompositeTerrainElevation.PatchBounds? = null,
        val sceneId: Long = 0L,
    )

    /** 装配结果。heights 的键是地点 id，值为最终世界 Y。 */
    data class Assembled(
        val placed: List<PlacedNode>,
        val hiddenIds: List<String>,
        val heights: Map<String, Double>,
        val terrain: TerrainElevation,
        val snapshot: SandboxFrameSnapshot,
        val usable: Boolean,
    )

    /**
     * 主装配。
     *
     * 兜底顺序写死在这里，而不是散在调用方：
     * 无数据 / 画布非正 → usable=false（走空态，不抛）；
     * 补丁无效 → 退回 base；base 也没有 → 已经是 Flat。
     */
    fun assemble(input: Input): Assembled {
        val scene = input.scene
        if (!scene.usable || input.canvasW <= 0f || input.canvasH <= 0f) {
            return Assembled(
                placed = emptyList(),
                hiddenIds = scene.places.map { it.id },
                heights = emptyMap(),
                terrain = TerrainElevation.Flat,
                snapshot = SandboxFrameSnapshot(sceneId = input.sceneId, bookKey = scene.bookKey),
                usable = false,
            )
        }

        val terrain = composeTerrain(input)
        val bounds = worldBounds(scene.places)
        val nodes = scene.places.map {
            LayoutNode(id = it.id, x = it.x, y = it.y, role = roleOf(it), priority = priorityOf(it))
        }
        val layout = SandboxLayout.layout(
            canvasW = input.canvasW,
            canvasH = input.canvasH,
            worldMinX = bounds[0],
            worldMaxX = bounds[1],
            worldMinY = bounds[2],
            worldMaxY = bounds[3],
            nodes = nodes,
            maxOnScreen = input.maxOnScreen,
        )

        val heights = LinkedHashMap<String, Double>(scene.places.size)
        for (p in scene.places) {
            heights[p.id] = SandboxElevationCompose.compose(
                placeElevation = p.elevation,
                terrainHeight = terrain.heightAt(p.y, p.x),
            )
        }

        return Assembled(
            placed = layout.placed,
            hiddenIds = layout.hiddenIds,
            heights = heights,
            terrain = terrain,
            snapshot = SandboxFrameSnapshot(
                sceneId = input.sceneId,
                bookKey = scene.bookKey,
                camX = 0f,
                camY = 0f,
                camZoom = 1f,
                progress = 1f,
                selectedNodeId = null,
            ),
            usable = true,
        )
    }

    /**
     * 地形合成：补丁有效就叠在 base 上，无效就只有 base。
     *
     * 补丁的坐标域固定为 0..1 归一化平面——`LiteraturePlace.x/y` 也是这个域，
     * 所以不需要再做世界→补丁的换算，省掉一层容易错的映射。
     */
    fun composeTerrain(input: Input): TerrainElevation {
        val patch = input.patch
        if (patch == null || !patch.valid) return input.base
        val layer = SyntheticTerrainElevation.fromGray8(
            gray = patch.gray,
            w = patch.w,
            h = patch.h,
            minX = 0.0,
            maxX = 1.0,
            minY = 0.0,
            maxY = 1.0,
        )
        return CompositeTerrainElevation(input.base, layer, input.patchBounds)
    }

    /**
     * 世界包围盒 [minX, maxX, minY, maxY]。
     *
     * 单点或全部同坐标时范围为零，布局函数会直接返回空结果——那看起来像「数据没了」。
     * 所以这里给一个 ±1 的最小范围，让唯一的那个点仍然落在画布中央。
     */
    fun worldBounds(places: List<LiteraturePlace>): DoubleArray {
        if (places.isEmpty()) return doubleArrayOf(0.0, 1.0, 0.0, 1.0)
        var minX = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE
        for (p in places) {
            if (!p.x.isFinite() || !p.y.isFinite()) continue
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        if (minX > maxX) return doubleArrayOf(0.0, 1.0, 0.0, 1.0)
        if (maxX - minX < 1e-6) {
            minX -= 0.5
            maxX += 0.5
        }
        if (maxY - minY < 1e-6) {
            minY -= 0.5
            maxY += 0.5
        }
        return doubleArrayOf(minX, maxX, minY, maxY)
    }

    /**
     * 地点优先级：主建筑先布点。
     *
     * 为什么按 type 判而不按数据顺序：数据顺序是编辑顺序，跟「用户最可能先看谁」无关。
     * 宫/楼/塔先占位，园/亭次之，水与关隘最后——它们通常面积大、位置在边缘。
     */
    fun priorityOf(place: LiteraturePlace): Int = when (place.type) {
        "palace" -> 100
        "tower" -> 90
        "temple" -> 80
        "academy" -> 70
        "garden" -> 60
        "pavilion" -> 50
        "bridge", "tomb" -> 40
        "water" -> 30
        else -> 10
    }

    /** 布点 role 只影响同优先级内的排序档位，与人物 role 不是一回事。 */
    fun roleOf(place: LiteraturePlace): String = when (place.type) {
        "palace", "tower", "temple" -> "protagonist"
        "academy", "garden", "pavilion" -> "supporting"
        else -> "other"
    }
}
