package io.legado.app.core.bookidentity

import io.legado.app.core.bookidentity.norm.AuthorNormalizer
import io.legado.app.core.bookidentity.norm.IsbnCheck
import io.legado.app.core.bookidentity.norm.TitleNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 归一化测试：覆盖书名全角/标点/后缀/繁简/小写、作者尾缀/国籍/多人排序、ISBN 校验位。
 */
class TitleNormalizerTest {

    @Test
    fun `全角字母转半角并小写`() {
        assertEquals("abc", TitleNormalizer.of("ＡＢＣ"))
    }

    @Test
    fun `全角空格被剔除`() {
        assertEquals("三体全集", TitleNormalizer.of("三体　全集"))
    }

    @Test
    fun `常见标点被剔除`() {
        assertEquals("三体黑暗森林", TitleNormalizer.of("三体：黑暗森林"))
    }

    @Test
    fun `全本后缀被去除`() {
        assertEquals("红楼梦", TitleNormalizer.of("红楼梦全本"))
    }

    @Test
    fun `修订版后缀被去除`() {
        assertEquals("围城", TitleNormalizer.of("围城修订版"))
    }

    @Test
    fun `繁体常用字映射为简体`() {
        assertEquals("剑客行", TitleNormalizer.of("劍客行"))
    }

    @Test
    fun `英文转小写`() {
        assertEquals("thelord", TitleNormalizer.of("The Lord"))
    }

    @Test
    fun `空白输入归一为空串`() {
        assertEquals("", TitleNormalizer.of(""))
    }

    @Test
    fun `作者著尾缀被去除`() {
        assertEquals("鲁迅", AuthorNormalizer.of("鲁迅著"))
    }

    @Test
    fun `国籍方括号与著尾缀同时去除`() {
        assertEquals("奥威尔", AuthorNormalizer.of("[英] 奥威尔 著"))
    }

    @Test
    fun `多作者按排序拼接`() {
        assertEquals("古龙、金庸", AuthorNormalizer.of("金庸、古龙"))
    }

    @Test
    fun `斜杠分隔的多作者切分排序`() {
        // 排序口径与 ShelfOrderPolicy.compareText 一致：UTF-16 代码单元字典序（String.compareTo 语义），
        // 不按拼音 / Collator（纯 JVM 规避 Locale 漂移）；码位 张 U+5F20 < 李 U+674E，故升序为 张三、李四。
        assertEquals("张三、李四", AuthorNormalizer.of("张三/李四"))
    }

    @Test
    fun `合法 ISBN-10 归一为数字串`() {
        assertEquals("0306406152", IsbnCheck.normalize("0-306-40615-2"))
    }

    @Test
    fun `合法 ISBN-13 归一为数字串`() {
        assertEquals("9780306406157", IsbnCheck.normalize("978-0-306-40615-7"))
    }

    @Test
    fun `校验位非法的 ISBN 返回 null`() {
        assertEquals(null, IsbnCheck.normalize("0306406153"))
    }

    @Test
    fun `位数不足的 ISBN 返回 null`() {
        assertEquals(null, IsbnCheck.normalize("12345"))
    }
}
