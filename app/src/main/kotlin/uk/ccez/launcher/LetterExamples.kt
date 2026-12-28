package uk.ccez.launcher

import uk.ccez.launcher.Tone.*

/** Offline lettering for the wallpaper. Each example is typeset as a whole word.
 * The marked run includes its vowel or conjunct so shaping survives a colour change.
 */
internal object LetterExamples {
    private fun ar(letter: String, sound: String, word: String, mark: String, reading: String, meaning: String) =
        alphabetLetter("ar", letter, sound, word, mark, reading, meaning)

    private fun hi(letter: String, sound: String, word: String, mark: String, reading: String, meaning: String) =
        alphabetLetter("hi", letter, sound, word, mark, reading, meaning)

    val arabic = listOf(
        ar("ك", "kāf · k", "كَوْكَب", "كَ", "[ka]wkab", "planet"),
        ar("ب", "bāʾ · b", "بَيْت", "بَ", "[ba]yt", "house"),
        ar("ش", "shīn · sh", "شَمْس", "شَ", "[sha]ms", "sun"),
        ar("ق", "qāf · q", "قَمَر", "قَ", "[qa]mar", "moon"),
        ar("م", "mīm · m", "مَاء", "مَ", "[mā]ʾ", "water"),
        ar("و", "wāw · w", "وَرْدَة", "وَ", "[wa]rda", "rose"),
        ar("س", "sīn · s", "سَمَك", "سَ", "[sa]mak", "fish"),
        ar("ت", "tāʾ · t", "تُفَّاح", "تُ", "[tu]ffāḥ", "apples"),
        ar("ي", "yāʾ · y", "يَد", "يَ", "[ya]d", "hand"),
        ar("ج", "jīm · j", "جَبَل", "جَ", "[ja]bal", "mountain"),
        ar("ح", "ḥāʾ · ḥ", "حَلِيب", "حَ", "[ḥa]līb", "milk"),
        ar("ا", "alif · ā", "بَاب", "ا", "b[ā]b", "door"),
        ar("خ", "khāʾ · kh", "خُبْز", "خُ", "[khu]bz", "bread"),
        ar("ن", "nūn · n", "نَجْم", "نَ", "[na]jm", "star"),
        ar("ف", "fāʾ · f", "فِيل", "فِ", "[fī]l", "elephant"),
        ar("ر", "rāʾ · r", "رَمْل", "رَ", "[ra]ml", "sand"),
        ar("ث", "thāʾ · th", "ثَلْج", "ثَ", "[tha]lj", "snow"),
        ar("ص", "ṣād · ṣ", "صَوْت", "صَ", "[ṣa]wt", "sound"),
        ar("ع", "ʿayn · ʿ", "عَيْن", "عَ", "[ʿa]yn", "eye"),
        ar("ز", "zāy · z", "زَهْرَة", "زَ", "[za]hra", "flower"),
        ar("ل", "lām · l", "لَيْل", "لَ", "[la]yl", "night"),
        ar("ط", "ṭāʾ · ṭ", "طِفْل", "طِ", "[ṭi]fl", "child"),
        ar("د", "dāl · d", "دَرْس", "دَ", "[da]rs", "lesson"),
        ar("ه", "hāʾ · h", "هَوَاء", "هَ", "[ha]wāʾ", "air"),
        ar("غ", "ghayn · gh", "غَيْم", "غَ", "[gha]ym", "clouds"),
        ar("ض", "ḍād · ḍ", "ضَوْء", "ضَ", "[ḍa]wʾ", "light"),
        ar("ذ", "dhāl · dh", "ذَهَب", "ذَ", "[dha]hab", "gold"),
        ar("ظ", "ẓāʾ · ẓ", "ظِلّ", "ظِ", "[ẓi]ll", "shadow"),
    )

    val hindi = listOf(
        hi("क", "ka", "कमल", "क", "[ka]mal", "lotus"),
        hi("प", "pa", "पानी", "पा", "[pā]nī", "water"),
        hi("द", "da", "दिन", "दि", "[di]n", "day"),
        hi("न", "na", "नदी", "न", "[na]dī", "river"),
        hi("आ", "ā", "आम", "आ", "[ā]m", "mango"),
        hi("ब", "ba", "बिल्ली", "बि", "[bi]llī", "cat"),
        hi("घ", "gha", "घर", "घ", "[gha]r", "house"),
        hi("त", "ta", "तारा", "ता", "[tā]rā", "star"),
        hi("ई", "ī", "ईख", "ई", "[ī]kh", "sugarcane"),
        hi("ह", "ha", "हाथ", "हा", "[hā]th", "hand"),
        hi("ज", "ja", "जल", "ज", "[ja]l", "water"),
        hi("म", "ma", "मछली", "म", "[ma]chhlī", "fish"),
        hi("ए", "e", "एक", "ए", "[e]k", "one"),
        hi("ख", "kha", "खाना", "खा", "[khā]nā", "food"),
        hi("र", "ra", "रात", "रा", "[rā]t", "night"),
        hi("च", "cha", "चाय", "चा", "[chā]y", "tea"),
        hi("अ", "a", "अनार", "अ", "[a]nār", "pomegranate"),
        hi("स", "sa", "सूरज", "सू", "[sū]raj", "sun"),
        hi("ड", "ḍa", "डाक", "डा", "[ḍā]k", "mail"),
        hi("भ", "bha", "भालू", "भा", "[bhā]lū", "bear"),
        hi("ऊ", "ū", "ऊन", "ऊ", "[ū]n", "wool"),
        hi("ल", "la", "लाल", "ला", "[lā]l", "red"),
        hi("ग", "ga", "गाय", "गा", "[gā]y", "cow"),
        hi("छ", "chha", "छाता", "छा", "[chhā]tā", "umbrella"),
        hi("ओ", "o", "ओस", "ओ", "[o]s", "dew"),
        hi("फ", "pha", "फल", "फ", "[pha]l", "fruit"),
        hi("य", "ya", "याद", "या", "[yā]d", "memory"),
        hi("ध", "dha", "धूप", "धू", "[dhū]p", "sunlight"),
        hi("इ", "i", "इमली", "इ", "[i]mlī", "tamarind"),
        hi("श", "sha", "शेर", "शे", "[she]r", "lion"),
        hi("ट", "ṭa", "टोपी", "टो", "[ṭo]pī", "hat"),
        hi("व", "va", "वन", "व", "[va]n", "forest"),
        hi("उ", "u", "उदर", "उ", "[u]dar", "belly"),
        hi("ण", "ṇa", "गणित", "णि", "ga[ṇi]t", "math"),
        hi("झ", "jha", "झील", "झी", "[jhī]l", "lake"),
        hi("थ", "tha", "थाली", "था", "[thā]lī", "plate"),
        hi("ऐ", "ai", "ऐनक", "ऐ", "[ai]nak", "glasses"),
        hi("ढ", "ḍha", "ढोल", "ढो", "[ḍho]l", "drum"),
        hi("ष", "ṣa", "भाषा", "षा", "bhā[ṣā]", "language"),
        hi("ठ", "ṭha", "ठीक", "ठी", "[ṭhī]k", "okay"),
        hi("औ", "au", "और", "औ", "[au]r", "and"),
        hi("ड़", "ṛa", "सड़क", "ड़", "sa[ṛa]k", "road"),
        hi("ऋ", "ri", "ऋतु", "ऋ", "[ri]tu", "season"),
        hi("ढ़", "ṛha", "सीढ़ी", "ढ़ी", "sī[ṛhī]", "stair"),
        // Traditional spellings retain these nasal letters instead of anusvara.
        hi("ङ", "ṅa", "अङ्ग", "ङ्ग", "a[ṅg]", "limb"),
        hi("ञ", "ña", "पञ्च", "ञ्च", "pa[ñch]", "five"),
    )

    // Each compound starts with the featured character. The sound is its reading
    // in this word (especially for kanji, where the same character has several).
    private fun compound(lang: String, first: LetterPart, second: LetterPart, meaning: String, tail: String = "") =
        LockLetter(lang, first.glyph, first.reading, first.glyph + second.glyph + tail, first.glyph,
            first.reading + second.reading + tail, meaning, listOf(first, second), tail)

    private fun zh(first: LetterPart, second: LetterPart, meaning: String) =
        compound("zh", first, second, meaning)

    // Japanese colors pair furigana with the kanji below. They don't indicate pitch.
    private fun ja(first: String, a: String, glossA: String, second: String, b: String, glossB: String,
                   meaning: String, tail: String = "") = compound(
        "ja", LetterPart(first, a, furiganaInk(0), glossA),
        LetterPart(second, b, furiganaInk(1), glossB), meaning, tail,
    )

    val chinese = listOf(
        zh(hanzi("火", "huǒ", Third, "fire"), hanzi("山", "shān", First, "mountain"), "volcano"),
        zh(hanzi("月", "yuè", Fourth, "moon"), hanzi("光", "guāng", First, "light"), "moonlight"),
        zh(hanzi("山", "shān", First, "mountain"), hanzi("谷", "gǔ", Third, "valley"), "valley"),
        zh(hanzi("白", "bái", Second, "white"), hanzi("云", "yún", Second, "cloud"), "white cloud"),
        zh(hanzi("风", "fēng", First, "wind"), hanzi("筝", "zheng", Neutral, "zither"), "kite"),
        zh(hanzi("日", "rì", Fourth, "sun"), hanzi("出", "chū", First, "to emerge"), "sunrise"),
        zh(hanzi("雨", "yǔ", Third, "rain"), hanzi("伞", "sǎn", Third, "umbrella"), "umbrella"),
        zh(hanzi("天", "tiān", First, "sky"), hanzi("空", "kōng", First, "air, space"), "sky"),
        zh(hanzi("树", "shù", Fourth, "tree"), hanzi("叶", "yè", Fourth, "leaf"), "leaf"),
        zh(hanzi("海", "hǎi", Third, "sea"), hanzi("浪", "làng", Fourth, "wave"), "wave"),
        zh(hanzi("星", "xīng", First, "star"), hanzi("空", "kōng", First, "sky"), "starry sky"),
        zh(hanzi("花", "huā", First, "flower"), hanzi("园", "yuán", Second, "garden, park"), "garden"),
        zh(hanzi("熊", "xióng", Second, "bear"), hanzi("猫", "māo", First, "cat"), "panda"),
        zh(hanzi("雪", "xuě", Third, "snow"), hanzi("花", "huā", First, "flower"), "snowflake"),
        zh(hanzi("河", "hé", Second, "river"), hanzi("流", "liú", Second, "to flow"), "river"),
        zh(hanzi("水", "shuǐ", Third, "water"), hanzi("母", "mǔ", Third, "mother"), "jellyfish"),
        zh(hanzi("茶", "chá", Second, "tea"), hanzi("叶", "yè", Fourth, "leaf"), "tea leaves"),
        zh(hanzi("森", "sēn", First, "densely wooded"), hanzi("林", "lín", Second, "woods"), "forest"),
        zh(hanzi("彩", "cǎi", Third, "color"), hanzi("虹", "hóng", Second, "rainbow"), "rainbow"),
        zh(hanzi("灯", "dēng", First, "lamp"), hanzi("塔", "tǎ", Third, "tower"), "lighthouse"),
        zh(hanzi("蝴", "hú", Second, "used in 蝴蝶"), hanzi("蝶", "dié", Second, "butterfly"), "butterfly"),
        zh(hanzi("沙", "shā", First, "sand"), hanzi("漠", "mò", Fourth, "desert"), "desert"),
        zh(hanzi("音", "yīn", First, "sound"), hanzi("乐", "yuè", Fourth, "music"), "music"),
        zh(hanzi("春", "chūn", First, "spring"), hanzi("天", "tiān", First, "day"), "spring"),
        zh(hanzi("夜", "yè", Fourth, "night"), hanzi("晚", "wǎn", Third, "evening"), "night"),
        zh(hanzi("金", "jīn", First, "gold"), hanzi("鱼", "yú", Second, "fish"), "goldfish"),
        zh(hanzi("眼", "yǎn", Third, "eye"), hanzi("睛", "jing", Neutral, "eyeball"), "eye"),
        zh(hanzi("竹", "zhú", Second, "bamboo"), hanzi("林", "lín", Second, "woods"), "bamboo grove"),
    )

    val japanese = listOf(
        ja("花", "はな", "flower", "火", "び", "fire", "fireworks"),
        ja("青", "あお", "blue", "空", "ぞら", "sky", "blue sky"),
        ja("星", "ほし", "star", "空", "ぞら", "sky", "starry sky"),
        ja("木", "こ", "tree", "陰", "かげ", "shade", "tree shade"),
        ja("夕", "ゆう", "evening", "日", "ひ", "sun", "setting sun"),
        ja("雪", "ゆき", "snow", "国", "ぐに", "country", "snow country"),
        ja("海", "かい", "sea", "岸", "がん", "shore", "coast"),
        ja("風", "ふう", "wind", "鈴", "りん", "bell", "wind chime"),
        ja("小", "こ", "small", "鳥", "とり", "bird", "little bird"),
        ja("朝", "あさ", "morning", "日", "ひ", "sun", "morning sun"),
        ja("雨", "あま", "rain", "音", "おと", "sound", "sound of rain"),
        ja("砂", "すな", "sand", "浜", "はま", "beach", "sandy beach"),
        ja("水", "みず", "water", "玉", "たま", "bead", "polka dots"),
        ja("夜", "よ", "night", "空", "ぞら", "sky", "night sky"),
        ja("山", "やま", "mountain", "道", "みち", "path", "mountain path"),
        ja("若", "わか", "young", "葉", "ば", "leaf", "young leaves"),
        ja("月", "つき", "moon", "見", "み", "viewing", "moon viewing"),
        ja("雲", "うん", "cloud", "海", "かい", "sea", "sea of clouds"),
        ja("桜", "さくら", "cherry blossom", "色", "いろ", "color", "cherry pink"),
        ja("夏", "なつ", "summer", "休", "やす", "rest", "summer break", tail = "み"),
        ja("銀", "ぎん", "silver", "河", "が", "river", "galaxy"),
        ja("手", "て", "hand", "紙", "がみ", "paper", "letter"),
        ja("野", "の", "field", "原", "はら", "plain", "field"),
        ja("旅", "たび", "journey", "人", "びと", "person", "traveler"),
        ja("言", "こと", "word", "葉", "ば", "leaf", "word"),
        ja("春", "はる", "spring", "風", "かぜ", "wind", "spring breeze"),
        ja("音", "おん", "sound", "楽", "がく", "music", "music"),
        ja("日", "にっ", "sun", "光", "こう", "light", "sunlight"),
    )

    val decks = listOf(arabic, hindi, chinese, japanese)

    fun at(turn: Long): LockLetter = LockDecks().at(turn)
}
