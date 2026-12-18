package io.legado.app.ui.map.sandbox.atlas

/** 图集失败原因：装箱失败 / 纹理加载失败 / 显存压力信号。 */
enum class AtlasFailureReason { PACK_FAILED, LOAD_FAILED, GPU_MEMORY_PRESSURE }

/** 渲染路径：图集合批 / 单张纹理慢渲染。 */
enum class RenderMode { ATLAS_BATCHED, SINGLE_TEXTURE_SLOW }

/**
 * 图集回落策略（纯 JVM）。
 *
 * 规格 MAP-ATLAS-01 kill switch：图集失败回落单张纹理慢渲染；下次成功恢复图集合批。
 * 本策略只管路径选择与原因记录：不隐藏地图、不留空白、不削减粒子或核心画质；
 * 粒子数 / 特效档位由其余模块按规格裁决，本件不碰。
 */
class AtlasFallbackPolicy {

    /** 当前渲染路径，默认图集合批。 */
    var mode: RenderMode = RenderMode.ATLAS_BATCHED
        private set

    /** 最近一次失败原因；处于合批路径时为 null。 */
    var lastFailure: AtlasFailureReason? = null
        private set

    /**
     * 累计失败次数，供壳层提示与后台重试参考。
     * 语义：策略生命周期内累计计数，[onAtlasSuccess] 不归零——反复降级本身是「图集路径持续
     * 不可用」的诊断信号，成功后归零会抹掉该信号；若后续需要滑动窗口重试预算，由壳层另设
     * 窗口计数器，不在本策略内清零。
     */
    var failureCount: Int = 0
        private set

    /** 图集路径就绪（装箱 / 加载 / 显存均正常）：恢复合批，清原因；failureCount 保留累计值。 */
    fun onAtlasSuccess() {
        mode = RenderMode.ATLAS_BATCHED
        lastFailure = null
    }

    /** 图集路径失败：降级单张纹理慢渲染并记录原因；不清空已渲染内容。 */
    fun onAtlasFailure(reason: AtlasFailureReason) {
        mode = RenderMode.SINGLE_TEXTURE_SLOW
        lastFailure = reason
        failureCount++
    }

    /** 是否处于降级路径。 */
    val isFallback: Boolean
        get() = mode == RenderMode.SINGLE_TEXTURE_SLOW
}
