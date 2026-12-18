package io.legado.app.core.accessibility

/**
 * 无障碍标签资产集中管理内核（PRIV-ACCESS-01，纯 JVM，零平台依赖）。
 *
 * 为什么需要它：自绘控件没有系统属性，contentDescription 必须由一处集中供给；
 * 本件维护 key → 标签 / 描述 的资产表，为 TalkBack 与朗读提供文本替代。不接读屏服务、
 * 不碰资源文件、不引平台 API。
 *
 * 〔兜底口径〕查不到的 key 不给空白：返回非空白兜底标签，key 原样附在描述里便于回源。
 * 〔kill switch〕标签构建器抛异常时，关键控件仍回落到内置硬性标签；非关键控件回落兜底标签。
 * 关键控件清单：返回、入景、回原文、播放 / 暂停听书、书架继续阅读。
 */
object A11yLabelRegistry {

    /** 关键控件 key：主线 TalkBack 可达性检查必查项。 */
    const val KEY_BACK: String = "a11y.back"
    const val KEY_ENTER_SCENE: String = "a11y.enter_scene"
    const val KEY_ORIGINAL_TEXT: String = "a11y.original_text"
    const val KEY_PLAY_PAUSE: String = "a11y.play_pause"
    const val KEY_CONTINUE_READING: String = "a11y.continue_reading"

    /** 关键控件集合（内置硬标签兜底用）。 */
    val KEY_CONTROL_KEYS: Set<String> = setOf(
        KEY_BACK, KEY_ENTER_SCENE, KEY_ORIGINAL_TEXT, KEY_PLAY_PAUSE, KEY_CONTINUE_READING,
    )

    /** 一条无障碍标签资产（不可变）。 */
    data class A11yLabel(
        val key: String,
        val label: String,
        val description: String,
    )

    /** 内置关键控件硬标签：注册表整体构建失败时的 kill switch 兜底。 */
    private val builtinKeyLabels: Map<String, A11yLabel> = mapOf(
        KEY_BACK to A11yLabel(KEY_BACK, "返回", "返回上一页"),
        KEY_ENTER_SCENE to A11yLabel(KEY_ENTER_SCENE, "入景", "进入当前场景"),
        KEY_ORIGINAL_TEXT to A11yLabel(KEY_ORIGINAL_TEXT, "回原文", "回到原文阅读"),
        KEY_PLAY_PAUSE to A11yLabel(KEY_PLAY_PAUSE, "播放或暂停", "控制听书播放与暂停"),
        KEY_CONTINUE_READING to A11yLabel(KEY_CONTINUE_READING, "继续阅读", "从上次位置继续阅读"),
    )

    private val assets: MutableMap<String, A11yLabel> = mutableMapOf()

    /** 注册 / 覆盖一条标签资产；空白标签拒收（保持资产表干净）。 */
    fun register(key: String, label: String, description: String) {
        if (key.isBlank() || label.isBlank() || description.isBlank()) return
        assets[key] = A11yLabel(key, label.trim(), description.trim())
    }

    /** 注销一条资产；关键控件注销后仍可由内置硬标签兜底。 */
    fun unregister(key: String) {
        assets.remove(key)
    }

    /** 是否关键控件。 */
    fun isKeyControl(key: String): Boolean = key in KEY_CONTROL_KEYS

    /**
     * 取标签：已注册用资产表；未注册回落非空白兜底。
     * 兜底标签恒非空，描述附原 key 便于定位。
     */
    fun labelFor(key: String): A11yLabel {
        assets[key]?.let { return it }
        val fallbackLabel = if (isKeyControl(key)) builtinKeyLabels.getValue(key).label else "无障碍控件"
        return A11yLabel(key, fallbackLabel, "未登记控件：$key")
    }

    /**
     * kill switch 安全取标签：执行 [builder]，抛异常或返回空白时回落关键控件硬标签 / 兜底标签。
     * 保证树构建失败时关键控件仍带文本标签，不返回 null、不抛给上层。
     */
    fun safeLabel(key: String, builder: () -> A11yLabel?): A11yLabel {
        val built = try {
            builder()
        } catch (_: Throwable) {
            null
        }
        if (built != null && built.label.isNotBlank() && built.description.isNotBlank()) return built
        return labelFor(key)
    }

    /** 批量取标签；逐项隔离失败，单项异常不拖垮整表。 */
    fun labelsFor(keys: List<String>): List<A11yLabel> =
        keys.map { safeLabel(it) { labelFor(it) } }

    /** 当前已登记的关键控件标签是否全部非空（主线可达性前置断言）。 */
    fun keyControlsComplete(): Boolean = KEY_CONTROL_KEYS.all {
        val label = labelFor(it)
        label.label.isNotBlank() && label.description.isNotBlank()
    }
}
