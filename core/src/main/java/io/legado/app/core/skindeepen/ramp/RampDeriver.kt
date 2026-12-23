package io.legado.app.core.skindeepen.ramp

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * 语义色阶派生内核：基色按三级明度向黑 / 白两侧插值，落地为 ARGB 整数 token 表。
 *
 * 〔派生口径〕
 * 1. 基色高位先按四字节掩码清脏位，alpha 通道原样保留，派生只动 RGB；
 * 2. 明度 l ∈ [-1,1]：l ≥ 0 时通道 c → c + (255-c)·l（向白提亮），
 *    l < 0 时 c → c·(1+l)（向黑压暗）；结果四舍五入后钳 0..255，越界分量不串相邻位；
 * 3. token 名 = `角色-档位`，角色 / 档位折叠空白后为空的步长剔除留痕，不占位；
 * 4. 重名 token 首见保留，后续同名进 [RampPalette.duplicates]，不覆盖先入库的语义色；
 * 5. 非有限明度（NaN / ±Inf）按 0 处理，避免整条派生链出 NaN 色值。
 *
 * 〔边界〕步长与角色按下标对齐；角色序列短于步长时缺下标按空白剔除。
 * 纯函数、不可变：同一规格两次派生逐字段一致；不联网、不读时钟、不持可变状态。
 */
object RampDeriver {

    /** 通道合法下界；所有派生分量先过这个钳位再拼回 ARGB。 */
    private const val CHANNEL_MIN: Int = 0

    /** 通道合法上界；越界分量钳到这里，杜绝溢出成相邻通道位。 */
    private const val CHANNEL_MAX: Int = 255

    /** 四字节掩码：清掉基色高位脏位，保证 Long 只承载 0xAARRGGBB。 */
    private const val ARGB_MASK: Long = 0xFFFFFFFFL

    /**
     * 派生入口：规格 → 色阶 token 表。
     *
     * @param spec 基色 / 明度步长 / 角色名序列；空白与越界口径见件头说明
     * @return 只读 [RampPalette]，含存活 token、重名与剔除留痕
     */
    fun derive(spec: RampSpec): RampPalette {
        val base = spec.baseArgb and ARGB_MASK
        val a = channel(base, 24)
        val r = channel(base, 16)
        val g = channel(base, 8)
        val b = channel(base, 0)

        val tokens = mutableListOf<RampToken>()
        val names = mutableSetOf<String>()
        val duplicates = mutableListOf<String>()
        val droppedRoles = mutableListOf<String>()

        spec.steps.forEachIndexed { index, step ->
            val rawRole = spec.roles.getOrNull(index) ?: ""
            val role = foldBlank(rawRole)
            val label = foldBlank(step.label)
            if (role.isEmpty() || label.isEmpty()) {
                // 角色或档位为空：拼不出可回源 token，整条步长剔除，留痕可核对。
                droppedRoles += if (role.isEmpty()) rawRole else step.label
                return@forEachIndexed
            }

            val lightness = sanitizeLightness(step.lightness)
            val token = "$role-$label"
            if (token in names) {
                // 重名首见保留：后续同名只登记，不覆盖先入库色值。
                duplicates += token
                return@forEachIndexed
            }
            names += token

            val nr = mixChannel(r, lightness)
            val ng = mixChannel(g, lightness)
            val nb = mixChannel(b, lightness)
            tokens += RampToken(
                token = token,
                argb = pack(a, nr, ng, nb),
                level = step.level,
                role = role,
            )
        }

        return RampPalette(
            baseArgb = base,
            tokens = tokens,
            duplicates = duplicates,
            droppedRoles = droppedRoles,
        )
    }

    /** 步长留痕计数；供统计画像与测试回源对照。 */
    fun trace(palette: RampPalette): Trace = Trace(
        derivedCount = palette.tokens.size,
        duplicateCount = palette.duplicates.size,
        droppedRoleCount = palette.droppedRoles.size,
    )

    /** 取基色某通道；右移用 ushr 避免负数色值高位串扰。 */
    private fun channel(argb: Long, shift: Int): Int =
        ((argb ushr shift) and 0xFFL).toInt()

    /** 通道插值：正向趋近白、负向趋近黑；四舍五入后钳 0..255。 */
    private fun mixChannel(channel: Int, lightness: Double): Int {
        val mixed = when {
            lightness >= 0.0 -> channel + (CHANNEL_MAX - channel) * lightness
            else -> channel * (1.0 + lightness)
        }
        return clamp(round(mixed).toInt())
    }

    /** 明度钳回 [-1,1]；非有限值归 0，防止 NaN 穿透到通道乘法。 */
    private fun sanitizeLightness(value: Double): Double =
        if (!value.isFinite()) 0.0 else value.coerceIn(-1.0, 1.0)

    /** 通道钳位：下界 / 上界集中一处，派生件与测试口径一致。 */
    private fun clamp(value: Int): Int = max(CHANNEL_MIN, min(CHANNEL_MAX, value))

    /** 四通道拼回 0xAARRGGBB Long；alpha 保留基色原值。 */
    private fun pack(alpha: Int, red: Int, green: Int, blue: Int): Long {
        val a = clamp(alpha).toLong()
        val r = clamp(red).toLong()
        val g = clamp(green).toLong()
        val b = clamp(blue).toLong()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** 空白折叠：首尾裁掉；内部连续空白不在此处压平，token 名以调用方口径为准。 */
    private fun foldBlank(raw: String?): String = raw?.trim().orEmpty()
}
