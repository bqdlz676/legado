package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 称谓推算纯 JVM 验收（只用 org.junit + 标准库）：父子 / 母子 / 兄弟 / 姐妹 / 祖孙 / 堂亲 /
 * 表亲 / 姻亲 / 拟制单标，及同一人、空路径、超三服、类型未登记、性别缺失、排行缺失、确定性等边界。 */
class KinshipAddressingTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun person(name: String, gender: KinGender = KinGender.UNKNOWN) = KinPerson(name, gender)
    private fun step(r: KinRelation, o: AgeOrder = AgeOrder.UNKNOWN) = KinStep(r.name, o)
    private fun addressed(r: KinshipAddressingResult) = r as KinshipAddressingResult.Addressed
    private fun multiple(r: KinshipAddressingResult) = r as KinshipAddressingResult.AddressedMultiple
    private fun fictive(r: KinshipAddressingResult) = r as KinshipAddressingResult.Fictive
    private fun unrelated(r: KinshipAddressingResult) = r as KinshipAddressingResult.Unrelated
    private fun insufficient(r: KinshipAddressingResult) = r as KinshipAddressingResult.InsufficientData

    @Test
    fun `父子称谓A唤B作父长辈父系`() {
        val result = KinshipAddressing.address(
            person("贾政", KinGender.MALE), person("贾赦", KinGender.MALE), listOf(step(KinRelation.PARENT_MALE)),
        )
        // PARENT_MALE 称谓簇含「父 / 父亲」双称，按主源口径落 AddressedMultiple（单称唯一才出 Addressed）。
        assertInstanceOf(KinshipAddressingResult.AddressedMultiple::class.java, result)
        val multiple = multiple(result)
        assertEquals(listOf("父", "父亲"), multiple.terms)
        assertEquals(GenerationTier.ELDER, multiple.tier)
        assertEquals(LineageSide.PATERNAL, multiple.side)
    }

    @Test
    fun `母子称谓A唤B作母长辈母系`() {
        val result = KinshipAddressing.address(
            person("贾宝玉", KinGender.MALE), person("王夫人", KinGender.FEMALE), listOf(step(KinRelation.PARENT_FEMALE)),
        )
        // PARENT_FEMALE 称谓簇含「母 / 母亲」双称，按主源口径落 AddressedMultiple。
        assertInstanceOf(KinshipAddressingResult.AddressedMultiple::class.java, result)
        val multiple = multiple(result)
        assertEquals(listOf("母", "母亲"), multiple.terms)
        assertEquals(GenerationTier.ELDER, multiple.tier)
        assertEquals(LineageSide.MATERNAL, multiple.side)
    }

    @Test
    fun `兄长多称并列兄长大兄家兄`() {
        val result = KinshipAddressing.address(
            person("刘备", KinGender.MALE), person("刘表", KinGender.MALE), listOf(step(KinRelation.SIBLING_OLDER_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.AddressedMultiple::class.java, result)
        val multiple = multiple(result)
        assertEquals(listOf("兄长", "大兄", "家兄"), multiple.terms)
        assertEquals(GenerationTier.PEER, multiple.tier)
        assertTrue(multiple.reason.contains("多种称法并列"))
    }

    @Test
    fun `姐姐妹妹平辈女性长幼分列`() {
        val elder = KinshipAddressing.address(
            person("甲", KinGender.FEMALE), person("乙", KinGender.FEMALE), listOf(step(KinRelation.SIBLING_OLDER_FEMALE)),
        )
        assertInstanceOf(KinshipAddressingResult.AddressedMultiple::class.java, elder)
        assertEquals(listOf("姐", "姊姊"), multiple(elder).terms)
        val younger = KinshipAddressing.address(
            person("甲", KinGender.FEMALE), person("丙", KinGender.FEMALE), listOf(step(KinRelation.SIBLING_YOUNGER_FEMALE)),
        )
        // SIBLING_YOUNGER_FEMALE 称谓簇含「妹 / 妹妹」双称，按主源口径落 AddressedMultiple。
        assertInstanceOf(KinshipAddressingResult.AddressedMultiple::class.java, younger)
        assertEquals(listOf("妹", "妹妹"), multiple(younger).terms)
        assertEquals(GenerationTier.PEER, multiple(younger).tier)
        assertEquals(LineageSide.NONE, multiple(younger).side)
    }

    @Test
    fun `祖孙称谓祖父与孙`() {
        val up = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("祖父", KinGender.MALE),
            listOf(step(KinRelation.PARENT_MALE), step(KinRelation.PARENT_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, up)
        assertEquals("祖父", addressed(up).term)
        assertEquals(GenerationTier.ELDER, addressed(up).tier)
        val down = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("孙", KinGender.MALE),
            listOf(step(KinRelation.CHILD_MALE), step(KinRelation.CHILD_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, down)
        assertEquals("孙", addressed(down).term)
        assertEquals(GenerationTier.JUNIOR, addressed(down).tier)
    }

    @Test
    fun `堂亲称谓父之兄之子为堂兄`() {
        val result = KinshipAddressing.address(
            person("贾琏", KinGender.MALE), person("贾蓉", KinGender.MALE),
            listOf(step(KinRelation.PARENT_MALE), step(KinRelation.SIBLING_YOUNGER_MALE), step(KinRelation.CHILD_MALE, AgeOrder.ELDER)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, result)
        val addressed = addressed(result)
        assertEquals("堂兄", addressed.term)
        assertEquals(LineageSide.PATERNAL, addressed.side)
        assertEquals(GenerationTier.PEER, addressed.tier)
    }

    @Test
    fun `表亲称谓母之兄之子为表弟`() {
        val result = KinshipAddressing.address(
            person("林黛玉", KinGender.FEMALE), person("表兄", KinGender.MALE),
            listOf(step(KinRelation.PARENT_FEMALE), step(KinRelation.SIBLING_OLDER_MALE), step(KinRelation.CHILD_MALE, AgeOrder.YOUNGER)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, result)
        val addressed = addressed(result)
        assertEquals("表弟", addressed.term)
        assertEquals(LineageSide.MATERNAL, addressed.side)
    }

    @Test
    fun `姻亲称谓妻视角公公夫视角岳父`() {
        val wifeView = KinshipAddressing.address(
            person("妻", KinGender.FEMALE), person("夫之父", KinGender.MALE),
            listOf(step(KinRelation.SPOUSE), step(KinRelation.PARENT_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, wifeView)
        assertEquals("公公", addressed(wifeView).term)
        assertEquals(LineageSide.AFFINE, addressed(wifeView).side)
        val husbandView = KinshipAddressing.address(
            person("夫", KinGender.MALE), person("妻之父", KinGender.MALE),
            listOf(step(KinRelation.SPOUSE), step(KinRelation.PARENT_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, husbandView)
        assertEquals("岳父", addressed(husbandView).term)
    }

    @Test
    fun `拟制结拜路径单标Fictive不作血缘计`() {
        val result = KinshipAddressing.address(
            person("刘备", KinGender.MALE), person("关羽", KinGender.MALE), listOf(step(KinRelation.SWORN_BROTHER, AgeOrder.ELDER)),
        )
        assertInstanceOf(KinshipAddressingResult.Fictive::class.java, result)
        val fictive = fictive(result)
        assertEquals("义兄", fictive.term)
        assertEquals(1, fictive.path.size)
    }

    @Test
    fun `同一人拒绝出Unrelated`() {
        val result = KinshipAddressing.address(
            person("贾宝玉", KinGender.MALE), person("贾宝玉", KinGender.MALE), listOf(step(KinRelation.SIBLING_OLDER_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Unrelated::class.java, result)
        assertTrue(unrelated(result).reason.contains("同一人"))
    }

    @Test
    fun `路径空拒入出InsufficientData`() {
        val result = KinshipAddressing.address(person("甲", KinGender.MALE), person("乙", KinGender.MALE), emptyList())
        assertInstanceOf(KinshipAddressingResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("路径为空"))
    }

    @Test
    fun `路径超三服拒绝出Unrelated`() {
        val steps = listOf(
            step(KinRelation.PARENT_MALE), step(KinRelation.PARENT_MALE),
            step(KinRelation.PARENT_MALE), step(KinRelation.PARENT_MALE),
        )
        val result = KinshipAddressing.address(person("甲", KinGender.MALE), person("远祖", KinGender.MALE), steps)
        assertInstanceOf(KinshipAddressingResult.Unrelated::class.java, result)
        assertTrue(unrelated(result).reason.contains("三服"))
    }

    @Test
    fun `关系类型未登记出InsufficientData`() {
        val result = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("乙", KinGender.MALE), listOf(KinStep("SPACESHIP_PILOT")),
        )
        assertInstanceOf(KinshipAddressingResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("未登记"))
    }

    @Test
    fun `配偶性别缺失出InsufficientData`() {
        val result = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("乙", KinGender.UNKNOWN), listOf(step(KinRelation.SPOUSE)),
        )
        assertInstanceOf(KinshipAddressingResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("性别信息缺失"))
    }

    @Test
    fun `母系兄弟为舅父区别于父系伯父`() {
        val uncle = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("舅", KinGender.MALE),
            listOf(step(KinRelation.PARENT_FEMALE), step(KinRelation.SIBLING_OLDER_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, uncle)
        assertEquals("舅父", addressed(uncle).term)
        assertEquals(LineageSide.MATERNAL, addressed(uncle).side)
        val paternal = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("伯", KinGender.MALE),
            listOf(step(KinRelation.PARENT_MALE), step(KinRelation.SIBLING_OLDER_MALE)),
        )
        assertEquals("伯父", addressed(paternal).term)
    }

    @Test
    fun `堂表亲排行缺失出InsufficientData`() {
        val result = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("堂兄弟", KinGender.MALE),
            listOf(step(KinRelation.PARENT_MALE), step(KinRelation.SIBLING_YOUNGER_MALE), step(KinRelation.CHILD_MALE, AgeOrder.UNKNOWN)),
        )
        assertInstanceOf(KinshipAddressingResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("排行"))
    }

    @Test
    fun `兄弟之子为侄姊妹之子为甥`() {
        val nephew = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("侄", KinGender.MALE),
            listOf(step(KinRelation.SIBLING_OLDER_MALE), step(KinRelation.CHILD_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, nephew)
        assertEquals("侄", addressed(nephew).term)
        val sisterSon = KinshipAddressing.address(
            person("甲", KinGender.MALE), person("甥", KinGender.MALE),
            listOf(step(KinRelation.SIBLING_OLDER_FEMALE), step(KinRelation.CHILD_MALE)),
        )
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, sisterSon)
        assertEquals("甥", addressed(sisterSon).term)
    }

    @Test
    fun `同输入两次结果一致确定性`() {
        val steps = listOf(
            step(KinRelation.PARENT_MALE), step(KinRelation.SIBLING_YOUNGER_MALE),
            step(KinRelation.CHILD_FEMALE, AgeOrder.YOUNGER),
        )
        val first = KinshipAddressing.address(person("甲", KinGender.MALE), person("堂妹", KinGender.FEMALE), steps)
        val second = KinshipAddressing.address(person("甲", KinGender.MALE), person("堂妹", KinGender.FEMALE), steps)
        assertEquals(first, second)
        assertInstanceOf(KinshipAddressingResult.Addressed::class.java, first)
        assertEquals("堂妹", addressed(first).term)
    }
}
