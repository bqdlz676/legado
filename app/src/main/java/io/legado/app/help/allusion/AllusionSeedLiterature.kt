package io.legado.app.help.allusion

/** 种子典故 · 公版诗文与列女传。 */
internal fun buildAllusionSeedLiterature(): List<AllusionEntry> = buildList {
        // ---- 公版笔记 / 书画著作 ----
        add(
            AllusionEntry(
                id = "seed:zaobitouguang",
                word = "凿壁偷光",
                phonetic = "záo bì tōu guāng",
                headline = "凿壁偷光",
                body = "匡衡家贫无烛，凿穿墙壁借邻舍灯火映书而读。",
                detail = "匡衡勤学而无烛，邻舍有烛而不逮，衡乃穿壁引其光，" +
                    "以书映光而读之。后以喻家贫苦读。\n" +
                    "《西京杂记》卷二：「衡乃穿壁引其光，以书映光而读之。」",
                source = seedClassic("《西京杂记》卷二", "旧题汉·刘歆撰，公版"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:rumusanfen",
                word = "入木三分",
                phonetic = "rù mù sān fēn",
                headline = "入木三分",
                body = "王羲之书祝版，工人削版，笔迹渗入木板三分深。",
                detail = "唐张怀瓘《书断》载：晋帝时祭北郊，更祝版，工人削之，" +
                    "笔入木三分。后喻书法笔力遒劲，亦喻议论深刻。\n" +
                    "唐·张怀瓘《书断》：「工人削之，笔入木三分。」",
                source = seedClassic("唐·张怀瓘《书断》", "唐·张怀瓘撰，公版书画著作"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:hualongdianjing",
                word = "画龙点睛",
                phonetic = "huà lóng diǎn jīng",
                headline = "画龙点睛",
                body = "张僧繇画龙不点睛，点之则雷电破壁，一龙乘云上天。",
                detail = "张僧繇于金陵安乐寺画四龙于壁，不点睛，每曰点之即飞去。" +
                    "人以为诞，固请点之；须臾雷电破壁，一龙乘云上天，" +
                    "不点睛者皆在。\n" +
                    "唐·张彦远《历代名画记》：「须臾雷电破壁，一龙乘云上天。」",
                source = seedClassic("唐·张彦远《历代名画记》", "唐·张彦远撰，公版书画著作"),
            ),
        )

        // ---- 公版诗文名句 ----
        add(
            AllusionEntry(
                id = "seed:qingmeizhuma",
                word = "青梅竹马",
                phonetic = "qīng méi zhú mǎ",
                headline = "青梅竹马",
                body = "李白写小儿女幼时亲昵：郎骑竹马来，绕床弄青梅。",
                detail = "《长干行》追忆少女与邻儿幼小时情状：郎骑竹马来，绕床弄青梅；" +
                    "同居长干里，两小无嫌猜。\n" +
                    "唐·李白《长干行》：「郎骑竹马来，绕床弄青梅。」",
                source = seedPoem("唐·李白", "长干行"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:cuncaochunhui",
                word = "寸草春晖",
                phonetic = "cùn cǎo chūn huī",
                headline = "寸草春晖",
                body = "子女如寸草，母爱如春日光辉，寸草之心难报三春之晖。",
                detail = "孟郊《游子吟》写母子：慈母手中线，游子身上衣；" +
                    "谁言寸草心，报得三春晖。\n" +
                    "唐·孟郊《游子吟》：「谁言寸草心，报得三春晖。」",
                source = seedPoem("唐·孟郊", "游子吟"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:chunfengdeyi",
                word = "春风得意",
                phonetic = "chūn fēng dé yì",
                headline = "春风得意",
                body = "孟郊登科后快意驰骋：春风得意马蹄疾，一日看尽长安花。",
                detail = "孟郊年逾五十始登进士第，作《登科后》：昔日龌龊不足夸，" +
                    "今朝放荡思无涯；春风得意马蹄疾，一日看尽长安花。\n" +
                    "唐·孟郊《登科后》：「春风得意马蹄疾，一日看尽长安花。」",
                source = seedPoem("唐·孟郊", "登科后"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:liuanhuaming",
                word = "柳暗花明",
                phonetic = "liǔ àn huā míng",
                headline = "柳暗花明",
                body = "山重水复疑无路之际，忽逢柳绿花明又一村。",
                detail = "陆游《游山西村》：莫笑农家腊酒浑，丰年留客足鸡豚；" +
                    "山重水复疑无路，柳暗花明又一村。\n" +
                    "宋·陆游《游山西村》：「山重水复疑无路，柳暗花明又一村。」",
                source = seedPoem("宋·陆游", "游山西村"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:shuiluoshichu",
                word = "水落石出",
                phonetic = "shuǐ luò shí chū",
                headline = "水落石出",
                body = "冬夜江潮退落，江中礁石显露；后喻事情真相终于大白。",
                detail = "苏轼《后赤壁赋》写冬夜江景：江流有声，断岸千尺；" +
                    "山高月小，水落石出。\n" +
                    "宋·苏轼《后赤壁赋》：「山高月小，水落石出。」",
                source = seedPoem("宋·苏轼", "后赤壁赋"),
            ),
        )
        add(
            AllusionEntry(
                id = "seed:chengfengpolang",
                word = "乘风破浪",
                phonetic = "chéng fēng pò làng",
                headline = "乘风破浪",
                body = "宗悫少时言志：愿乘长风破万里浪。",
                detail = "宗悫年少时，叔父宗炳问其志，悫曰愿乘长风破万里浪。" +
                    "后屡立战功，封洮阳侯。\n" +
                    "《宋书·宗悫传》：「愿乘长风破万里浪。」",
                source = seedClassic("《宋书·宗悫传》", "南朝梁·沈约撰"),
            ),
        )

        // ---- 《列女传》 ----
        add(
            AllusionEntry(
                id = "seed:mengmusanqian",
                word = "孟母三迁",
                phonetic = "mèng mǔ sān qiān",
                headline = "孟母三迁",
                body = "孟母为教子，居所近墓、近市皆不适，三徙终定居学宫之旁。",
                detail = "孟子幼时，舍近墓，嬉戏为墓间之事；孟母迁于市旁，" +
                    "孟子又嬉为贾人炫卖之事；再迁学宫之旁，孟子乃嬉为设俎豆、" +
                    "揖让进退之事，孟母遂定居焉。\n" +
                    "《列女传·母仪传·邹孟轲母》：「遂迁于学宫之旁。」",
                source = seedClassic("《列女传·母仪传·邹孟轲母》", "西汉·刘向撰"),
            ),
        )
}
