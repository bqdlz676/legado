package io.legado.app.help.allusion

/** 种子典故 · 史籍与诸子（史记 / 左传 / 战国策 / 韩非子 / 孟子 / 庄子）。 */
internal fun buildAllusionSeedRecords(): List<AllusionEntry> = buildList {
        // ---- 《史记》 ----
        add(
            AllusionEntry(
                id = "seed:pofuchenzhou",
                word = "破釜沉舟",
                phonetic = "pò fǔ chén zhōu",
                headline = "破釜沉舟",
                body = "项羽渡河救赵，砸破饭锅、凿沉船只，示士卒必死不退。",
                detail = "项羽引兵渡漳水救赵，沉船破釜、焚烧庐舍，只携三日粮，" +
                    "以示全军有进无退。遂大破秦军于巨鹿。\n" +
                    "《史记·项羽本纪》：「项羽乃悉引兵渡河，皆沉船，破釜甑，烧庐舍，" +
                    "持三日粮，以示士卒必死，无一还心。」",
                source = seedClassic("《史记·项羽本纪》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:simianchuge",
                word = "四面楚歌",
                phonetic = "sì miàn chǔ gē",
                headline = "四面楚歌",
                body = "垓下被围，夜闻汉军四面皆唱楚歌，项王疑楚地尽失。",
                detail = "项王军壁垓下，兵少食尽，夜闻汉营四面楚歌，大惊以为汉已尽得楚地，" +
                    "虞姬和歌，项王突围至乌江自刎。\n" +
                    "《史记·项羽本纪》：「项王军壁垓下，兵少食尽，汉军及诸侯兵围之数重。" +
                    "夜闻汉军四面皆楚歌，项王乃大惊曰：『汉皆已得楚乎？是何楚人之多也！』」",
                source = seedClassic("《史记·项羽本纪》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:hongmenyan",
                word = "鸿门宴",
                phonetic = "hóng mén yàn",
                headline = "鸿门宴",
                body = "项羽于鸿门设宴，范增席间欲除刘邦，刘邦借故脱身。",
                detail = "刘邦先入关中，项羽驻军鸿门。范增谋于宴上刺刘邦，项庄舞剑助兴，" +
                    "项伯拔剑相护；樊哙闯帐，刘邦借如厕脱身归营。\n" +
                    "《史记·项羽本纪》：「沛公旦日从百余骑来见项王……项王即日因留沛公与饮。」",
                source = seedClassic("《史记·项羽本纪》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:xiangzhuangwujiang",
                word = "项庄舞剑",
                phonetic = "xiàng zhuāng wǔ jiàn",
                headline = "项庄舞剑",
                body = "鸿门宴上项庄拔剑起舞，用意常在刺杀沛公。",
                detail = "范增席间召项庄以舞剑为名刺刘邦，项伯亦起舞，以身翼蔽沛公，" +
                    "项庄不得下手。后世喻言行别有所图。\n" +
                    "《史记·项羽本纪》：「项庄拔剑起舞，项伯亦拔剑起舞，常以身翼蔽沛公，" +
                    "庄不得击。」",
                source = seedClassic("《史记·项羽本纪》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:woxinchangdan",
                word = "卧薪尝胆",
                phonetic = "wò xīn cháng dǎn",
                headline = "卧薪尝胆",
                body = "越王勾践归国后苦身焦思，置胆于坐，饮食卧起皆尝胆，志在复仇。",
                detail = "勾践自吴返越，苦身焦思，悬胆于座，坐卧仰胆、饮食尝胆，" +
                    "终灭吴雪耻。按：《史记·越王勾践世家》仅载「尝胆」，" +
                    "「卧薪」之说为后世概括，此处如实标明。\n" +
                    "《史记·越王勾践世家》：「越王勾践反国，乃苦身焦思，置胆于坐，" +
                    "坐卧即仰胆，饮食亦尝胆也。」",
                source = seedClassic("《史记·越王勾践世家》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:wanbiguizhao",
                word = "完璧归赵",
                phonetic = "wán bì guī zhào",
                headline = "完璧归赵",
                body = "蔺相如奉和氏璧入秦，见秦王无意偿城，终持璧全归赵国。",
                detail = "秦昭王愿以十五城易赵和氏璧，蔺相如奉璧入秦，察秦王无偿城之意，" +
                    "持璧倚柱怒斥，后遣从者怀璧间道归赵，自己留秦应对。\n" +
                    "《史记·廉颇蔺相如列传》：「城入赵而璧留秦；城不入，臣请完璧归赵。」",
                source = seedClassic("《史记·廉颇蔺相如列传》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:fujingqingzui",
                word = "负荆请罪",
                phonetic = "fù jīng qǐng zuì",
                headline = "负荆请罪",
                body = "廉颇自知失礼，肉袒背负荆条，登门向蔺相如谢罪。",
                detail = "廉颇不服蔺相如位在己上，蔺以国事为先避让，廉颇闻之感悟，" +
                    "肉袒负荆至门谢罪，二人结为刎颈之交。\n" +
                    "《史记·廉颇蔺相如列传》：「廉颇闻之，肉袒负荆，因宾客至蔺相如门谢罪。」",
                source = seedClassic("《史记·廉颇蔺相如列传》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:zhishangtanbing",
                word = "纸上谈兵",
                phonetic = "zhǐ shàng tán bīng",
                headline = "纸上谈兵",
                body = "赵括空谈兵法不知应变，长平一战大败于秦。",
                detail = "赵括少时学兵法，言兵事天下莫能当，然无实战经验。长平代廉颇为将，" +
                    "被秦将白起击破，赵卒四十万坑死。按：四字为后世对赵括事的概括，" +
                    "《史记》原文未用「纸上」一词。\n" +
                    "《史记·廉颇蔺相如列传》：「赵括自少时学兵法，言兵事，以天下莫能当。」",
                source = seedClassic("《史记·廉颇蔺相如列传》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:maosuizijian",
                word = "毛遂自荐",
                phonetic = "máo suì zì jiàn",
                headline = "毛遂自荐",
                body = "平原君选食客赴楚求救，毛遂主动自荐随行，按剑逼楚定纵。",
                detail = "秦围邯郸，平原君欲选二十人赴楚，得十九人，毛遂自荐补缺。" +
                    "至楚，平原君与楚言纵日中不决，毛遂按剑上阶，陈说利害，" +
                    "楚王遂定合纵。\n" +
                    "《史记·平原君虞卿列传》：「门下有毛遂者，前，自赞于平原君曰：" +
                    "『遂闻君将合从于楚……』」",
                source = seedClassic("《史记·平原君虞卿列传》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:tuoyingerchu",
                word = "脱颖而出",
                phonetic = "tuō yǐng ér chū",
                headline = "脱颖而出",
                body = "毛遂自比处囊之锥，锥尖终将透囊而出。",
                detail = "平原君疑毛遂无能，毛遂对以锥处囊中，其颖立见；若早得处囊，" +
                    "整个锥子都会脱出，不止露尖。后喻人才显露头角。\n" +
                    "《史记·平原君虞卿列传》：「使遂蚤得处囊中，乃颖脱而出，" +
                    "非特其末见而已。」",
                source = seedClassic("《史记·平原君虞卿列传》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:weibiansanjue",
                word = "韦编三绝",
                phonetic = "wéi biān sān jué",
                headline = "韦编三绝",
                body = "孔子晚年读《易》，编联竹简的皮绳多次磨断。",
                detail = "孔子晚而喜《易》，反复研读，编竹简的韦绳断过三次，" +
                    "故曰韦编三绝。后喻读书勤奋。\n" +
                    "《史记·孔子世家》：「读《易》，韦编三绝。」",
                source = seedClassic("《史记·孔子世家》", "西汉·司马迁撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:tuqiongbixian",
                word = "图穷匕见",
                phonetic = "tú qióng bǐ xiàn",
                headline = "图穷匕见",
                body = "荆轲献督亢地图，图卷展到尽头，藏在图中的匕首现出。",
                detail = "荆轲携秦叛将樊於期首级与督亢地图入秦，图中卷藏徐夫人匕首。" +
                    "秦王发图，图尽而匕首见，荆轲逐秦王于殿上。事亦见《战国策·燕策三》。\n" +
                    "《史记·刺客列传》：「轲既取图奉之，发图，图穷而匕首见。」",
                source = seedClassic("《史记·刺客列传》", "西汉·司马迁撰"),
            ),
        )

        // ---- 《左传》 ----
        add(
            AllusionEntry(
                id = "seed:tuibisanshe",
                word = "退避三舍",
                phonetic = "tuì bì sān shè",
                headline = "退避三舍",
                body = "晋文公许诺晋楚若战于中原，先退九十里以报楚成王礼遇。",
                detail = "晋公子重耳流亡过楚，楚成王以礼相待，问何以报。对曰晋楚治兵" +
                    "遇于中原，当辟君三舍（三十里为一舍，三舍九十里）。后城濮之战，" +
                    "晋军果退三舍。\n" +
                    "《左传·僖公二十三年》：「子女玉帛则君有之……若以君之灵，得反晋国，" +
                    "晋楚治兵，遇于中原，其辟君三舍。」",
                source = seedClassic("《左传·僖公二十三年》", "春秋·左丘明传"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:chunwangchihan",
                word = "唇亡齿寒",
                phonetic = "chún wáng chǐ hán",
                headline = "唇亡齿寒",
                body = "宫之奇谏虞公：虢虞相依，如唇与齿，唇没了齿便受寒。",
                detail = "晋欲假道于虞伐虢，宫之奇谏曰虢为虞之外表，虢亡虞必从之，" +
                    "以辅车相依、唇亡齿寒为喻。虞公不听，终为晋所灭。\n" +
                    "《左传·僖公五年》：「谚所谓『辅车相依，唇亡齿寒』者，其虞虢之谓也。」",
                source = seedClassic("《左传·僖公五年》", "春秋·左丘明传"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:jiadaofaguo",
                word = "假道伐虢",
                phonetic = "jiǎ dào fá guó",
                headline = "假道伐虢",
                body = "晋国借道虞国攻打虢国，虢灭之后回师顺手灭虞。",
                detail = "晋荀息请以屈产之乘、垂棘之璧假道于虞伐虢。虢亡，晋师还驻于虞，" +
                    "遂袭灭虞，虞公与宫之奇皆被虏。\n" +
                    "《左传·僖公二年》：「晋荀息请以屈产之乘与垂棘之璧，假道于虞以伐虢。」",
                source = seedClassic("《左传·僖公二年》《僖公五年》", "春秋·左丘明传"),
            ),
        )

        // ---- 《战国策》 ----
        add(
            AllusionEntry(
                id = "seed:hujiahuwei",
                word = "狐假虎威",
                phonetic = "hú jiǎ hǔ wēi",
                headline = "狐假虎威",
                body = "虎得狐，狐托天帝之命长百兽，虎随狐行，百兽皆走，虎以为畏狐。",
                detail = "虎求百兽食之，得狐。狐曰天帝使我长百兽，子随我后观百兽之见我" +
                    "敢不走乎。虎以为然，与之行；兽皆走，虎不知兽畏己，以为畏狐。\n" +
                    "《战国策·楚策一》：「虎以为然，故遂与之行。兽见之皆走。" +
                    "虎不知兽畏己而走也，以为畏狐也。」",
                source = seedClassic("《战国策·楚策一》", "西汉·刘向辑"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:huashetianzu",
                word = "画蛇添足",
                phonetic = "huà shé tiān zú",
                headline = "画蛇添足",
                body = "先画成蛇的人偏要为蛇添脚，脚未成而酒被他人夺去。",
                detail = "楚祠者赐舍人卮酒，众人画地为蛇，先成者饮。一人蛇先成，" +
                    "左手持卮右手画蛇曰吾能为之足；足未成，一人蛇成，夺其卮。\n" +
                    "《战国策·齐策二》：「蛇固无足，子安能为之足？」",
                source = seedClassic("《战国策·齐策二》", "西汉·刘向辑"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:yangyangbulao",
                word = "亡羊补牢",
                phonetic = "wáng yáng bǔ láo",
                headline = "亡羊补牢",
                body = "丢了羊再修补羊圈，为时未晚。",
                detail = "庄辛谏楚襄王，曰见兔顾犬未为晚，亡羊补牢未为迟；" +
                    "喻出了及时补救尚不为晚。\n" +
                    "《战国策·楚策四》：「见兔而顾犬，未为晚也；亡羊而补牢，未为迟也。」",
                source = seedClassic("《战国策·楚策四》", "西汉·刘向辑"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:jiaotusanku",
                word = "狡兔三窟",
                phonetic = "jiǎo tù sān kū",
                headline = "狡兔三窟",
                body = "冯谖谓孟尝君：狡兔有三窟仅得免死，今君只有一窟，未可高枕。",
                detail = "冯谖为孟尝君焚券市义，又经营梁王聘问，使薛地立庙，" +
                    "为孟尝君凿就三窟，孟尝君赖以安枕。\n" +
                    "《战国策·齐策四》：「狡兔有三窟，仅得免其死耳；今君有一窟，" +
                    "未得高枕而卧也。」",
                source = seedClassic("《战国策·齐策四》", "西汉·刘向辑"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:yubangxiangzheng",
                word = "鹬蚌相争",
                phonetic = "yù bàng xiāng zhēng",
                headline = "鹬蚌相争",
                body = "鹬啄蚌肉，蚌合箝鹬喙，互不相让，渔翁一并擒获。",
                detail = "苏代说赵惠王勿伐燕，喻蚌方出曝，鹬啄其肉，蚌合而箝其喙，" +
                    "两者不肯相舍，渔者得而并禽之。\n" +
                    "《战国策·燕策二》：「两者不肯相舍，渔者得而并禽之。」",
                source = seedClassic("《战国策·燕策二》", "西汉·刘向辑"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:xuanliangcigu",
                word = "悬梁刺股",
                phonetic = "xuán liáng cì gǔ",
                headline = "悬梁刺股",
                body = "孙敬悬发于梁防瞌睡，苏秦引锥刺股提神，皆苦读自励。",
                detail = "两事合成一联苦读典故：刺股出《战国策·秦策一》，苏秦读书欲睡，" +
                    "引锥自刺其股；悬梁出《太平御览》引《汉书》，孙敬好学，晨夕不休，" +
                    "瞌睡时以绳系头悬屋梁。\n" +
                    "《战国策·秦策一》：「读书欲睡，引锥自刺其股，血流至足。」",
                source = AllusionSource.join(
                    AllusionSource.classic("《战国策·秦策一》", "西汉·刘向辑"),
                    AllusionSource.classic("《太平御览》引《汉书》孙敬事", "宋·李昉等辑，公版类书"),
                    AllusionSource.LOCAL_GLOSS,
                ),
            ),
        )

        // ---- 《韩非子》 ----
        add(
            AllusionEntry(
                id = "seed:laomashitu",
                word = "老马识途",
                phonetic = "lǎo mǎ shí tú",
                headline = "老马识途",
                body = "管仲伐孤竹迷道，放老马随行，循其归路得脱。",
                detail = "管仲、隰朋从桓公伐孤竹，春往冬返，迷惑失道。管仲曰老马之智可用，" +
                    "乃放老马而随之，遂得道。\n" +
                    "《韩非子·说林上》：「老马之智可用也。」",
                source = seedClassic("《韩非子·说林上》", "战国·韩非撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:lanyuchongshu",
                word = "滥竽充数",
                phonetic = "làn yú chōng shù",
                headline = "滥竽充数",
                body = "南郭处士混在三百人吹竽队里充数，湣王好独奏，只得逃走。",
                detail = "齐宣王使人吹竽必三百人，南郭处士请为王吹竽，廪食数百人。" +
                    "宣王死，湣王立，好一一听之，处士逃。\n" +
                    "《韩非子·内储说上》：「南郭处士请为王吹竽，宣王说之，廪食以数百人。" +
                    "宣王死，湣王立，好一一听之，处士逃。」",
                source = seedClassic("《韩非子·内储说上》", "战国·韩非撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:shouzhudaitu",
                word = "守株待兔",
                phonetic = "shǒu zhū dài tù",
                headline = "守株待兔",
                body = "耕者见兔触树桩而死，放下农具守着树桩，冀望再得兔。",
                detail = "宋人有耕者，田中有株，兔走触株折颈而死，因释其耒而守株，" +
                    "冀复得兔，身为宋国笑。韩非以此讽守旧不知变通。\n" +
                    "《韩非子·五蠹》：「兔走触株，折颈而死。因释其耒而守株，冀复得兔。」",
                source = seedClassic("《韩非子·五蠹》", "战国·韩非撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:zixiangmaodun",
                word = "自相矛盾",
                phonetic = "zì xiāng máo dùn",
                headline = "自相矛盾",
                body = "楚人夸盾坚不可陷，又夸矛利无不陷，被人问以矛陷盾而不能应。",
                detail = "楚人鬻盾与矛，誉盾曰物莫能陷，誉矛曰于物无不陷。或曰以子之矛" +
                    "陷子之盾何如，其人弗能应。\n" +
                    "《韩非子·难一》：「吾盾之坚，物莫能陷也……吾矛之利，于物无不陷也。」",
                source = seedClassic("《韩非子·难一》", "战国·韩非撰"),
            ),
        )

        // ---- 《孟子》 ----
        add(
            AllusionEntry(
                id = "seed:yamiaozhuzhang",
                word = "揠苗助长",
                phonetic = "yà miáo zhù zhǎng",
                headline = "揠苗助长",
                body = "宋人嫌苗长得慢，把苗一棵棵拔高，苗随即枯萎。",
                detail = "宋人闵其苗之不长而揠之，芒芒然归，谓其子今日病矣，予助苗长矣；" +
                    "其子趋往视之，苗则槁矣。孟子以此喻养气助长之害。\n" +
                    "《孟子·公孙丑上》：「宋人有闵其苗之不长而揠之者……苗则槁矣。」",
                source = seedClassic("《孟子·公孙丑上》", "战国·孟轲撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:yuanmuqiuyu",
                word = "缘木求鱼",
                phonetic = "yuán mù qiú yú",
                headline = "缘木求鱼",
                body = "孟子讥齐宣王以武力求霸，犹爬上树去找鱼。",
                detail = "齐宣王欲辟土地朝秦楚，孟子对以若所为求若所欲，犹缘木而求鱼也，" +
                    "且缘木求鱼虽不得鱼无后灾，以武力求霸则后灾必至。\n" +
                    "《孟子·梁惠王上》：「以若所为，求若所欲，犹缘木而求鱼也。」",
                source = seedClassic("《孟子·梁惠王上》", "战国·孟轲撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:beishuichexin",
                word = "杯水车薪",
                phonetic = "bēi shuǐ chē xīn",
                headline = "杯水车薪",
                body = "一杯水救不起一车柴草的火，喻力量太小无济于事。",
                detail = "孟子论仁，谓今之为仁者，犹以一杯水救一车薪之火，火不灭，" +
                    "则谓之水不胜火，此又与于不仁之甚者也。\n" +
                    "《孟子·告子上》：「今之为仁者，犹以一杯水救一车薪之火也。」",
                source = seedClassic("《孟子·告子上》", "战国·孟轲撰"),
            ),
        )

        // ---- 《庄子》 ----
        add(
            AllusionEntry(
                id = "seed:handanxuebu",
                word = "邯郸学步",
                phonetic = "hán dān xué bù",
                headline = "邯郸学步",
                body = "寿陵少年去邯郸学走路，没学成步法，反倒忘了自己原来怎么走。",
                detail = "庄子以寿陵余子学行于邯郸为喻：未得赵国步态之能，又失其故行，" +
                    "直匍匐而归。喻模仿不成反失本有。\n" +
                    "《庄子·秋水》：「未得国能，又失其故行矣，直匍匐而归耳。」",
                source = seedClassic("《庄子·秋水》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:jingdizhiwa",
                word = "井底之蛙",
                phonetic = "jǐng dǐ zhī wā",
                headline = "井底之蛙",
                body = "井底之蛙被居所拘限，无法同它谈论大海。",
                detail = "井蛙拘于虚（所居之井），夏虫笃于时，曲士束于教；" +
                    "庄子以此喻见识受环境局限。\n" +
                    "《庄子·秋水》：「井蛙不可以语于海者，拘于虚也。」",
                source = seedClassic("《庄子·秋水》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:paodingjieniu",
                word = "庖丁解牛",
                phonetic = "páo dīng jiě niú",
                headline = "庖丁解牛",
                body = "庖丁宰牛凭筋骨肌理下刀，游刃有余，技艺进于道。",
                detail = "庖丁为文惠君解牛，手之所触肩之所倚，砉然向然；其刀十九年解数千牛，" +
                    "若新发于硎。所好者道，进乎技矣。文惠君由此得养生之理。\n" +
                    "《庄子·养生主》：「臣之所好者道也，进乎技矣。」",
                source = seedClassic("《庄子·养生主》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:tangbidangche",
                word = "螳臂当车",
                phonetic = "táng bì dāng chē",
                headline = "螳臂当车",
                body = "螳螂举起臂膀去挡车轮，不知自己力不能胜。",
                detail = "齐庄公出猎，一螳螂举足将搏其轮，问此何虫，御曰螳蜋；" +
                    "其为虫知进而不知却，不量力而轻敌。庄子亦用以喻不胜任。\n" +
                    "《庄子·人间世》：「汝不知夫螳螂乎，怒其臂以当车辙，" +
                    "不知其不胜任也。」",
                source = seedClassic("《庄子·人间世》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:dongshipinpin",
                word = "东施效颦",
                phonetic = "dōng shī xiào pín",
                headline = "东施效颦",
                body = "丑人模仿西施捧心皱眉，乡里见了纷纷避走。",
                detail = "西施病心而颦其里，里之丑人见而美之，归亦捧心而颦其里；" +
                    "富人见之坚闭门，贫人见之挈妻子而去。庄子以此喻不明所以而盲从模仿。\n" +
                    "《庄子·天运》：「其里之丑人见而美之，归亦捧心而颦其里。」",
                source = seedClassic("《庄子·天运》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:wangyangxingsan",
                word = "望洋兴叹",
                phonetic = "wàng yáng xīng tàn",
                headline = "望洋兴叹",
                body = "河伯见北海之广阔，才旋其面目，望洋向海神而叹。",
                detail = "秋水时至，百川灌河，河伯欣然自喜；顺流东行，见北海不见水端，" +
                    "始旋其面目，望洋向若而叹，自笑于大方之家。\n" +
                    "《庄子·秋水》：「于是焉河伯始旋其面目，望洋向若而叹。」",
                source = seedClassic("《庄子·秋水》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:pengchengwanli",
                word = "鹏程万里",
                phonetic = "péng chéng wàn lǐ",
                headline = "鹏程万里",
                body = "大鹏徙往南冥，击水三千里，乘风直上九万里。",
                detail = "北冥有鱼化为鹏，其翼若垂天之云；鹏之徙于南冥，水击三千里，" +
                    "抟扶摇而上者九万里。后喻前程远大。\n" +
                    "《庄子·逍遥游》：「鹏之徙于南冥也，水击三千里，抟扶摇而上者九万里。」",
                source = seedClassic("《庄子·逍遥游》", "战国·庄周撰"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:zhaosanmusi",
                word = "朝三暮四",
                phonetic = "zhāo sān mù sì",
                headline = "朝三暮四",
                body = "狙公喂橡子，朝三暮四众狙皆怒，朝四暮三众狙皆悦。",
                detail = "宋有狙公赋芧，曰朝三而暮四，众狙皆怒；曰然则朝四而暮三，" +
                    "众狙皆悦。名实未亏而喜怒为用，庄子以此喻机巧与人心。\n" +
                    "《庄子·齐物论》：「朝三而暮四……然则朝四而暮三。」",
                source = seedClassic("《庄子·齐物论》", "战国·庄周撰"),
            ),
        )
}
