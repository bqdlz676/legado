package io.legado.app.core.render

import kotlin.math.floor

/**
 * 纸面纤维与颗粒噪声场确定性生成契约（功能侧冻结项，规则收口在 core，纯 JVM 只出数值不绘图）。
 *
 * 本件只求解「噪声场」：以整数种子确定性生成纸面值噪声（fbm 多倍频叠加）、方向场拉长的
 * 纤维走向、随明暗层叠的颗粒密度，输出归一化到 [0,1] 的强度通道与纤维强度通道；不合成图层、
 * 不派生墨色、不读平台随机源（哈希自行实现，禁用 `kotlin.random` 全局态）。
 *
 * 〔与 W96 / W69 的分工·冻结〕W96 [MaterialCompositeContract] 只负责五层合成序、混合模式与
 * 等效不透明度，不求解纹理；W69 [InkPaletteContract] 只负责配色派生表（ARGB 与对比度），不
 * 出噪声。本件产出的两条通道是 W96 `PAPER_GRAIN` 层的输入数值；叠在哪一级底色之上、用什么色
 * 相乘，由接线层按 W69 输出的 ARGB 引用。Canvas 上屏、位图缓存、瓦片纹理上传归视觉层另单，
 * core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔确定性·冻结〕同一种子、同一坐标无论调用多少次，两条通道逐项逐位相等；不读时钟、不持可变
 * 池、不依赖平台状态。瓦片分块按坐标周期取模哈希，相邻瓦片边缘逐位对齐，可无缝平铺。
 *
 * 〔边界口径·冻结〕坐标 / 衰减含 NaN / ±Infinity 落 [PaperNoiseOutcome.InsufficientData]；
 * 种子缺失 / 非整数、材质未知、瓦片尺寸 ≤ 0、倍频数 ≤ 0、采样点列表为空落
 * [PaperNoiseOutcome.Degraded]（拒入分支，场为空壳占位，reason 可回源）；衰减越界或倍频数超
 * 上限走有界收口，同样落 Degraded 但场可用。禁 null 兜底、禁裸抛、禁就近猜默认材质。
 */
interface PaperNoiseTextureContract {

    /**
     * 纸面材质预设：宣纸 / 竹纸 / 绢帛三档；纤维走向、颗粒密度、拉伸量各成剖面，集中在
     * [Contract.PRESETS] 一处定义，函数体不散落材质分支常量。
     */
    enum class MaterialPreset {
        /** 宣纸：横纹帘线，颗粒偏细，纤维柔和；纸面吸墨感由中等颗粒密度承接。 */
        RICE_PAPER,

        /** 竹纸：竖向帘纹，粗纤维明显，颗粒偏粗；纤维通道权重高于另两档。 */
        BAMBOO_PAPER,

        /** 绢帛：经纬交织，颗粒最少，表面平滑；纤维走双向编织叠加。 */
        SILK,
    }

    /**
     * 纤维方向场：横纹（沿水平帘线拉长）/ 帘纹（沿竖向帘条拉长）/ 经纬（双向编织叠加）。
     * 拉长方式为横向或纵向压缩采样坐标，使噪声特征沿纤维方向延展。
     */
    enum class FiberDirection {
        /** 横纹：压缩纵向坐标，纤维沿水平方向延展。 */
        HORIZONTAL_LAID,

        /** 帘纹：压缩横向坐标，纤维沿竖向帘条延展。 */
        CURTAIN,

        /** 经纬：横纹层与帘纹层各出一倍频场后取中值，模拟绢帛交织。 */
        WOVEN,
    }

    /**
     * 采样点（纯数据，不绑定平台坐标类型）。
     *
     * @param x 场域横向连续坐标；瓦片模式下按 tileSize 周期取模
     * @param y 场域纵向连续坐标；瓦片模式下按 tileSize 周期取模
     */
    data class Point2D(
        val x: Double,
        val y: Double,
    )
    /**
     * 单条采样结果：强度通道与纤维强度通道均归一化到 [0,1]。
     *
     * @param x 回推输入的横向坐标
     * @param y 回推输入的纵向坐标
     * @param intensity 纸面强度通道（底噪 fbm 叠加颗粒），闭区间 [0,1]
     * @param fiber 纤维强度通道（方向场拉长后的噪声），闭区间 [0,1]
     */
    data class NoiseSample(
        val x: Double,
        val y: Double,
        val intensity: Double,
        val fiber: Double,
    )
    /**
     * 一次采样得到的纸面噪声场快照（不可变；上层只读取样结果，不回写内核状态）。
     *
     * @param material 本次生成使用的材质预设（拒入占位态下为占位值，不得消费）
     * @param seed 确定性种子（回推输入值）
     * @param octaves 实际生效的倍频数；超上限时为收口后的值
     * @param decay 实际生效的倍频衰减系数；越界时为夹取后的值
     * @param tileSize 瓦片周期（格）；0 表示非平铺自由场
     * @param samples 采样结果只读列表；拒入占位态下为空列表
     */
    data class PaperField(
        val material: MaterialPreset,
        val seed: Long,
        val octaves: Int,
        val decay: Double,
        val tileSize: Int,
        val samples: List<NoiseSample>,
    )
    /**
     * 无缝瓦片栅格：行优先排列的 size×size 采样结果；坐标按瓦片周期取模哈希，
     * 右缘与左缘、上缘与下缘逐位对齐，可直接平铺拼接。
     *
     * @param size 瓦片边长（格）；样例总数 = size * size
     * @param samples 行优先栅格样例列表，长度恒等于 size * size
     */
    data class SeamlessTile(
        val size: Int,
        val samples: List<NoiseSample>,
    )

    /** 噪声场生成封闭结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface PaperNoiseOutcome {
        /**
         * 自由场采样成功：输入点列表按非平铺（或给定瓦片周期）口径逐条出样。
         *
         * @param field 噪声场快照，samples 与输入点一一对应
         * @param tile 本次使用的瓦片周期（格）；与 [PaperField.tileSize] 一致
         */
        data class Sampled(
            val field: PaperField,
            val tile: Int,
        ) : PaperNoiseOutcome
        /**
         * 无缝瓦片生成成功：栅格边缘按周期取模对齐，可平铺拼接。
         *
         * @param tile 行优先栅格瓦片
         * @param reason 拼接口径说明（取模周期、对齐方向），供视觉层回源核对，不夹带绘制指令
         */
        data class Seamless(
            val tile: SeamlessTile,
            val reason: String,
        ) : PaperNoiseOutcome
        /**
         * 降级 / 拒入出口：两种成因都带 reason，不静默兜底。
         * - 有界收口：衰减越界夹回区间、倍频数超上限截到上限，场可用，[field] 为收口后快照；
         * - 规格外拒入：种子缺失 / 非整数、材质未知、瓦片尺寸 ≤ 0、倍频数 ≤ 0、点列表为空，
         *   [field] 为空壳占位（samples 为空），上层不得取用占位材质与数值。
         */
        data class Degraded(
            val field: PaperField,
            val reason: String,
        ) : PaperNoiseOutcome
        /**
         * 数据不足：坐标 / 衰减含 NaN / ±Infinity 等非有限值，无法参与插值与倍频叠加；
         * [reason] 说明缺哪一项，上层补有限值后重算。
         */
        data class InsufficientData(val reason: String) : PaperNoiseOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 合法倍频数下限：少于 1 层倍频不构成 fbm，拒入而不是按 1 兜底。 */
        const val MIN_OCTAVES: Int = 1
        /** 合法倍频数上限：超出截到此值；防止高倍频一次灌爆帧预算（渲染预算归 W54 另单）。 */
        const val MAX_OCTAVES: Int = 6
        /** 默认倍频数：四档叠加覆盖纸面宏观起伏到细颗粒。 */
        const val DEFAULT_OCTAVES: Int = 4
        /** 倍频衰减系数（每层振幅相对上一层的比例）合法下界；过小则高层倍频失效。 */
        const val MIN_DECAY: Double = 0.05
        /** 倍频衰减系数合法上界；过大则各层等幅叠加，纸面失去层次。 */
        const val MAX_DECAY: Double = 0.95
        /** 默认衰减系数：0.5 为经典 fbm 振幅折半口径。 */
        const val DEFAULT_DECAY: Double = 0.5
        /** 默认瓦片周期（格）：32 格一张无缝瓦片，调用方可在合法范围内另给。 */
        const val DEFAULT_TILE_SIZE: Int = 32
        /** 颗粒采样细胞边长（坐标系数）：高频哈希格网，与 fbm 倍频层分离。 */
        private const val GRAIN_CELL: Double = 8.0
        /** 纤维层种子盐：与底噪种子错开，避免纤维场与底噪场同模重合。 */
        private const val FIBER_SALT: Long = 0x51EEDC0DEL
        /** 编织第二层种子盐：绢帛经纬两层各自取模，避免双向特征雷同。 */
        private const val WOVEN_SECOND_SALT: Long = 0x7A57A157L
        /** 颗粒层种子盐：颗粒哈希与结构噪声错开模位。 */
        private const val GRAIN_SALT: Long = 0x676146EEL
        // 0x9E3779B97F4A7C15 按有符号 Long 补码书写；整数位模式不变。
        /** 哈希混合乘数（x 向格点）：整数雪崩常量，只要求序列确定，不要求密码学强度。 */
        private const val MUL_X: Long = -7046029254386353131L
        // 0xC2B2AE3D27D4EB4F 按有符号 Long 补码书写；整数位模式不变。
        /** 哈希混合乘数（y 向格点）：与 x 向错开，避免横纵格点同值。 */
        private const val MUL_Y: Long = -4417276706812531889L
        /** 哈希混合乘数（倍频序号）：各倍频层格点哈希错开模位。 */
        private const val MUL_OCTAVE: Long = 0x27D4EB2F165667C5L
        /** 哈希二次混合乘数：整数雪崩收尾常量。 */
        private const val MIX_ROUND: Long = 0xFF51AFD7ED55CCDL
        /** 格点哈希掩码：取正 31 位折算到 [0,1)。 */
        private const val HASH_MASK: Long = 0x7FFFFFFFL

        /** 材质剖面：方向、拉伸量、颗粒密度、颗粒反差、纤维权重集中一处登记。 */
        private data class PresetProfile(
            val direction: FiberDirection,
            val fiberStretch: Double,
            val grainDensity: Double,
            val grainContrast: Double,
            val fiberWeight: Double,
        )

        /**
         * 三材质剖面表（次序与 [MaterialPreset] 声明一致，单测逐档钉死差异）：
         * - 宣纸：横纹、拉伸 1.6、颗粒密度 0.34、反差 0.55、纤维权重 0.45；
         * - 竹纸：帘纹、拉伸 2.4、颗粒密度 0.46、反差 0.65、纤维权重 0.72；
         * - 绢帛：经纬、拉伸 1.3、颗粒密度 0.12、反差 0.30、纤维权重 0.30。
         */
        private val PRESETS: Map<MaterialPreset, PresetProfile> = mapOf(
            MaterialPreset.RICE_PAPER to PresetProfile(
                direction = FiberDirection.HORIZONTAL_LAID,
                fiberStretch = 1.6,
                grainDensity = 0.34,
                grainContrast = 0.55,
                fiberWeight = 0.45,
            ),
            MaterialPreset.BAMBOO_PAPER to PresetProfile(
                direction = FiberDirection.CURTAIN,
                fiberStretch = 2.4,
                grainDensity = 0.46,
                grainContrast = 0.65,
                fiberWeight = 0.72,
            ),
            MaterialPreset.SILK to PresetProfile(
                direction = FiberDirection.WOVEN,
                fiberStretch = 1.3,
                grainDensity = 0.12,
                grainContrast = 0.30,
                fiberWeight = 0.30,
            ),
        )

        /**
         * 自由场采样：对输入点列表逐条出强度 / 纤维两条通道。
         *
         * 校验顺序：非有限值闸 → 种子闸 → 材质闸 → 点列表空闸 → 瓦片尺寸闸 → 倍频闸 →
         * 衰减 / 倍频有界收口；合法输入按材质剖面装配场快照。
         *
         * @param points 采样点列表；坐标须有限，列表不得为空
         * @param material 材质预设；null 表示未知，落 Degraded 拒入，不猜默认材质
         * @param seed 确定性种子；null 或非整数落 Degraded 拒入
         * @param octaves 倍频数；必须 ≥ [MIN_OCTAVES]，> [MAX_OCTAVES] 截到上限
         * @param decay 倍频衰减系数；合法区间 [MIN_DECAY, MAX_DECAY]，越界夹回端点
         * @param tileSize 瓦片周期（格）；必须 > 0，格点坐标按该周期取模实现无缝
         */
        fun samplePoints(
            points: List<Point2D>,
            material: MaterialPreset?,
            seed: Number?,
            octaves: Int = DEFAULT_OCTAVES,
            decay: Double = DEFAULT_DECAY,
            tileSize: Int = DEFAULT_TILE_SIZE,
        ): PaperNoiseOutcome {
            val rejected = validate(points, material, seed, octaves, decay, tileSize)
            if (rejected != null) return rejected

            val preset = PRESETS.getValue(material!!)
            val seedLong = normalizeSeed(seed!!)
            val effectiveOctaves = octaves.coerceIn(MIN_OCTAVES, MAX_OCTAVES)
            val effectiveDecay = decay.coerceIn(MIN_DECAY, MAX_DECAY)
            val recoveryNotes = mutableListOf<String>()
            if (effectiveOctaves != octaves) {
                recoveryNotes.add("倍频数 $octaves 超上限，已截到 $MAX_OCTAVES")
            }
            if (effectiveDecay != decay) {
                recoveryNotes.add("衰减系数 $decay 越界，已夹回 [$MIN_DECAY, $MAX_DECAY]")
            }

            val samples = points.map {
                sampleAt(it.x, it.y, preset, seedLong, effectiveOctaves, effectiveDecay, tileSize)
            }
            val field = PaperField(
                material = material,
                seed = seedLong,
                octaves = effectiveOctaves,
                decay = effectiveDecay,
                tileSize = tileSize,
                samples = samples,
            )
            return if (recoveryNotes.isEmpty()) {
                PaperNoiseOutcome.Sampled(field = field, tile = tileSize)
            } else {
                PaperNoiseOutcome.Degraded(
                    field = field,
                    reason = recoveryNotes.joinToString("；"),
                )
            }
        }

        /**
         * 无缝瓦片栅格生成：边长 gridSize 的行优先栅格，格点按 tileSize 周期取模哈希，
         * 边缘逐位对齐可平铺。
         *
         * @param gridSize 瓦片边长（格）；必须 > 0，样例总数 = gridSize * gridSize
         * @param material 材质预设；null 落 Degraded 拒入
         * @param seed 确定性种子；null 或非整数落 Degraded 拒入
         * @param octaves 倍频数；≤ 0 拒入，超上限截到 [MAX_OCTAVES]
         * @param decay 倍频衰减系数；非有限落 InsufficientData，越界夹回端点
         */
        fun buildTile(
            gridSize: Int,
            material: MaterialPreset?,
            seed: Number?,
            octaves: Int = DEFAULT_OCTAVES,
            decay: Double = DEFAULT_DECAY,
        ): PaperNoiseOutcome {
            val points = if (gridSize > 0) {
                List(gridSize * gridSize) { i ->
                    Point2D(
                        x = (i % gridSize).toDouble(),
                        y = (i / gridSize).toDouble(),
                    )
                }
            } else {
                emptyList()
            }
            val outcome = samplePoints(
                points = points,
                material = material,
                seed = seed,
                octaves = octaves,
                decay = decay,
                tileSize = gridSize,
            )
            return when (outcome) {
                is PaperNoiseOutcome.Sampled -> PaperNoiseOutcome.Seamless(
                    tile = SeamlessTile(size = gridSize, samples = outcome.field.samples),
                    reason = "格点坐标按瓦片周期 $gridSize 取模哈希，右缘接左缘、上缘接下缘逐位对齐",
                )
                is PaperNoiseOutcome.Degraded -> outcome
                is PaperNoiseOutcome.Seamless -> outcome
                is PaperNoiseOutcome.InsufficientData -> outcome
            }
        }

        /**
         * 入口校验：返回非空即对应边界态；null 表示全部闸口通过。
         * 校验顺序固定：非有限 → 种子 → 材质 → 点列表空 → 瓦片尺寸 → 倍频数；
         * 衰减非有限也在本闸收口，越界夹取留给出入口装配。
         */
        private fun validate(
            points: List<Point2D>,
            material: MaterialPreset?,
            seed: Number?,
            octaves: Int,
            decay: Double,
            tileSize: Int,
        ): PaperNoiseOutcome? {
            // ① 非有限值会沿插值 / 倍频链污染整份场，入口即拒。
            if (!decay.isFinite() || points.any { !it.x.isFinite() || !it.y.isFinite() }) {
                return PaperNoiseOutcome.InsufficientData(
                    "坐标或衰减含非有限值（NaN / ±Infinity），无法计算噪声场",
                )
            }
            // ② 种子：缺失不猜默认值；非整数（如 42.5）无法派生长整型确定性序列，拒入。
            if (seed == null) {
                return PaperNoiseOutcome.Degraded(
                    field = placeholderField(),
                    reason = "种子缺失：确定性噪声场必须显式给定整数种子",
                )
            }
            val seedDbl = seed.toDouble()
            if (!seedDbl.isFinite()) {
                return PaperNoiseOutcome.InsufficientData("种子含非有限值（NaN / ±Infinity），无法派生序列")
            }
            if (seedDbl % 1.0 != 0.0) {
                return PaperNoiseOutcome.Degraded(
                    field = placeholderField(),
                    reason = "种子非整数：$seedDbl，只接受整数值作为确定性种子",
                )
            }
            // ③ 材质未知不猜最近材质，交上层显式传入预设枚举。
            if (material == null) {
                return PaperNoiseOutcome.Degraded(
                    field = placeholderField(),
                    reason = "材质预设未知：null；不猜默认材质，须上层显式传入 MaterialPreset 之一",
                )
            }
            // ④ 采样点列表为空：没有可出样的坐标，不凭空补一张空瓦片。
            if (points.isEmpty()) {
                return PaperNoiseOutcome.Degraded(
                    field = placeholderField(),
                    reason = "采样点列表为空：至少需要 1 个坐标才能生成噪声场",
                )
            }
            // ⑤ 瓦片周期 0 / 负：取模周期不存在，边界无法对齐，拒入而不是按 1 兜底。
            if (tileSize <= 0) {
                return PaperNoiseOutcome.Degraded(
                    field = placeholderField(),
                    reason = "瓦片尺寸为非正值：$tileSize，瓦片周期必须 > 0",
                )
            }
            // ⑥ 倍频数 ≤ 0：fbm 无层可叠，语义不成立，拒入而不是按 1 兜底。
            if (octaves <= 0) {
                return PaperNoiseOutcome.Degraded(
                    field = placeholderField(),
                    reason = "倍频数为非正值：$octaves，倍频数必须 ≥ $MIN_OCTAVES",
                )
            }
            return null
        }

        /** 拒入占位场：samples 为空、参数归零；KDoc 已声明上层不得消费占位材质。 */
        private fun placeholderField(): PaperField = PaperField(
            material = MaterialPreset.RICE_PAPER,
            seed = 0L,
            octaves = 0,
            decay = 0.0,
            tileSize = 0,
            samples = emptyList(),
        )

        /** 种子归一为 Long：整数校验已在 [validate] 收口，此处只做窄化。 */
        private fun normalizeSeed(seed: Number): Long = seed.toDouble().toLong()

        /**
         * 单点双通道出样：底噪 fbm 叠加随明暗层叠的颗粒，纤维通道按方向场拉长另出一层。
         * 两条通道都夹回 [0,1]，数值不越界。
         */
        private fun sampleAt(
            x: Double,
            y: Double,
            preset: PresetProfile,
            seed: Long,
            octaves: Int,
            decay: Double,
            tileSize: Int,
        ): NoiseSample {
            val base = fbm(x, y, tileSize, seed, octaves, decay)
            val grain = speckle(x, y, seed, tileSize)
            // 颗粒密度随明暗层叠：暗区（base 低）叠颗粒更厚，亮区少颗粒，避免纸面发花。
            val grainWeight = preset.grainDensity * (1.0 - base)
            val intensity = base * (1.0 - grainWeight) +
                grain * grainWeight * preset.grainContrast
            val fiber = fiberChannel(x, y, preset, seed, octaves, decay, tileSize)
            return NoiseSample(
                x = x,
                y = y,
                intensity = intensity.coerceIn(0.0, 1.0),
                fiber = fiber.coerceIn(0.0, 1.0),
            )
        }

        /**
         * 纤维通道：按方向场压缩采样坐标后再叠一层 fbm；绢帛取横纹 / 帘纹两层中值。
         * 纤维权重把通道向中灰收窄，权重越低纤维起伏越弱。
         */
        private fun fiberChannel(
            x: Double,
            y: Double,
            preset: PresetProfile,
            seed: Long,
            octaves: Int,
            decay: Double,
            tileSize: Int,
        ): Double {
            val stretched = when (preset.direction) {
                FiberDirection.HORIZONTAL_LAID -> fbm(
                    x, y * preset.fiberStretch, tileSize,
                    seed xor FIBER_SALT, octaves, decay,
                )
                FiberDirection.CURTAIN -> fbm(
                    x * preset.fiberStretch, y, tileSize,
                    seed xor FIBER_SALT, octaves, decay,
                )
                FiberDirection.WOVEN -> {
                    val a = fbm(
                        x, y * preset.fiberStretch, tileSize,
                        seed xor FIBER_SALT, octaves, decay,
                    )
                    val b = fbm(
                        x * preset.fiberStretch, y, tileSize,
                        seed xor WOVEN_SECOND_SALT, octaves, decay,
                    )
                    (a + b) / 2.0
                }
            }
            return 0.5 + (stretched - 0.5) * preset.fiberWeight
        }

        /**
         * fbm 多倍频叠加：每层频率翻倍、振幅乘衰减；结果按振幅和归一化到 [0,1]，
         * 避免层数变化时整体亮度漂移。
         */
        private fun fbm(
            x: Double,
            y: Double,
            period: Int,
            seed: Long,
            octaves: Int,
            decay: Double,
        ): Double {
            var amplitude = 1.0
            var frequency = 1.0
            var sum = 0.0
            var norm = 0.0
            repeat(octaves) { octave ->
                val layerPeriod = if (period > 0) period shl octave else 0
                sum += amplitude * valueNoise(x * frequency, y * frequency, layerPeriod, seed, octave)
                norm += amplitude
                amplitude *= decay
                frequency *= 2.0
            }
            return if (norm > 0.0) sum / norm else 0.0
        }

        /**
         * 双线性值噪声：格点哈希取 [0,1)，角点间 smoothstep 插值；period > 0 时格点坐标
         * 按周期取模，保证跨瓦片边缘格点共享哈希，接缝无缝。
         */
        private fun valueNoise(
            x: Double,
            y: Double,
            period: Int,
            seed: Long,
            octave: Int,
        ): Double {
            val xi = floor(x).toInt()
            val yi = floor(y).toInt()
            val xf = x - xi
            val yf = y - yi
            val sx = smoothstep(xf)
            val sy = smoothstep(yf)

            fun corner(ix: Int, iy: Int): Double {
                val wx = wrapPeriod(ix, period)
                val wy = wrapPeriod(iy, period)
                return latticeHash(wx, wy, seed, octave)
            }

            val n00 = corner(xi, yi)
            val n10 = corner(xi + 1, yi)
            val n01 = corner(xi, yi + 1)
            val n11 = corner(xi + 1, yi + 1)
            val nx0 = n00 + (n10 - n00) * sx
            val nx1 = n01 + (n11 - n01) * sx
            return nx0 + (nx1 - nx0) * sy
        }

        /** 格点坐标按周期取模：period ≤ 0 时原样返回（自由场不平铺）。 */
        private fun wrapPeriod(v: Int, period: Int): Int =
            if (period <= 0) v else ((v % period) + period) % period

        /** smoothstep 缓动：t²(3−2t)，消除双线性插值在格点处的硬过渡。 */
        private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

        /**
         * 高频颗粒：独立哈希格网取值 [0,1)，与 fbm 结构层错开模位；
         * 颗粒密度 / 反差由材质剖面在 [sampleAt] 施用，本函数只出单频强度。
         * period > 0 时颗粒格网同样按瓦片周期取模，保证跨瓦片边缘颗粒哈希对齐、接缝无缝。
         */
        private fun speckle(x: Double, y: Double, seed: Long, period: Int): Double {
            val grainPeriod = if (period > 0) (period * GRAIN_CELL).toInt() else 0
            val gx = wrapPeriod(floor(x * GRAIN_CELL).toInt(), grainPeriod)
            val gy = wrapPeriod(floor(y * GRAIN_CELL).toInt(), grainPeriod)
            return latticeHash(gx, gy, seed xor GRAIN_SALT, 0)
        }

        /**
         * 格点确定性哈希：整数乘法雪崩后取正 31 位折算 [0,1)；
         * 不调用任何平台随机源，同格点 / 同种子 / 同倍频序号逐位相同。
         */
        private fun latticeHash(gx: Int, gy: Int, seed: Long, octave: Int): Double {
            var h: Long = seed
            h = h xor (gx.toLong() * MUL_X)
            h = h xor (gy.toLong() * MUL_Y)
            h = h xor (octave.toLong() * MUL_OCTAVE)
            h = h xor (h ushr 33)
            h *= MIX_ROUND
            h = h xor (h ushr 33)
            return (h and HASH_MASK).toDouble() / (HASH_MASK.toDouble() + 1.0)
        }
    }
}

/**
 * 纸面噪声场纯函数门面（归功能侧）：规则全部收口在
 * [PaperNoiseTextureContract.Contract]，本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [PaperNoiseTextureContract.PaperNoiseOutcome]，不裸写嵌套类型。
 */
object PaperNoiseTextureResolver : PaperNoiseTextureContract {

    /** 自由场采样门面：委托 [PaperNoiseTextureContract.Contract.samplePoints]，纯函数无附加状态。 */
    fun samplePoints(
        points: List<PaperNoiseTextureContract.Point2D>,
        material: PaperNoiseTextureContract.MaterialPreset?,
        seed: Number?,
        octaves: Int = PaperNoiseTextureContract.Contract.DEFAULT_OCTAVES,
        decay: Double = PaperNoiseTextureContract.Contract.DEFAULT_DECAY,
        tileSize: Int = PaperNoiseTextureContract.Contract.DEFAULT_TILE_SIZE,
    ): PaperNoiseTextureContract.PaperNoiseOutcome =
        PaperNoiseTextureContract.Contract.samplePoints(
            points, material, seed, octaves, decay, tileSize,
        )

    /** 无缝瓦片门面：委托 [PaperNoiseTextureContract.Contract.buildTile]，纯函数无附加状态。 */
    fun buildTile(
        gridSize: Int,
        material: PaperNoiseTextureContract.MaterialPreset?,
        seed: Number?,
        octaves: Int = PaperNoiseTextureContract.Contract.DEFAULT_OCTAVES,
        decay: Double = PaperNoiseTextureContract.Contract.DEFAULT_DECAY,
    ): PaperNoiseTextureContract.PaperNoiseOutcome =
        PaperNoiseTextureContract.Contract.buildTile(gridSize, material, seed, octaves, decay)
}
