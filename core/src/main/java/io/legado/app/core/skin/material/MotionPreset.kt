package io.legado.app.core.skin.material

/**
 * spring 阻尼 / 刚度 / 时长三档档位，按动效场景取。
 *
 * 为什么按场景分档：点按反馈要干脆回弹，滚动跟手要软而跟，面板开合要稳而不飘；三档各自锁死
 * 阻尼、刚度、时长，渲染层直接驱动 spring，core 不跑动画、不读时钟。数值对齐既有内置 motion
 * 取向（短 150 / 中 250 / 长 400 ms）。
 */
enum class MotionScene {
    /** 点按 / 选中反馈：短档，回弹最快。 */
    TAP,

    /** 滚动 / 拖拽跟随：中档，跟手不生硬。 */
    SCROLL,

    /** 面板 / 抽屉开合：长档，沉稳到位。 */
    PANEL,
}

/**
 * 单档弹簧参数快照。
 * @property damping 阻尼系数 ≥0；越大越不易过冲。
 * @property stiffness 刚度 ≥0；越大回位越快。
 * @property durationMs 时长档（毫秒）≥0；[0] 表示瞬时切换。
 */
data class MotionPreset(
    val damping: Float,
    val stiffness: Float,
    val durationMs: Int,
) {

    /** 非法值收束：阻尼 / 刚度不为负，时长不为负；越界按最近值钳回。 */
    fun normalized(): MotionPreset = copy(
        damping = damping.coerceAtLeast(0f),
        stiffness = stiffness.coerceAtLeast(0f),
        durationMs = durationMs.coerceAtLeast(0),
    )

    companion object {
        /** 点按短档。 */
        val TAP: MotionPreset = MotionPreset(damping = 0.7f, stiffness = 380f, durationMs = 150)

        /** 滚动中档。 */
        val SCROLL: MotionPreset = MotionPreset(damping = 0.75f, stiffness = 320f, durationMs = 250)

        /** 面板长档。 */
        val PANEL: MotionPreset = MotionPreset(damping = 0.7f, stiffness = 260f, durationMs = 400)

        /** 按场景取档；场景枚举全覆盖，无未知分支。 */
        fun forScene(scene: MotionScene): MotionPreset = when (scene) {
            MotionScene.TAP -> TAP
            MotionScene.SCROLL -> SCROLL
            MotionScene.PANEL -> PANEL
        }
    }
}
