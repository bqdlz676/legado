package io.legado.app.core.render

import kotlin.math.roundToInt

/**
 * 绢帛底纹与墨渍噪点平铺参数求解契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 本契约只做「平铺参数求解」：输入单元逻辑尺寸、屏幕密度、确定性种子、缩放档、噪点密度、
 * 透光增益与能力档，输出取整后的物理边长、接缝偏移、墨渍尺寸比例与数量上限、确定性散布
 * 列表与透光强度；Canvas 平铺绘制、资源位图与着色归视觉层另单，core 零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕绢帛织物纹理 2px noise overlay（`docs/落文-设计规格.md:281`，5.2 绢帛军图
 * 纹理行），本契约只出密度 / 层数 / 比例，不上屏；低端机减层并标 `degraded`，不砍功能、
 * 不静默去底纹（`docs/落文-设计规格.md:531` 同类降级原则）；逻辑边长 × 密度四舍五入到整
 * 物理像素以避免亚像素接缝，首尾对齐由接缝偏移量显式表达。
 *
 * 〔边界口径·冻结〕非有限输入落 [SilkOutcome.InsufficientData]；种子缺失 / 非整数、档位
 * 未知、单元尺寸 ≤ 0、缩放档 ≤ 0、接缝偏移非零落 [SilkOutcome.Unsupported]；密度 / 噪点
 * 密度 / 增益越界落 [SilkOutcome.Clamped]（夹取到端点并带理由），不静默兜底、不抛异常。
 * 本函数纯：不读时钟 / 平台状态、不做绘制；散布由堆内 xorshift 派生，同种子逐位一致。
 */
interface SilkTextureContract {

    /**
     * 设备能力档：低 / 中 / 高三档；档位决定噪点层数与透光基调，低端机减层并标 degraded。
     *
     * 〔为什么三档〕与磨砂契约同口径：机型探测归上层端口注入，core 只认档位枚举，
     * 不在内核里读系统服务。
     */
    enum class CapabilityTier {
        /** 低档：只留 1 层底噪，透光基调最低，结果标 degraded；不删除绢帛底纹。 */
        LOW,

        /** 中档：2 层噪点，透光基调居中，平衡绢帛质感与帧率。 */
        MEDIUM,

        /** 高档：3 层噪点全量铺开，透光基调取满档。 */
        HIGH,
    }

    /**
     * 平铺单元描述（纯数据，不绑定平台 Bitmap / Rect 类型）。
     *
     * @param logicalSizeDp 平铺单元逻辑边长（dp 口径），求解回推的输入值
     * @param physicalSizePx 取整后的物理像素边长；随密度四舍五入到整数，避免亚像素接缝
     * @param seamOffsetPx 接缝首尾对齐偏移（px）；0 表示边缘像素逐位对齐，非零即不对齐，入口即拒
     * @param overlayStrength 透光叠加强度，闭区间 [0, 1]；0 表示绢帛层不叠加透光
     */
    data class SilkTile(
        val logicalSizeDp: Double,
        val physicalSizePx: Int,
        val seamOffsetPx: Int,
        val overlayStrength: Double,
    )

    /**
     * 单个墨渍 / 噪点斑点的确定性散布点（单元相对坐标，[0, 1) 平铺内比例）。
     *
     * @param x 单元内横向比例坐标，闭区间 [0, 1)
     * @param y 单元内纵向比例坐标，闭区间 [0, 1)
     * @param radiusRatio 墨渍半径相对单元边长的比例
     */
    data class Speckle(
        val x: Double,
        val y: Double,
        val radiusRatio: Double,
    )

    /**
     * 墨渍噪点参数集（层数 / 密度 / 尺寸比例 / 数量上限 / 种子 / 确定性散布列表）。
     *
     * @param noiseLayers 噪点层数；低端机降级时减少
     * @param noiseDensity 单元内噪点密度，闭区间 [0, 1]；随缩放档被摊薄
     * @param blotMinRatio 墨渍尺寸比例下界（相对单元边长）
     * @param blotMaxRatio 墨渍尺寸比例上界（相对单元边长）
     * @param blotCountCap 单平铺单元内墨渍数量上限；实际散布列表长度不超过此值
     * @param seed 确定性种子（整数）；同种子两次求解散布列表逐项相等
     * @param speckles 由种子派生的只读散布列表；上层按比例摆放，内核不持可变引用
     */
    data class InkNoiseProfile(
        val noiseLayers: Int,
        val noiseDensity: Double,
        val blotMinRatio: Double,
        val blotMaxRatio: Double,
        val blotCountCap: Int,
        val seed: Long,
        val speckles: List<Speckle>,
    )

    /** 求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface SilkOutcome {

        /**
         * 求解成功：参数落在可达区间，接缝对齐。
         *
         * @param tile 平铺单元描述
         * @param noise 墨渍噪点参数集
         * @param degraded 是否走了能力降级（低档减层时为 true）；可挂降级标识，但不得解释为不可用
         */
        data class Resolved(
            val tile: SilkTile,
            val noise: InkNoiseProfile,
            val degraded: Boolean,
        ) : SilkOutcome

        /**
         * 触界夹取：密度 / 噪点密度 / 透光增益撞到区间端点被夹取；[reason] 说明被夹项，
         * [tile] 为夹取后求得的单元参数，视觉层不得假装输入原值仍在区间内。
         */
        data class Clamped(
            val tile: SilkTile,
            val reason: String,
        ) : SilkOutcome

        /**
         * 不可受理：种子缺失 / 非整数、档位未知、单元尺寸 ≤ 0、缩放档 ≤ 0、接缝偏移非零等
         * 规格外输入；[reason] 说明哪一项不合法，core 不猜最近档位、不就近截断。
         */
        data class Unsupported(val reason: String) : SilkOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与计算；[reason] 说明缺哪一项，上层补值后重算。
         */
        data class InsufficientData(val reason: String) : SilkOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 屏幕密度倍率合法区间下界（mdpi 基准 1.0 的低位档 0.75）。 */
        const val MIN_DENSITY: Double = 0.75

        /** 屏幕密度倍率合法区间上界（xxhdpi 以上保守封顶 4.0，超出即夹取）。 */
        const val MAX_DENSITY: Double = 4.0

        /** 物理像素边长下限：取整后不足 1px 的单元无法平铺，按边界不对齐拒入。 */
        const val SEAM_MIN_PX: Int = 1

        /** 墨渍尺寸比例基准下界（相对单元边长），缩放档在此基准上摊薄。 */
        const val BASE_BLOT_MIN_RATIO: Double = 0.02

        /** 墨渍尺寸比例基准上界（相对单元边长）；单粒墨渍不得盖过单元四分之一。 */
        const val BASE_BLOT_MAX_RATIO: Double = 0.12

        /** 墨渍比例允许的绝对下界：摊薄到极小后仍保留可见墨点的尺寸。 */
        const val MIN_BLOT_RATIO: Double = 0.005

        /** 单单元墨渍数量基准上限（缩放 1.0 档）；随缩放档摊薄。 */
        const val BASE_SPECKLE_CAP: Int = 24

        /** 单单元墨渍数量绝对上限：防止高密度档一次性灌爆帧预算。 */
        const val MAX_SPECKLE_CAP: Int = 64

        /** 单单元墨渍数量下限：降级 / 摊薄后至少保留 1 粒，不留空底纹。 */
        const val MIN_SPECKLE_CAP: Int = 1

        /** xorshift 状态掩码：32 位堆内状态，只要求序列确定，不要求密码学强度。 */
        private const val RNG_STATE_MASK: Long = 0xFFFFFFFFL

        /** xorshift 状态撞 0 的复位非零初态，保证序列永远可推进。 */
        private const val RNG_RESET_NONZERO: Long = 0x9E3779B9L

        /** 档位分档剖面：层数 / 透光基调 / 降级标记集中一处定义，函数体不散落魔法数。 */
        private data class TierProfile(
            val noiseLayers: Int,
            val overlayBase: Double,
            val degraded: Boolean,
        )

        /**
         * 档位剖面表：
         * - 高档 3 层噪点、透光基调 0.26；中档 2 层、0.18；低档 1 层、0.10 并标 degraded。
         * - 透光基调随档位单调递增（低 ≤ 中 ≤ 高），单测逐档钉死该次序。
         */
        private val PROFILES: Map<CapabilityTier, TierProfile> = mapOf(
            CapabilityTier.HIGH to TierProfile(
                noiseLayers = 3,
                overlayBase = 0.26,
                degraded = false,
            ),
            CapabilityTier.MEDIUM to TierProfile(
                noiseLayers = 2,
                overlayBase = 0.18,
                degraded = false,
            ),
            CapabilityTier.LOW to TierProfile(
                noiseLayers = 1,
                overlayBase = 0.10,
                degraded = true,
            ),
        )

        /**
         * 由单元尺寸、密度、种子与缩放档求解绢帛平铺参数。
         *
         * 校验顺序：非有限 → 种子缺失 / 非整数 → 档位未知 → 单元尺寸 ≤ 0 → 缩放档 ≤ 0
         * → 接缝偏移非零（边界不对齐）→ 密度 / 密度值 / 增益越界夹取；任一不合法直接
         * 返回对应边界态。合法输入按档位剖面装配单元、噪点散布与透光强度。
         *
         * @param logicalTileSizeDp 平铺单元逻辑边长（dp 口径），必须 > 0 且有限
         * @param density 屏幕密度倍率，合法区间 [MIN_DENSITY, MAX_DENSITY]，越界夹取
         * @param seed 确定性种子；null 或非整数（带小数）落 Unsupported
         * @param zoomScale 当前缩放档，必须 > 0；墨渍尺寸 / 密度 / 数量随其摊薄
         * @param noiseDensity 目标噪点密度，闭区间 [0, 1]，越界夹取
         * @param overlayGain 透光增益输入，闭区间 [0, 1]；有效强度 = 档位基调 × 增益
         * @param tier 设备能力档；null 表示档位未知，落 Unsupported
         * @param seamOffsetPx 接缝首尾对齐偏移（px）；0 对齐，非零按边界不对齐拒入
         */
        fun resolve(
            logicalTileSizeDp: Double,
            density: Double,
            seed: Number?,
            zoomScale: Double,
            noiseDensity: Double,
            overlayGain: Double,
            tier: CapabilityTier?,
            seamOffsetPx: Int = 0,
        ): SilkOutcome {
            // ① 非有限值会沿尺寸 / 密度链污染整份参数，入口即拒。
            if (!logicalTileSizeDp.isFinite() || !density.isFinite() ||
                !zoomScale.isFinite() || !noiseDensity.isFinite() || !overlayGain.isFinite()
            ) {
                return SilkOutcome.InsufficientData("输入含非有限值（NaN / ±Infinity），无法计算平铺参数")
            }

            // ② 种子：缺失不猜默认值；非整数（如 42.5）无法派生长整型确定性序列，拒入。
            if (seed == null) {
                return SilkOutcome.Unsupported("种子缺失：确定性平铺必须显式给定整数种子")
            }
            val seedDbl = seed.toDouble()
            if (!seedDbl.isFinite()) {
                return SilkOutcome.InsufficientData("种子含非有限值（NaN / ±Infinity），无法派生序列")
            }
            if (seedDbl % 1.0 != 0.0) {
                return SilkOutcome.Unsupported("种子非整数：$seedDbl，只接受整数值作为确定性种子")
            }
            val seedLong = seedDbl.toLong()

            // ③ 档位未知不猜最近档位，交上层补档位后重算。
            if (tier == null) {
                return SilkOutcome.Unsupported("设备能力档未知，不猜最近档位")
            }

            // ④ 单元尺寸 0 / 负：物理上无法构成平铺单元，拒入而不是夹取到最小边长。
            if (logicalTileSizeDp <= 0.0) {
                return SilkOutcome.Unsupported("平铺单元尺寸为非正值：$logicalTileSizeDp，单元尺寸必须 > 0")
            }

            // ⑤ 缩放档 0 / 负：摊薄分母为零或反向放大，语义不成立，拒入。
            if (zoomScale <= 0.0) {
                return SilkOutcome.Unsupported("缩放档为非正值：$zoomScale，缩放档必须 > 0")
            }

            // ⑥ 边界连续性：接缝偏移非零即首尾像素未对齐，平铺后必现竖缝 / 横缝，拒入。
            if (seamOffsetPx != 0) {
                return SilkOutcome.Unsupported("边界不对齐：接缝首尾偏移 $seamOffsetPx px，须为 0 才首尾像素对齐")
            }

            // ⑦ 越界夹取：密度 / 噪点密度 / 增益撞端点时夹取到区间内，并显式标 Clamped。
            val clampedReasons = mutableListOf<String>()
            val densityClamped = density.coerceIn(MIN_DENSITY, MAX_DENSITY)
            if (densityClamped != density) {
                clampedReasons.add("密度 $density 越界，已夹取到 [$MIN_DENSITY, $MAX_DENSITY]")
            }
            val noiseDensityClamped = noiseDensity.coerceIn(0.0, 1.0)
            if (noiseDensityClamped != noiseDensity) {
                clampedReasons.add("噪点密度 $noiseDensity 越界，已夹取到 [0, 1]")
            }
            val gainClamped = overlayGain.coerceIn(0.0, 1.0)
            if (gainClamped != overlayGain) {
                clampedReasons.add("透光增益 $overlayGain 越界，已夹取到 [0, 1]")
            }

            // ⑧ 单元物理边长：逻辑边长 × 密度后四舍五入到整像素；不足 1px 按边界不对齐拒入。
            val physicalPx = (logicalTileSizeDp * densityClamped).roundToInt()
            if (physicalPx < SEAM_MIN_PX) {
                return SilkOutcome.Unsupported(
                    "边界不对齐：取整后单元物理边长 $physicalPx px 不足 $SEAM_MIN_PX px，无法首尾对齐平铺",
                )
            }

            val profile = PROFILES.getValue(tier)
            val tile = buildTile(
                logicalSizeDp = logicalTileSizeDp,
                physicalPx = physicalPx,
                seamOffsetPx = seamOffsetPx,
                profile = profile,
                gain = gainClamped,
            )

            // ⑨ 夹取态只回 tile 与理由；噪点参数在输入回到区间内后由 Resolved 路径装配。
            if (clampedReasons.isNotEmpty()) {
                return SilkOutcome.Clamped(tile = tile, reason = clampedReasons.joinToString("；"))
            }

            val noise = buildNoise(
                zoomScale = zoomScale,
                noiseDensity = noiseDensityClamped,
                profile = profile,
                seed = seedLong,
            )
            return SilkOutcome.Resolved(tile = tile, noise = noise, degraded = profile.degraded)
        }

        /** 装配平铺单元描述；透光强度 = 档位基调 × 增益，夹取到 [0, 1]。 */
        private fun buildTile(
            logicalSizeDp: Double,
            physicalPx: Int,
            seamOffsetPx: Int,
            profile: TierProfile,
            gain: Double,
        ): SilkTile {
            val overlayStrength = (profile.overlayBase * gain).coerceIn(0.0, 1.0)
            return SilkTile(
                logicalSizeDp = logicalSizeDp,
                physicalSizePx = physicalPx,
                seamOffsetPx = seamOffsetPx,
                overlayStrength = overlayStrength,
            )
        }

        /** 装配墨渍噪点参数：尺寸 / 密度 / 数量随缩放档摊薄，散布列表由种子确定性派生。 */
        private fun buildNoise(
            zoomScale: Double,
            noiseDensity: Double,
            profile: TierProfile,
            seed: Long,
        ): InkNoiseProfile {
            val minRatio = (BASE_BLOT_MIN_RATIO / zoomScale)
                .coerceIn(MIN_BLOT_RATIO, BASE_BLOT_MAX_RATIO)
            val maxRatio = (BASE_BLOT_MAX_RATIO / zoomScale)
                .coerceIn(minRatio, BASE_BLOT_MAX_RATIO)
            val densityOut = (noiseDensity / zoomScale).coerceIn(0.0, 1.0)
            val countCap = (BASE_SPECKLE_CAP / zoomScale).roundToInt()
                .coerceIn(MIN_SPECKLE_CAP, MAX_SPECKLE_CAP)
            val speckles = generateSpeckles(seed, countCap, minRatio, maxRatio)
            return InkNoiseProfile(
                noiseLayers = profile.noiseLayers,
                noiseDensity = densityOut,
                blotMinRatio = minRatio,
                blotMaxRatio = maxRatio,
                blotCountCap = countCap,
                seed = seed,
                speckles = speckles,
            )
        }

        /**
         * 由种子派生确定性散布列表：坐标与尺寸比例全部走堆内 xorshift 序列，
         * 同种子两次生成逐项相等；列表长度等于数量上限，不引用平台随机源。
         */
        private fun generateSpeckles(
            seed: Long,
            count: Int,
            minRatio: Double,
            maxRatio: Double,
        ): List<Speckle> {
            var state = seed and RNG_STATE_MASK
            val out = ArrayList<Speckle>(count)
            repeat(count) {
                state = advance(state)
                val x = unitFrom(state)
                state = advance(state)
                val y = unitFrom(state)
                state = advance(state)
                val radius = minRatio + unitFrom(state) * (maxRatio - minRatio)
                out.add(Speckle(x = x, y = y, radiusRatio = radius))
            }
            return out
        }

        /** xorshift32 推进一步；状态撞 0 复位到非零初态，避免序列永久卡死。 */
        private fun advance(state: Long): Long {
            var s = state
            s = s xor (s shl 13)
            s = s xor (s ushr 17)
            s = s xor (s shl 5)
            s = s and RNG_STATE_MASK
            return if (s == 0L) RNG_RESET_NONZERO else s
        }

        /** 状态值折算到 [0,1) 伪随机数；只要求序列确定，不要求密码学强度。 */
        private fun unitFrom(state: Long): Double =
            state.toDouble() / (RNG_STATE_MASK.toDouble() + 1.0)
    }
}

/**
 * 绢帛平铺参数纯函数求解器（归功能侧）：规则全部收口在
 * [SilkTextureContract.Contract]，本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [SilkTextureContract.SilkOutcome]，不裸写嵌套类型。
 */
object SilkTextureResolver : SilkTextureContract {

    /** 求解门面：委托 [SilkTextureContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        logicalTileSizeDp: Double,
        density: Double,
        seed: Number?,
        zoomScale: Double,
        noiseDensity: Double,
        overlayGain: Double,
        tier: SilkTextureContract.CapabilityTier?,
        seamOffsetPx: Int = 0,
    ): SilkTextureContract.SilkOutcome =
        SilkTextureContract.Contract.resolve(
            logicalTileSizeDp,
            density,
            seed,
            zoomScale,
            noiseDensity,
            overlayGain,
            tier,
            seamOffsetPx,
        )
}
