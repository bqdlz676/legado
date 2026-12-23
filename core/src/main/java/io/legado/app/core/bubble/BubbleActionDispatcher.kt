package io.legado.app.core.bubble

/**
 * 气泡「动作派发」纯 JVM 内核（B-S8 闭环末件）。
 *
 * 〔冻结对齐〕全 app 冻结动作层级为 `app/help/bubble/contract.Action` 五子类：
 * OpenMap / OpenPerson / OpenTimeline / OpenRelation / OpenArtifact（切片-02:14-18；
 * 契约索引 FROZEN 段）。本 core 镜像只持有 [BubbleAction] 既有四子类；第五子类
 * OpenArtifact 不在 core 另造 sealed 副本，改由 [ArtifactDispatch] 纯数据载体带出，
 * 由 app 接线层映射到冻结 `Action.OpenArtifact(artifactId, type)`。本件不新增、不删除、
 * 不改写任一冻结动作的主键参。
 *
 * 〔派发口径回源〕切片-02:21 字段表末列：人名 OpenPerson / OpenRelation；地名 OpenMap；
 * 年号 / 干支 OpenTimeline；字 / 典故行 action 为「—」（无可执行跳转）；名物走详情 Sheet
 * 一级跳转 OpenArtifact。动作类别须落在 [Kind.permittedActions] 内，违例留痕归
 * [BubbleContentPolicy]，本件不删动作、不越类别补动作。
 *
 * 〔职责边界〕本件只按家族 + 注入事实装动作；不查档案 / 地名库、不触网、不读时钟；
 * 候选归并与同名选择归 [ContextAnchorResolver]，文案装配归 [BubbleContentAssembler]。
 */
object BubbleActionDispatcher {

    /**
     * 派发入口。
     *
     * @param family 类型判定家族（[BubbleTypeClassifier] 结论）。
     * @param packet 上层注入的事实包；主键参缺源时跳过对应动作，不拿空串冒充主键。
     * @return [DispatchResult]：可直接上气泡的四子类动作清单 + 名物载体（非名物家族为 null）。
     */
    fun dispatch(family: BubbleFamily, packet: BubbleFactPacket): DispatchResult {
        val actions = mutableListOf<BubbleAction>()
        var artifact: ArtifactDispatch? = null

        when (family) {
            BubbleFamily.PERSON -> {
                val name = packet.personName?.takeIf { it.isNotBlank() }
                    ?: packet.token.takeIf { it.isNotBlank() }
                if (name != null) {
                    actions += BubbleAction.OpenPerson(name = name, personId = packet.personId)
                    packet.relationCounterpart?.takeIf { it.isNotBlank() }?.let { counterpart ->
                        actions += BubbleAction.OpenRelation(name = name, counterpart = counterpart)
                    }
                }
            }

            BubbleFamily.PLACE -> {
                val placeId = packet.placeId?.takeIf { it.isNotBlank() }
                    ?: packet.token.takeIf { it.isNotBlank() }
                if (placeId != null) {
                    actions += BubbleAction.OpenMap(placeId = placeId, placeName = packet.placeName)
                }
            }

            BubbleFamily.ERA -> {
                val year = packet.timelineYear ?: packet.facts.era?.gregorianYear
                if (year != null) {
                    actions += BubbleAction.OpenTimeline(year = year, label = packet.timelineLabel)
                }
            }

            BubbleFamily.ARTIFACT -> {
                val artifactId = packet.artifactId?.takeIf { it.isNotBlank() }
                if (artifactId != null) {
                    artifact = ArtifactDispatch(
                        artifactId = artifactId,
                        type = packet.artifactType?.takeIf { it.isNotBlank() } ?: "",
                    )
                }
            }

            BubbleFamily.ALLUSION, BubbleFamily.WORD, BubbleFamily.CHAR -> Unit
        }

        return DispatchResult(actions = actions.toList(), artifact = artifact)
    }
}

/**
 * 名物动作载体：core 侧不复制冻结 `Action.OpenArtifact` sealed 子类，只携带回链所需两参，
 * 交 app 接线层映射。字段口径与冻结主键参逐字对齐：[artifactId] 名物主键，[type] 名物类别。
 *
 * @param artifactId 名物条目主键（对齐名物库收录号 / 稳定条目键）；不可空。
 * @param type 名物类别 wire 名；缺源为空串，不猜类目。
 */
data class ArtifactDispatch(
    val artifactId: String,
    val type: String,
)

/**
 * 一次派发的结果。
 *
 * @param actions 四子类动作清单；顺序即按钮顺序；无可执行动作为空列表。
 * @param artifact 名物载体；非名物家族或主键缺源时为 null。
 */
data class DispatchResult(
    val actions: List<BubbleAction>,
    val artifact: ArtifactDispatch?,
)
