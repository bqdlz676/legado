package io.legado.app.help.allusion

/** 种子典故 · 杂家与说理（吕氏春秋 / 列子 / 山海经 / 淮南子 / 论语 / 诗经）。 */
internal fun buildAllusionSeedPhilosophy(): List<AllusionEntry> = buildList {
        // ---- 《吕氏春秋》 ----
        add(
            AllusionEntry(
                id = "seed:kezhouqiujian",
                word = "刻舟求剑",
                phonetic = "kè zhōu qiú jiàn",
                headline = "刻舟求剑",
                body = "楚人剑坠江中，在船舷刻下记号，等船停了再从记号处下水找剑。",
                detail = "楚人涉江，剑自舟中坠水，遽契其舟，曰是吾剑之所从坠。舟止，" +
                    "从其所契者入水求之。舟已行而剑不行，求剑若此不亦惑乎。\n" +
                    "《吕氏春秋·察今》：「遽契其舟，曰：『是吾剑之所从坠。』」",
                source = seedClassic("《吕氏春秋·察今》", "战国·吕不韦门客撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:yanerdaoling",
                word = "掩耳盗铃",
                phonetic = "yǎn ěr dào líng",
                headline = "掩耳盗铃",
                body = "盗钟之人怕人听见，捂住自己耳朵，以为别人也听不到。",
                detail = "《吕氏春秋·自知》原文为盗钟：范氏之亡，百姓有得钟者，欲负而走，" +
                    "钟大不可负，以椎毁之，钟况然有音；恐人闻之夺己，遽掩其耳。" +
                    "后世演为「掩耳盗铃」。\n" +
                    "《吕氏春秋·自知》：「恐人闻之而夺己也，遽掩其耳。」",
                source = seedClassic("《吕氏春秋·自知》", "战国·吕不韦门客撰"),
            ),
        )

        // ---- 《列子》 ----
        add(
            AllusionEntry(
                id = "seed:qirenyoutian",
                word = "杞人忧天",
                phonetic = "qǐ rén yōu tiān",
                headline = "杞人忧天",
                body = "杞国有个人担忧天会塌下来，废寝忘食。",
                detail = "杞国有人忧天地崩坠，身亡所寄，废寝食者；又有忧彼之所忧者，" +
                    "往晓之。列子以此喻不必要的忧虑。\n" +
                    "《列子·天瑞》：「杞国有人忧天地崩坠，身亡所寄，废寝食者。」",
                source = seedClassic("《列子·天瑞》", "旧题战国·列御寇撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:yugongyishan",
                word = "愚公移山",
                phonetic = "yú gōng yí shān",
                headline = "愚公移山",
                body = "北山愚公率子孙凿移太行、王屋二山，至诚感动天帝，命神移山。",
                detail = "北山愚公年且九十，惩山北之塞、出入之迂，率子孙荷担叩石垦壤，" +
                    "寒暑易节始一反焉。河曲智叟笑其不智，愚公长息以子子孙孙无穷匮" +
                    "对之。天帝感其诚，命夸蛾氏二子负二山。\n" +
                    "《列子·汤问》：「北山愚公者，年且九十……惩山北之塞，出入之迂也。」",
                source = seedClassic("《列子·汤问》", "旧题战国·列御寇撰"),
            ),
        )

        // ---- 《山海经》 ----
        add(
            AllusionEntry(
                id = "seed:jingweitianhai",
                word = "精卫填海",
                phonetic = "jīng wèi tián hǎi",
                headline = "精卫填海",
                body = "炎帝少女女娃溺于东海，化为精卫，衔西山木石以堙东海。",
                detail = "发鸠之山有鸟焉，状如乌，文首白喙赤足，名曰精卫，" +
                    "其鸣自詨。是炎帝之少女名曰女娃，女娃游于东海溺而不返，" +
                    "故为精卫，常衔西山之木石以堙于东海。\n" +
                    "《山海经·北山经》：「常衔西山之木石，以堙于东海。」",
                source = seedClassic("《山海经·北山经》", "先秦传世古籍，公版"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:kuafuzhuri",
                word = "夸父逐日",
                phonetic = "kuā fù zhú rì",
                headline = "夸父逐日",
                body = "夸父与太阳赛跑，渴死于道，所弃杖化为邓林。",
                detail = "夸父与日逐走，入日；渴欲得饮，饮于河渭，河渭不足，北饮大泽，" +
                    "未至，道渴而死。弃其杖，化为邓林。\n" +
                    "《山海经·海外北经》：「夸父与日逐走，入日；渴，欲得饮。」",
                source = seedClassic("《山海经·海外北经》", "先秦传世古籍，公版"),
            ),
        )

        // ---- 《淮南子》 ----
        add(
            AllusionEntry(
                id = "seed:nvwabutian",
                word = "女娲补天",
                phonetic = "nǚ wā bǔ tiān",
                headline = "女娲补天",
                body = "天倾地裂之后，女娲炼五色石补苍天，断鳌足以立四极。",
                detail = "往古之时，四极废，九州裂，火炎而不灭，水浩洋而不息；" +
                    "于是女娲炼五色石以补苍天，断鳌足以立四极，杀黑龙以济冀州，" +
                    "积芦灰以止淫水。\n" +
                    "《淮南子·览冥训》：「于是女娲炼五色石以补苍天。」",
                source = seedClassic("《淮南子·览冥训》", "西汉·刘安门客撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:houyisheri",
                word = "后羿射日",
                phonetic = "hòu yì shè rì",
                headline = "后羿射日",
                body = "尧时十日并出，羿仰射十日，中其九日，留其一日。",
                detail = "《淮南子·本经训》载尧之时十日并出，焦禾稼杀草木，民无所食；" +
                    "尧乃使羿上射十日，中其九日，日中九乌皆死，堕其羽翼。" +
                    "「后羿」为后世对羿的通称，本传原文作「羿」。\n" +
                    "《淮南子·本经训》：「羿仰射十日，中其九日。」",
                source = seedClassic("《淮南子·本经训》", "西汉·刘安门客撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:saiwengshima",
                word = "塞翁失马",
                phonetic = "sài wēng shī mǎ",
                headline = "塞翁失马",
                body = "塞上老翁马亡入胡，后引胡骏马归；祸福相依，转相伏倚。",
                detail = "近塞上之人有善术者，马无故亡而入胡，人皆吊之；其父曰此何遽" +
                    "不为福乎。居数月，其马将胡骏马而归。后其子堕马折髀，" +
                    "又转为福。喻祸福相倚。\n" +
                    "《淮南子·人间训》：「近塞上之人，有善术者，马无故亡而入胡。」",
                source = seedClassic("《淮南子·人间训》", "西汉·刘安门客撰"),
            ),
        )

        // ---- 《论语》 ----
        add(
            AllusionEntry(
                id = "seed:juyifansan",
                word = "举一反三",
                phonetic = "jǔ yī fǎn sān",
                headline = "举一反三",
                body = "教人举出一角，不能推知其余三角，孔子便不再重复教他。",
                detail = "孔子教学之法：不愤不启，不悱不发；举一隅不以三隅反，则不复也。" +
                    "后喻触类旁通。\n" +
                    "《论语·述而》：「举一隅不以三隅反，则不复也。」",
                source = seedClassic("《论语·述而》", "春秋·孔子弟子辑录"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:wenguzhixin",
                word = "温故知新",
                phonetic = "wēn gù zhī xīn",
                headline = "温故知新",
                body = "温习旧学而能悟出新理，就可以为人师了。",
                detail = "孔子论为学：温故而知新，可以为师矣。旧籍重读中自有新得，" +
                    "是为师的条件之一。\n" +
                    "《论语·为政》：「温故而知新，可以为师矣。」",
                source = seedClassic("《论语·为政》", "春秋·孔子弟子辑录"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:jianxiansiqi",
                word = "见贤思齐",
                phonetic = "jiàn xián sī qí",
                headline = "见贤思齐",
                body = "见到贤人想着向他看齐，见到不贤的人便反省自身有无同类毛病。",
                detail = "孔子曰：见贤思齐焉，见不贤而内自省也。\n" +
                    "《论语·里仁》：「见贤思齐焉，见不贤而内自省也。」",
                source = seedClassic("《论语·里仁》", "春秋·孔子弟子辑录"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:renzhongdaoyuan",
                word = "任重道远",
                phonetic = "rèn zhòng dào yuǎn",
                headline = "任重道远",
                body = "士人担当沉重、路途遥远，非弘毅不能胜任。",
                detail = "曾子曰：士不可以不弘毅，任重而道远。仁以为己任，不亦重乎；" +
                    "死而后已，不亦远乎。\n" +
                    "《论语·泰伯》：「士不可以不弘毅，任重而道远。」",
                source = seedClassic("《论语·泰伯》", "春秋·孔子弟子辑录"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:shizherusi",
                word = "逝者如斯",
                phonetic = "shì zhě rú sī",
                headline = "逝者如斯",
                body = "孔子在川上感叹：时光就像这流水，日夜不停。",
                detail = "子在川上曰：逝者如斯夫，不舍昼夜。以川流喻光阴与世事一去不返。\n" +
                    "《论语·子罕》：「子在川上曰：『逝者如斯夫，不舍昼夜。』」",
                source = seedClassic("《论语·子罕》", "春秋·孔子弟子辑录"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:huoqixiaoqiang",
                word = "祸起萧墙",
                phonetic = "huò qǐ xiāo qiáng",
                headline = "祸起萧墙",
                body = "季孙的忧患不在颛臾，而在宫室大门之内。",
                detail = "季氏将伐颛臾，孔子责冉有、子路：吾恐季孙之忧，不在颛臾，" +
                    "而在萧墙之内也。萧墙为国君宫门内照壁，代指内部。\n" +
                    "《论语·季氏》：「吾恐季孙之忧，不在颛臾，而在萧墙之内也。」",
                source = seedClassic("《论语·季氏》", "春秋·孔子弟子辑录"),
            ),
        )

        // ---- 《诗经》 ----
        add(
            AllusionEntry(
                id = "seed:tianzuozhihe",
                word = "天作之合",
                phonetic = "tiān zuò zhī hé",
                headline = "天作之合",
                body = "文王与太姒的婚配，像是上天撮合的姻缘。",
                detail = "《大雅·大明》咏文王嫁娶：文王初载，天作之合；在洽之阳，在渭之涘。" +
                    "后多称婚姻美满为天作之合。\n" +
                    "《诗经·大雅·大明》：「文王初载，天作之合。」",
                source = seedClassic("《诗经·大雅·大明》", "西周至春秋诗歌"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:xiaoxinyiyi",
                word = "小心翼翼",
                phonetic = "xiǎo xīn yì yì",
                headline = "小心翼翼",
                body = "恭敬谨慎，不敢有一点疏忽。",
                detail = "《大雅·烝民》颂仲山甫之德：令仪令色，小心翼翼，昭事上帝。\n" +
                    "《诗经·大雅·烝民》：「小心翼翼，昭事上帝。」",
                source = seedClassic("《诗经·大雅·烝民》", "西周至春秋诗歌"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:tashanzhishi",
                word = "他山之石",
                phonetic = "tā shān zhī shí",
                headline = "他山之石",
                body = "别的山上的石头，可以用来琢磨本山的玉；喻外力可助己改进。",
                detail = "《小雅·鹤鸣》：鹤鸣于九皋，声闻于天；他山之石，可以攻玉。\n" +
                    "《诗经·小雅·鹤鸣》：「他山之石，可以攻玉。」",
                source = seedClassic("《诗经·小雅·鹤鸣》", "西周至春秋诗歌"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:gaoshanyangzhi",
                word = "高山仰止",
                phonetic = "gāo shān yǎng zhǐ",
                headline = "高山仰止",
                body = "德行高远如高山，令人仰望；如大道，可循行。",
                detail = "《小雅·车舝》：高山仰止，景行行止。后用以称颂人品德崇高，" +
                    "如司马迁《史记·孔子世家》引以赞孔子。\n" +
                    "《诗经·小雅·车舝》：「高山仰止，景行行止。」",
                source = seedClassic("《诗经·小雅·车舝》", "西周至春秋诗歌"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:rulvobing",
                word = "如履薄冰",
                phonetic = "rú lǚ bó bīng",
                headline = "如履薄冰",
                body = "戒慎恐惧，像走在薄冰之上。",
                detail = "《小雅·小旻》：战战兢兢，如临深渊，如履薄冰。\n" +
                    "《诗经·小雅·小旻》：「战战兢兢，如临深渊，如履薄冰。」",
                source = seedClassic("《诗经·小雅·小旻》", "西周至春秋诗歌"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:xinshidandan",
                word = "信誓旦旦",
                phonetic = "xìn shì dàn dàn",
                headline = "信誓旦旦",
                body = "誓言说得诚恳明白，转眼却违背。",
                detail = "《卫风·氓》写弃妇追忆：总角之宴，言笑晏晏，信誓旦旦，不思其反。\n" +
                    "《诗经·卫风·氓》：「信誓旦旦，不思其反。」",
                source = seedClassic("《诗经·卫风·氓》", "西周至春秋诗歌"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:suxingyemei",
                word = "夙兴夜寐",
                phonetic = "sù xīng yè mèi",
                headline = "夙兴夜寐",
                body = "早起晚睡，形容勤劳不懈。",
                detail = "《卫风·氓》：三岁为妇，靡室劳矣；夙兴夜寐，靡有朝矣。\n" +
                    "《诗经·卫风·氓》：「夙兴夜寐，靡有朝矣。」",
                source = seedClassic("《诗经·卫风·氓》", "西周至春秋诗歌"),
            ),
        )
}
