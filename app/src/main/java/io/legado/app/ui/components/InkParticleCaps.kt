package io.legado.app.ui.components

/**
 * 落文场景 · Three.js / 自绘粒子四档上限（切片-03「落文场景 | Three.js 内容 | 粒子上限 | 帧率底线」表逐字）。
 *
 * 切片-03 原表：
 *  - 启动页 | 墨滴坠落 + 金粉粒子 | 上限 60 | 底线 55fps
 *  - 阅读页背景 | 水墨氛围粒子（极淡，不高于 #000 8%） | 上限 40 | 底线 60fps，否则降级到静态
 *  - 地图 3D 地形 | 高程地形 + 光柱 + 粒子上升 + 冲击环 | 上限 200 | 底线 45fps
 *  - 纪年金环 | 环形粒子 + 流动数字粒子 | 上限 80 | 底线 55fps
 *
 * 本件只收「上限颗数 + 帧率底线」两类契约值，纯 JVM（不引 Android / Compose），可直接跑单测。
 * 各渲染域自己的常规裁剪值 / 低配减半值照旧留在域内 token；只要不越过本档上限即合法，
 * 不为对齐本档硬抬渲染颗数（抬颗数会顶掉帧率底线）。
 */
object InkParticleCaps {

    /** 启动页：墨滴坠落 + 金粉粒子；帧率底线 55fps（切片-03）。 */
    const val STARTUP: Int = 60

    /** 阅读页背景：水墨氛围粒子（极淡，不高于 #000 8%）；帧率底线 60fps，否则降级到静态（切片-03）。 */
    const val READER: Int = 40

    /** 地图 3D 地形：高程地形 + 光柱 + 粒子上升 + 冲击环；帧率底线 45fps（切片-03）。 */
    const val MAP: Int = 200

    /** 纪年金环：环形粒子 + 流动数字粒子；帧率底线 55fps（切片-03）。 */
    const val CHRONO: Int = 80

    /** 启动页帧率底线（fps）。 */
    const val STARTUP_FPS_FLOOR: Int = 55

    /** 阅读页帧率底线（fps）；跌破即按切片-03 降级到静态氛围。 */
    const val READER_FPS_FLOOR: Int = 60

    /** 地图 3D 帧率底线（fps）。 */
    const val MAP_FPS_FLOOR: Int = 45

    /** 纪年金环帧率底线（fps）。 */
    const val CHRONO_FPS_FLOOR: Int = 55

    /** 四档上限清单，供「档位齐全 / 互不撞值」类自检遍历。 */
    val allCaps: List<Pair<String, Int>> = listOf(
        "STARTUP" to STARTUP,
        "READER" to READER,
        "MAP" to MAP,
        "CHRONO" to CHRONO,
    )

    /** 四档帧率底线清单，与 [allCaps] 同位对应。 */
    val allFpsFloors: List<Pair<String, Int>> = listOf(
        "STARTUP" to STARTUP_FPS_FLOOR,
        "READER" to READER_FPS_FLOOR,
        "MAP" to MAP_FPS_FLOOR,
        "CHRONO" to CHRONO_FPS_FLOOR,
    )
}
