package io.legado.app.core.skindeepen.ramp

/**
 * 语义色阶派生规格：基色 + 三级明度步长 + 角色名序列，纯数据不可变快照。
 *
 * 〔为什么纯数据〕规格只承载输入口径，派生计算集中在 [RampDeriver]；
 * 分件后单测可以直接构造规格锁边界，不经过任何平台主题对象。
 *
 * 〔口径〕[baseArgb] 为 0xAARRGGBB Long，高位脏位由派生件统一掩码；
 * [steps] 与 [roles] 按下标一一对齐，角色空白的步长不占位，进剔除留痕。
 */
data class RampSpec(
    val baseArgb: Long,
    val steps: List<LightStep>,
    val roles: List<String>,
)

/**
 * 一级明度步长。
 *
 * @param level 明度档位序号（0 起），用于 token 排序与回源对照，不参与色值计算
 * @param label 档位短名（如 `dim` / `base` / `light`），拼进 token 名
 * @param lightness 明度偏移 [-1,1]：负向压暗趋近黑，正向提亮趋近白，0 保持原色；
 *   越界值在派生件内钳回，本件不二次裁剪，保留原始意图可回源
 */
data class LightStep(
    val level: Int,
    val label: String,
    val lightness: Double,
)
