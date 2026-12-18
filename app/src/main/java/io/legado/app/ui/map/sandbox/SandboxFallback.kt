package io.legado.app.ui.map.sandbox

/**
 * 降级档位的三种空态原因。
 * 为什么把原因做成枚举而不是零散字符串：文案要逐字可核（规格 §三 给了三句），
 * 散在 UI 里写就必然出现三处措辞不一致，验收时无法逐字对照。
 */
enum class SandboxEmptyReason {
    /** 整份 JSON 不在盘上（未安装 / 被裁）。 */
    ASSET_MISSING,

    /** JSON 在，但 `places` 为空数组。 */
    PLACES_EMPTY,

    /** 有记录但关键字段缺失被读取器丢弃（`report.dropped > 0`）。 */
    FIELDS_DROPPED,
}

/**
 * 一档降级。`frameMs` / `frames` 是进入该档的门槛：连续 `frames` 帧整帧耗时超过 `frameMs` 才升档。
 * 为什么用「连续 N 帧」而不是「单帧超时」：单帧抖动（GC、系统抢占）会让人一路掉到 2D 平面图，
 * 观感比卡顿更差；连续 3 帧才说明是真的撑不住。
 */
data class SandboxDegradeStep(
    val order: Int,
    val frameMs: Float,
    val frames: Int,
    val name: String,
    val effect: String,
)

/**
 * 名著沙盘降级阶梯与空态文案（纯 JVM，无 Android 依赖）。
 *
 * 规格出处：`docs/规格-名著沙盘空间-v2.md` §三（降级五档顺序写死）与 §五（性能卡口）。
 * 五档顺序不许调换：先摘最贵的动效、最后才换渲染形态，因为换形态会改变用户对「这是沙盘」的认知。
 */
object SandboxFallback {

    /** 五档，order 递增＝越来越省。`NONE` 不在表内，null 即满效。 */
    val STEPS: List<SandboxDegradeStep> = listOf(
        SandboxDegradeStep(1, 16f, 3, "关雾层粒子", "只停粒子发射，布局、选中态、体块全不动"),
        SandboxDegradeStep(2, 18f, 3, "关云气与水瀑动效", "停云气漂移与水瀑循环，静态贴图仍在"),
        SandboxDegradeStep(3, 20f, 3, "降标签密度", "先隐藏 role=other，再隐藏 role=supporting；主体标签不动"),
        SandboxDegradeStep(4, 24f, 3, "体块留轮廓", "建筑只画轮廓线不填充，地形补丁保留"),
        SandboxDegradeStep(5, 30f, 3, "切 2D 平面图", "静态俯视图，仅平移缩放，事件与标签仍可点"),
    )

    /** 内存硬线（MB）：超过即直接落到第 5 档，不看帧耗时。 */
    const val MEMORY_LIMIT_MB: Int = 120

    /** 满效目标帧耗时（ms），对应 60fps。 */
    const val FRAME_TARGET_MS: Float = 16f

    /**
     * 由实测帧耗时与内存占用算当前应处档位。
     * @param frameMs 最近一帧整帧耗时（ms）
     * @param consecutiveOver 已连续超阈值的帧数
     * @param memoryMb 当前 PSS（MB）；无数据传 0
     * @return 应处的档位；null 表示满效
     */
    fun stepFor(frameMs: Float, consecutiveOver: Int, memoryMb: Int = 0): SandboxDegradeStep? {
        // 内存优先：内存爆了再省的动效也救不回来，直接切平面图
        if (memoryMb > MEMORY_LIMIT_MB) return STEPS.last()
        var hit: SandboxDegradeStep? = null
        for (s in STEPS) {
            if (frameMs > s.frameMs && consecutiveOver >= s.frames) hit = s
        }
        return hit
    }

    /** 空态文案（逐字，规格 §三）。改这句话等于改验收口径，改前先改规格。 */
    fun emptyText(reason: SandboxEmptyReason): String = when (reason) {
        SandboxEmptyReason.ASSET_MISSING -> "沙盘数据未安装，此为示意底图"
        SandboxEmptyReason.PLACES_EMPTY -> "沙盘数据未安装，此为示意底图 · 暂无地点数据"
        SandboxEmptyReason.FIELDS_DROPPED -> "数据不完整，已显示可识别部分"
    }

    /**
     * 由一次装载结果判断该不该出空态。
     * 为什么放在这里而不是读取器里：读取器只管解析，判「能不能画」是渲染前一步的事；
     * 两件事混在一起会让读取器返回 null 时无法区分「文件不在」和「文件空」。
     */
    fun emptyReasonOf(scene: LiteratureScene?, dropped: Int): SandboxEmptyReason? = when {
        scene == null -> SandboxEmptyReason.ASSET_MISSING
        !scene.usable -> SandboxEmptyReason.PLACES_EMPTY
        dropped > 0 -> SandboxEmptyReason.FIELDS_DROPPED
        else -> null
    }
}
