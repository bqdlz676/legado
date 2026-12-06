package io.legado.app.help.allusion

/** 种子典故 · 史传与笔记（后汉书 / 三国志 / 晋书 / 世说新语）。 */
internal fun buildAllusionSeedHistory(): List<AllusionEntry> = buildList {
        // ---- 《后汉书》 ----
        add(
            AllusionEntry(
                id = "seed:toubicongrong",
                word = "投笔从戎",
                phonetic = "tóu bǐ cóng róng",
                headline = "投笔从戎",
                body = "班超家贫佣书供养，叹大丈夫当立功异域，弃笔从军。",
                detail = "班超为人有大志，常为官佣书以供养。久劳苦，尝辍业投笔叹曰：" +
                    "大丈夫无他志略，犹当效傅介子、张骞立功异域，以取封侯，" +
                    "安能久事笔砚间乎。后出使西域三十一年。\n" +
                    "《后汉书·班超传》：「大丈夫无他志略，犹当效傅介子、张骞立功异域……" +
                    "安能久事笔砚间乎？」",
                source = seedClassic("《后汉书·班超传》", "南朝宋·范晔撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:mageguoshi",
                word = "马革裹尸",
                phonetic = "mǎ gé guǒ shī",
                headline = "马革裹尸",
                body = "马援谓男儿当战死边疆，以马皮裹尸还葬。",
                detail = "马援征交趾还，谓宾客：男儿要当死于边野，以马革裹尸还葬耳，" +
                    "何能卧床上在儿女手中邪。后年逾六旬仍请征匈奴、乌桓。\n" +
                    "《后汉书·马援传》：「男儿要当死于边野，以马革裹尸还葬耳。」",
                source = seedClassic("《后汉书·马援传》", "南朝宋·范晔撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:laodangyizhuang",
                word = "老当益壮",
                phonetic = "lǎo dāng yì zhuàng",
                headline = "老当益壮",
                body = "处境越穷越要坚定，年纪越老越要壮心不衰。",
                detail = "马援尝谓：丈夫为志，穷当益坚，老当益壮。\n" +
                    "《后汉书·马援传》：「丈夫为志，穷当益坚，老当益壮。」",
                source = seedClassic("《后汉书·马援传》", "南朝宋·范晔撰"),
            ),
        )

        // ---- 《三国志》 ----
        add(
            AllusionEntry(
                id = "seed:sangumaolu",
                word = "三顾茅庐",
                phonetic = "sān gù máo lú",
                headline = "三顾茅庐",
                body = "刘备三次亲赴草庐拜访诸葛亮，礼聘其出山。",
                detail = "诸葛亮《出师表》自述：先帝不以臣卑鄙，猥自枉屈，三顾臣于草庐之中，" +
                    "咨臣以当世之事。事见《三国志·蜀书·诸葛亮传》。\n" +
                    "《三国志·蜀书·诸葛亮传》：「先帝不以臣卑鄙，猥自枉屈，" +
                    "三顾臣于草庐之中。」",
                source = seedClassic("《三国志·蜀书·诸葛亮传》", "西晋·陈寿撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:lebushishu",
                word = "乐不思蜀",
                phonetic = "lè bù sī shǔ",
                headline = "乐不思蜀",
                body = "刘禅在司马昭座中观蜀技，曰此间乐，不思蜀。",
                detail = "蜀汉亡，后主刘禅举家迁洛阳。司马文王与禅宴，为之作故蜀技，" +
                    "旁人皆为之感怆，禅喜笑自若，曰此间乐，不思蜀。事见裴松之注" +
                    "引《汉晋春秋》。\n" +
                    "《三国志·蜀书·后主传》裴松之注引《汉晋春秋》：「此间乐，不思蜀。」",
                source = AllusionSource.annotatedClassic(
                    "《三国志·蜀书·后主传》",
                    "裴松之注引《汉晋春秋》",
                ),
            ),
        )

        // ---- 《晋书》 ----
        add(
            AllusionEntry(
                id = "seed:wenjiqiwu",
                word = "闻鸡起舞",
                phonetic = "wén jī qǐ wǔ",
                headline = "闻鸡起舞",
                body = "祖逖中夜闻荒鸡鸣，蹴醒刘琨，起身舞剑练功。",
                detail = "祖逖与刘琨俱为司州主簿，情好绸缪，共被同寝。中夜闻荒鸡鸣，" +
                    "蹴琨觉曰此非恶声也，因起舞。后祖逖统兵北伐，收复黄河以南。\n" +
                    "《晋书·祖逖传》：「中夜闻荒鸡鸣，蹴琨觉曰：『此非恶声也。』因起舞。」",
                source = seedClassic("《晋书·祖逖传》", "唐·房玄龄等撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:dongshanzaiqi",
                word = "东山再起",
                phonetic = "dōng shān zài qǐ",
                headline = "东山再起",
                body = "谢安隐居东山多年，晚年复出就任，官至太傅，挽东晋局势。",
                detail = "谢安少有重名，累违朝旨，高卧东山，年四十余始出仕；" +
                    "苻坚南侵，安任征讨大都督，指挥淝水之战获胜。后喻隐退后再度出任。\n" +
                    "《晋书·谢安传》载安隐居东山，晚乃受桓温司马，累迁太保。",
                source = seedClassic("《晋书·谢安传》", "唐·房玄龄等撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:luoyangzhigui",
                word = "洛阳纸贵",
                phonetic = "luò yáng zhǐ guì",
                headline = "洛阳纸贵",
                body = "左思《三都赋》写成，豪贵竞相传抄，洛阳纸价上涨。",
                detail = "左思作《三都赋》，构思十年，赋成，皇甫谧为之作序，张载、刘逵为注，" +
                    "于是豪贵之家竞相传写，洛阳为之纸贵。\n" +
                    "《晋书·左思传》：「于是豪贵之家竞相传写，洛阳为之纸贵。」",
                source = seedClassic("《晋书·左思传》", "唐·房玄龄等撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:nangyingyingxue",
                word = "囊萤映雪",
                phonetic = "náng yíng yìng xuě",
                headline = "囊萤映雪",
                body = "车胤囊盛萤火照书，孙康借雪光读书，家贫而苦读不辍。",
                detail = "两事合成一联：囊萤出《晋书·车胤传》，胤家贫不常得油，" +
                    "夏月则练囊盛数十萤火以照书；映雪出《艺文类聚》引《孙氏世录》，" +
                    "孙康家贫，常映雪读书。\n" +
                    "《晋书·车胤传》：「夏月则练囊盛数十萤火以照书，以夜继日焉。」",
                source = AllusionSource.join(
                    AllusionSource.classic("《晋书·车胤传》", "唐·房玄龄等撰"),
                    AllusionSource.classic("《艺文类聚》引《孙氏世录》孙康事", "唐·欧阳询等辑，公版类书"),
                    AllusionSource.LOCAL_GLOSS,
                ),
            ),
        )

        // ---- 《世说新语》 ----
        add(
            AllusionEntry(
                id = "seed:wangmeizhike",
                word = "望梅止渴",
                phonetic = "wàng méi zhǐ kě",
                headline = "望梅止渴",
                body = "曹操行军缺水，诈称前有梅林，士卒想到酸梅，口中生津解渴。",
                detail = "魏武行役失汲道，军皆渴，乃令曰前有大梅林，饶子，甘酸可以解渴。" +
                    "士卒闻之，口皆出水，乘此得及前源。\n" +
                    "《世说新语·假谲》：「前有大梅林，饶子，甘酸可以解渴。」",
                source = seedClassic("《世说新语·假谲》", "南朝宋·刘义庆撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:qibuchenshi",
                word = "七步成诗",
                phonetic = "qī bù chéng shī",
                headline = "七步成诗",
                body = "曹丕限曹植七步内作诗，不成行大法，植应声成诗。",
                detail = "文帝尝令东阿王七步中作诗，不成者行大法；应声便为诗，" +
                    "即「煮豆持作羹，漉豉以为汁」一篇，帝深有惭色。\n" +
                    "《世说新语·文学》：「文帝尝令东阿王七步中作诗，不成者行大法。" +
                    "应声便为诗。」",
                source = seedClassic("《世说新语·文学》", "南朝宋·刘义庆撰"),
            ),
        )
}
