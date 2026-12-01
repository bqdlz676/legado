package io.legado.app.core.render

/**
 * 纸墨质感合成层排序与混合参数契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 〔分工·冻结〕W45 [SilkTextureContract] 只求解绢帛单层底纹参数，本件不重复求解纹理，
 * 只把底纹作为五层之一纳入合成序；W54 [RenderBudgetContract] 负责预算决策与档位
 * （[RenderBudgetContract.DeviceTier]），本件档位直接吃 W54 枚举，不另立档位、不读系统服务。
 * 本件职责：五层固定合成序、每层混合模式与不透明度、按档位降级跳层并给补偿参数、重叠
 * 面积加权等效不透明度；实际 Canvas 绘制 / RenderEffect 接线归视觉层另单，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 check-core-purity.py 判红）。
 *
 * 〔层序·冻结〕自下而上 SILK_BASE → PAPER_GRAIN → INK_MARK → SHADOW → GLOW；层序不可由
 * 输入打乱，输出 order 恒等于 [Contract.LAYER_ORDER]。〔降级〕高档全保，中档跳辉光，
 * 低档跳辉光与阴影；跳层份额摊到相邻保留层补偿，结果标 [CompositeOutcome.Simplified]。
 * 〔边界〕层空 / 角色重复 / 档位未知 / 不透明度或重叠比例越界 / 模式未登记 →
 * [CompositeOutcome.Unsupported]；NaN / ±Infinity → [CompositeOutcome.InsufficientData]；
 * 禁 null 兜底、禁裸抛。纯函数：不读时钟 / 平台状态、不绘制，同输入两次合成逐项相等。
 */
interface MaterialCompositeContract {

    /**
     * 合成层角色：五层固定枚举；角色即层位，不允许通过输入顺序改底上位置。
     */
    enum class LayerRole {
        /** 底纹（绢帛）：最下层，铺暖白绢帛基调，对应 W45 单层纹理产物的落点。 */
        SILK_BASE,

        /** 纸纹：第二层，纤维颗粒正片叠底压进底纹，不覆盖墨色。 */
        PAPER_GRAIN,

        /** 墨迹：第三层，文字 / 墨渍本体，正片叠底与纸纹咬合。 */
        INK_MARK,

        /** 阴影：第四层，书页 / 卡片投影，正片叠底收形，位于墨迹之上、辉光之下。 */
        SHADOW,

        /** 辉光：最上层，暖金扫光与边缘柔光；中档起跳过，补偿份额摊到纸纹与墨迹。 */
        GLOW,
    }

    /**
     * 混合模式：只登记四种常用纸面混合；未登记的模式交 [Contract.parseBlend] 判 null，
     * 不由内核就近猜一个。
     */
    enum class BlendMode {
        /** 正常（src-over）：本层按不透明度直接覆盖下层，用于最底部基调层。 */
        NORMAL,

        /** 正片叠底：底色相乘变暗，用于纸纹 / 墨迹 / 阴影这类压暗层。 */
        MULTIPLY,

        /** 叠加：反差叠加，用于需要抬高中间调对比的保留层。 */
        OVERLAY,

        /** 柔光：低反差柔光提亮，用于最上层暖金辉光，不抢墨色。 */
        SOFT_LIGHT,
    }

    /**
     * 输入层描述（纯数据，不绑定平台 Paint / Layer 类型）。
     *
     * @param role 层角色；同一角色在一次合成里只允许出现一次
     * @param blend 混合模式；必须落在 [Contract.REGISTERED_BLEND_MODES] 登记集内
     * @param opacity 本层不透明度，闭区间 [0, 1]；0 表示本层不参与叠加
     * @param overlapAreaRatio 与紧邻下层重叠面积比例，闭区间 [0, 1]；等效不透明度按此加权
     */
    data class CompositeInput(
        val role: LayerRole,
        val blend: BlendMode,
        val opacity: Double,
        val overlapAreaRatio: Double,
    )

    /**
     * 输出合成层快照（不可变；上层只取层序 / 混合 / 等效不透明度，不回写内核状态）。
     *
     * @param opacity 补偿后的本层不透明度，闭区间 [0, 1]
     * @param effectiveOpacity 面积加权等效不透明度：下层不透明度按重叠比例混入，底纹层下按透底计
     */
    data class CompositeLayer(
        val role: LayerRole,
        val blend: BlendMode,
        val opacity: Double,
        val overlapAreaRatio: Double,
        val effectiveOpacity: Double,
    )

    /**
     * 跳层补偿条目：被跳过层份额摊到某一保留层后的不透明度调整记录。
     *
     * @param baseOpacity 补偿前不透明度，闭区间 [0, 1]
     * @param compensatedOpacity 补偿后不透明度，已夹取到 [0, 1] 端点内
     * @param note 补偿来源与摊薄去向，供视觉层回源核对，不夹带绘制指令
     */
    data class LayerCompensation(
        val role: LayerRole,
        val baseOpacity: Double,
        val compensatedOpacity: Double,
        val note: String,
    )

    /** 合成封闭结果四态 sealed；每个边界态都带可读理由，禁 null、禁裸抛。 */
    sealed interface CompositeOutcome {

        /**
         * 全量合成：档位未触发跳层，五层（或输入实际保留层）按固定序输出。
         *
         * @param layers 按自下而上序排列的合成层快照
         * @param order 角色层序，恒等于 [Contract.LAYER_ORDER] 中保留下来的前缀次序
         */
        data class Composited(
            val layers: List<CompositeLayer>,
            val order: List<LayerRole>,
        ) : CompositeOutcome

        /**
         * 简化合成：按档位跳过若干层，保留层带补偿参数输出；[skipped] 为被跳过角色，
         * [compensation] 为保留层收到的份额摊薄记录，视觉层不得假装被跳层仍在上屏。
         */
        data class Simplified(
            val layers: List<CompositeLayer>,
            val skipped: List<LayerRole>,
            val compensation: List<LayerCompensation>,
            val reason: String,
        ) : CompositeOutcome

        /**
         * 不可受理：层列表为空、角色重复、档位未知、不透明度 / 重叠比例越界、
         * 混合模式未登记等规格外输入；[reason] 说明哪一项不合法，core 不猜最近层、
         * 不就近截断到端点。
         */
        data class Unsupported(val reason: String) : CompositeOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity 等非有限值，无法参与加权与补偿计算；
         * [reason] 说明缺哪一项，上层补值后重算。
         */
        data class InsufficientData(val reason: String) : CompositeOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 不透明度合法区间下界（0.0 = 完全透明）。 */
        const val MIN_OPACITY: Double = 0.0

        /** 不透明度合法区间上界（1.0 = 完全不透明）。 */
        const val MAX_OPACITY: Double = 1.0

        /** 重叠面积比例合法区间下界（无重叠）。 */
        const val MIN_OVERLAP_RATIO: Double = 0.0

        /** 重叠面积比例合法区间上界（完全重叠）。 */
        const val MAX_OVERLAP_RATIO: Double = 1.0

        /** 辉光跳过时摊到纸纹 / 墨迹的不透明度补偿增量；暖金份额不凭空消失。 */
        const val GLOW_SKIP_BOOST: Double = 0.10

        /** 阴影跳过时摊到墨迹的不透明度补偿增量；投影深度由墨色自身压暗承接。 */
        const val SHADOW_SKIP_BOOST: Double = 0.08

        /**
         * 固定层序（自下而上）：底纹 → 纸纹 → 墨迹 → 阴影 → 辉光；输出 order 必须
         * 与本表保留下来的部分逐项一致，单测逐位钉死该次序。
         */
        val LAYER_ORDER: List<LayerRole> = listOf(
            LayerRole.SILK_BASE,
            LayerRole.PAPER_GRAIN,
            LayerRole.INK_MARK,
            LayerRole.SHADOW,
            LayerRole.GLOW,
        )

        /** 已登记混合模式集；未在本集内的模式一律拒入，不做就近猜解。 */
        val REGISTERED_BLEND_MODES: Set<BlendMode> = BlendMode.entries.toSet()

        /** 角色默认混合模式表：底纹正常，纸纹 / 墨迹 / 阴影正片叠底，辉光柔光。 */
        private val DEFAULT_BLENDS: Map<LayerRole, BlendMode> = mapOf(
            LayerRole.SILK_BASE to BlendMode.NORMAL,
            LayerRole.PAPER_GRAIN to BlendMode.MULTIPLY,
            LayerRole.INK_MARK to BlendMode.MULTIPLY,
            LayerRole.SHADOW to BlendMode.MULTIPLY,
            LayerRole.GLOW to BlendMode.SOFT_LIGHT,
        )

        /** 取角色登记的默认混合模式；输入未显式给模式的占位层按此装配。 */
        fun defaultBlend(role: LayerRole): BlendMode = DEFAULT_BLENDS.getValue(role)

        /** 档位降级剖面：跳过角色表集中一处定义，函数体不散落档位判断。 */
        private data class TierProfile(
            val skipped: List<LayerRole>,
        )

        /**
         * 档位剖面表（档位来源 W54 [RenderBudgetContract.DeviceTier]）：
         * - HIGH：五层全保；
         * - MEDIUM：跳过最上辉光，全屏叠加开销最大的一层先让；
         * - LOW：跳过辉光与阴影，保底纹 / 纸纹 / 墨迹三层骨架。
         * 是否降级由结果态 [CompositeOutcome.Simplified] 本身表达，不再另挂标记位。
         */
        private val PROFILES: Map<RenderBudgetContract.DeviceTier, TierProfile> = mapOf(
            RenderBudgetContract.DeviceTier.HIGH to TierProfile(
                skipped = emptyList(),
            ),
            RenderBudgetContract.DeviceTier.MEDIUM to TierProfile(
                skipped = listOf(LayerRole.GLOW),
            ),
            RenderBudgetContract.DeviceTier.LOW to TierProfile(
                skipped = listOf(LayerRole.GLOW, LayerRole.SHADOW),
            ),
        )

        /** 辉光跳过时承担暖金份额的保留层：纸纹与墨迹。 */
        private val GLOW_COMPENSATION_TARGETS: List<LayerRole> = listOf(
            LayerRole.PAPER_GRAIN,
            LayerRole.INK_MARK,
        )

        /** 阴影跳过时承担深度份额的保留层：墨迹自身压暗承接投影。 */
        private val SHADOW_COMPENSATION_TARGETS: List<LayerRole> = listOf(
            LayerRole.INK_MARK,
        )

        /** 混合模式标签别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val BLEND_LABELS: Map<BlendMode, List<String>> = mapOf(
            BlendMode.NORMAL to listOf("正常", "normal", "src-over", "source-over"),
            BlendMode.MULTIPLY to listOf("正片叠底", "multiply", "mult"),
            BlendMode.OVERLAY to listOf("叠加", "overlay"),
            BlendMode.SOFT_LIGHT to listOf("柔光", "soft-light", "softlight"),
        )

        /**
         * 一次纯合成：吃入输入层列表与 W54 档位，输出层序 / 混合 / 补偿 / 等效不透明度。
         *
         * 校验顺序：非有限 → 层列表空 → 角色重复 → 档位未知 → 不透明度越界 →
         * 重叠比例越界 → 混合模式未登记；任一不合法直接返回对应边界态，不推进合成。
         *
         * @param inputs 输入层描述列表；角色不得重复，不透明度 / 重叠比例落在 [0, 1]
         * @param tier W54 预算给出的设备档；null 表示档位未知，落 Unsupported
         */
        fun compose(
            inputs: List<CompositeInput>,
            tier: RenderBudgetContract.DeviceTier?,
        ): CompositeOutcome {
            // ① 非有限值会沿加权 / 补偿链污染整份合成结果，入口即拒。
            if (inputs.any {
                    !it.opacity.isFinite() || !it.overlapAreaRatio.isFinite()
                }
            ) {
                return CompositeOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity），无法计算等效不透明度",
                )
            }

            // ② 层列表为空：没有任何质感层可排序，不猜一套默认五层兜底。
            if (inputs.isEmpty()) {
                return CompositeOutcome.Unsupported("层列表为空：至少需要 1 个质感层才能合成")
            }

            // ③ 同角色重复：五层各占一个层位，重复角色会叠出两个同层位，拒入。
            val seenRoles = HashSet<LayerRole>()
            for (input in inputs) {
                if (!seenRoles.add(input.role)) {
                    return CompositeOutcome.Unsupported(
                        "层角色重复：${input.role} 出现多次，同一层位只允许一个层",
                    )
                }
            }

            // ④ 档位未知不猜最近档位，交上层补 W54 档位后重算。
            if (tier == null) {
                return CompositeOutcome.Unsupported("渲染档位未知：不猜最近档位，交 W54 预算补档后重算")
            }

            // ⑤ 不透明度 / 重叠比例越界：有限值但超出 [0, 1] 闭区间，拒入而不夹取。
            for (input in inputs) {
                if (input.opacity < MIN_OPACITY || input.opacity > MAX_OPACITY) {
                    return CompositeOutcome.Unsupported(
                        "不透明度越界：${input.role} = ${input.opacity}，须落在 [0, 1] 闭区间",
                    )
                }
                if (input.overlapAreaRatio < MIN_OVERLAP_RATIO ||
                    input.overlapAreaRatio > MAX_OVERLAP_RATIO
                ) {
                    return CompositeOutcome.Unsupported(
                        "重叠面积比例越界：${input.role} = ${input.overlapAreaRatio}，" +
                            "须落在 [0, 1] 闭区间",
                    )
                }
            }

            // ⑥ 混合模式未登记：登记集之外的模式不就近猜解，交上层换登记模式后重算。
            for (input in inputs) {
                if (input.blend !in REGISTERED_BLEND_MODES) {
                    return CompositeOutcome.Unsupported(
                        "混合模式未登记：${input.role} 使用 ${input.blend}，" +
                            "只支持四选一的登记混合模式",
                    )
                }
            }

            val profile = PROFILES.getValue(tier)
            val retainedRoles = LAYER_ORDER.filter { role -> role !in profile.skipped }
            val retainedInputs = inputs.filter { it.role in retainedRoles }
                .associateBy { it.role }

            // ⑧ 输入未给出的层位：按默认混合模式补零不透明度占位，保证层序完整；
            //   不透明度 0 表示该层本帧不参与叠加，不凭空补观感层。
            val assembled: Map<LayerRole, CompositeInput> = retainedRoles.associateWith { role ->
                retainedInputs[role] ?: CompositeInput(
                    role = role,
                    blend = DEFAULT_BLENDS.getValue(role),
                    opacity = MIN_OPACITY,
                    overlapAreaRatio = MIN_OVERLAP_RATIO,
                )
            }

            // ⑨ 跳层补偿：被跳过层的份额按系数摊到相邻保留层，补偿后夹回 [0, 1]。
            val compensation = compensate(
                assembled = assembled,
                skipped = profile.skipped,
            )
            val boostedOpacity = compensation.associate { it.role to it.compensatedOpacity }

            // ⑩ 自下而上装配输出层；等效不透明度按重叠面积比例与紧邻下层加权。
            var lowerOpacity = MIN_OPACITY
            val layers = retainedRoles.map { role ->
                val input = assembled.getValue(role)
                val ownOpacity = boostedOpacity[role] ?: input.opacity
                val effective = effectiveOpacity(
                    ownOpacity = ownOpacity,
                    lowerOpacity = lowerOpacity,
                    overlapAreaRatio = input.overlapAreaRatio,
                )
                lowerOpacity = effective
                CompositeLayer(
                    role = role,
                    blend = input.blend,
                    opacity = ownOpacity,
                    overlapAreaRatio = input.overlapAreaRatio,
                    effectiveOpacity = effective,
                )
            }

            return if (profile.skipped.isEmpty()) {
                CompositeOutcome.Composited(
                    layers = layers,
                    order = retainedRoles,
                )
            } else {
                CompositeOutcome.Simplified(
                    layers = layers,
                    skipped = profile.skipped,
                    compensation = compensation,
                    reason = "按 ${tier} 档跳过 ${profile.skipped.joinToString("、")}，" +
                        "份额已摊到相邻保留层补偿",
                )
            }
        }

        /**
         * 标签解析混合模式：接受中文 / 英文别名与枚举名；识别不出返回 null（交
         * [compose] 走 Unsupported 分支），不抛异常、不猜最近条目。
         */
        fun parseBlend(label: String?): BlendMode? {
            val key = label?.trim().orEmpty()
            return BlendMode.entries.firstOrNull { mode ->
                mode.name == key || BLEND_LABELS[mode].orEmpty().contains(key)
            }
        }

        /**
         * 面积加权等效不透明度：重叠区按比例混入紧邻下层不透明度，非重叠区取本层；
         * 底纹层之下按画布透底（下层不透明度 0）计。公式：
         * `effective = own × (1 − w) + lower × w`，w 为重叠面积比例。
         */
        fun effectiveOpacity(
            ownOpacity: Double,
            lowerOpacity: Double,
            overlapAreaRatio: Double,
        ): Double {
            val w = overlapAreaRatio.coerceIn(MIN_OVERLAP_RATIO, MAX_OVERLAP_RATIO)
            val mixed = ownOpacity * (1.0 - w) + lowerOpacity * w
            return mixed.coerceIn(MIN_OPACITY, MAX_OPACITY)
        }

        /**
         * 装配跳层补偿记录：辉光份额摊纸纹 / 墨迹，阴影份额摊墨迹；补偿增量逐跳层
         * 累加，撞 [MAX_OPACITY] 即止，不为抬观感越过不透明度上界。
         */
        private fun compensate(
            assembled: Map<LayerRole, CompositeInput>,
            skipped: List<LayerRole>,
        ): List<LayerCompensation> {
            val baseByRole = assembled.mapValues { it.value.opacity }
            val boosts = HashMap<LayerRole, Double>()
            val notes = HashMap<LayerRole, MutableList<String>>()

            for (role in skipped) {
                val (targets, boost, note) = when (role) {
                    LayerRole.GLOW -> Triple(
                        GLOW_COMPENSATION_TARGETS,
                        GLOW_SKIP_BOOST,
                        "辉光跳过：暖金份额摊到纸纹 / 墨迹，不透明度 +$GLOW_SKIP_BOOST",
                    )
                    LayerRole.SHADOW -> Triple(
                        SHADOW_COMPENSATION_TARGETS,
                        SHADOW_SKIP_BOOST,
                        "阴影跳过：投影深度由墨迹自身压暗承接，不透明度 +$SHADOW_SKIP_BOOST",
                    )
                    LayerRole.SILK_BASE,
                    LayerRole.PAPER_GRAIN,
                    LayerRole.INK_MARK -> Triple(emptyList(), 0.0, "")
                }
                for (target in targets) {
                    if (target in assembled) {
                        boosts[target] = (boosts[target] ?: 0.0) + boost
                        notes.getOrPut(target) { mutableListOf() }.add(note)
                    }
                }
            }

            return boosts.map { (role, boost) ->
                val base = baseByRole.getValue(role)
                val compensated = (base + boost).coerceIn(MIN_OPACITY, MAX_OPACITY)
                LayerCompensation(
                    role = role,
                    baseOpacity = base,
                    compensatedOpacity = compensated,
                    note = notes.getValue(role).joinToString("；"),
                )
            }.sortedBy { LAYER_ORDER.indexOf(it.role) }
        }
    }
}

/**
 * 纸墨质感合成纯函数求解器（归功能侧）：规则收口在 [MaterialCompositeContract.Contract]，
 * 本对象只做门面转发。实现体内嵌套类型一律用全限定名，不裸写。
 */
object MaterialCompositeResolver : MaterialCompositeContract {

    /** 合成门面：委托 [MaterialCompositeContract.Contract.compose]，纯函数无附加状态。 */
    fun compose(
        inputs: List<MaterialCompositeContract.CompositeInput>,
        tier: RenderBudgetContract.DeviceTier?,
    ): MaterialCompositeContract.CompositeOutcome =
        MaterialCompositeContract.Contract.compose(inputs, tier)

    /** 混合模式标签解析门面：委托 [MaterialCompositeContract.Contract.parseBlend]。 */
    fun parseBlend(label: String?): MaterialCompositeContract.BlendMode? =
        MaterialCompositeContract.Contract.parseBlend(label)
}
