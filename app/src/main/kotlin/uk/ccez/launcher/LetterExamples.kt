package uk.ccez.launcher

import uk.ccez.launcher.Tone.*

/** Offline lettering for the wallpaper. Each example is typeset as a whole word.
 * The marked run includes its vowel or conjunct so shaping survives a colour change.
 */
internal object LetterExamples {
    private fun ar(letter: String, sound: String, word: String, mark: String, reading: String, meaning: String) =
        LockLetter("ar", letter, sound, word, mark, reading, meaning)

    private fun hi(letter: String, sound: String, word: String, mark: String, reading: String, meaning: String) =
        LockLetter("hi", letter, sound, word, mark, reading, meaning)

    val arabic = listOf(
        ar("ك", "kāf · k", "كَوْكَب", "كَ", "kawkab", "planet"),
        ar("ب", "bāʾ · b", "بَيْت", "بَ", "bayt", "house"),
        ar("ش", "shīn · sh", "شَمْس", "شَ", "shams", "sun"),
        ar("ق", "qāf · q", "قَمَر", "قَ", "qamar", "moon"),
        ar("م", "mīm · m", "مَاء", "مَ", "māʾ", "water"),
        ar("و", "wāw · w", "وَرْدَة", "وَ", "warda", "rose"),
        ar("س", "sīn · s", "سَمَك", "سَ", "samak", "fish"),
        ar("ت", "tāʾ · t", "تُفَّاح", "تُ", "tuffāḥ", "apples"),
        ar("ي", "yāʾ · y", "يَد", "يَ", "yad", "hand"),
        ar("ج", "jīm · j", "جَبَل", "جَ", "jabal", "mountain"),
        ar("ح", "ḥāʾ · ḥ", "حَلِيب", "حَ", "ḥalīb", "milk"),
        ar("ا", "alif · ā", "بَاب", "ا", "bāb", "door"),
        ar("خ", "khāʾ · kh", "خُبْز", "خُ", "khubz", "bread"),
        ar("ن", "nūn · n", "نَجْم", "نَ", "najm", "star"),
        ar("ف", "fāʾ · f", "فِيل", "فِ", "fīl", "elephant"),
        ar("ر", "rāʾ · r", "رَمْل", "رَ", "raml", "sand"),
        ar("ث", "thāʾ · th", "ثَلْج", "ثَ", "thalj", "snow"),
        ar("ص", "ṣād · ṣ", "صَوْت", "صَ", "ṣawt", "sound"),
        ar("ع", "ʿayn · ʿ", "عَيْن", "عَ", "ʿayn", "eye"),
        ar("ز", "zāy · z", "زَهْرَة", "زَ", "zahra", "flower"),
        ar("ل", "lām · l", "لَيْل", "لَ", "layl", "night"),
        ar("ط", "ṭāʾ · ṭ", "طِفْل", "طِ", "ṭifl", "child"),
        ar("د", "dāl · d", "دَرْس", "دَ", "dars", "lesson"),
        ar("ه", "hāʾ · h", "هَوَاء", "هَ", "hawāʾ", "air"),
        ar("غ", "ghayn · gh", "غَيْم", "غَ", "ghaym", "clouds"),
        ar("ض", "ḍād · ḍ", "ضَوْء", "ضَ", "ḍawʾ", "light"),
        ar("ذ", "dhāl · dh", "ذَهَب", "ذَ", "dhahab", "gold"),
        ar("ظ", "ẓāʾ · ẓ", "ظِلّ", "ظِ", "ẓill", "shadow"),
    )

    val hindi = listOf(
        hi("क", "ka", "कमल", "क", "kamal", "lotus"),
        hi("प", "pa", "पानी", "पा", "pānī", "water"),
        hi("द", "da", "दिन", "दि", "din", "day"),
        hi("न", "na", "नदी", "न", "nadī", "river"),
        hi("आ", "ā", "आम", "आ", "ām", "mango"),
        hi("ब", "ba", "बिल्ली", "बि", "billī", "cat"),
        hi("घ", "gha", "घर", "घ", "ghar", "house"),
        hi("त", "ta", "तारा", "ता", "tārā", "star"),
        hi("ई", "ī", "ईख", "ई", "īkh", "sugarcane"),
        hi("ह", "ha", "हाथ", "हा", "hāth", "hand"),
        hi("ज", "ja", "जल", "ज", "jal", "water"),
        hi("म", "ma", "मछली", "म", "machhlī", "fish"),
        hi("ए", "e", "एक", "ए", "ek", "one"),
        hi("ख", "kha", "खाना", "खा", "khānā", "food"),
        hi("र", "ra", "रात", "रा", "rāt", "night"),
        hi("च", "cha", "चाय", "चा", "chāy", "tea"),
        hi("अ", "a", "अनार", "अ", "anār", "pomegranate"),
        hi("स", "sa", "सूरज", "सू", "sūraj", "sun"),
        hi("ड", "ḍa", "डाक", "डा", "ḍāk", "mail"),
        hi("भ", "bha", "भालू", "भा", "bhālū", "bear"),
        hi("ऊ", "ū", "ऊन", "ऊ", "ūn", "wool"),
        hi("ल", "la", "लाल", "ला", "lāl", "red"),
        hi("ग", "ga", "गाय", "गा", "gāy", "cow"),
        hi("छ", "chha", "छाता", "छा", "chhātā", "umbrella"),
        hi("ओ", "o", "ओस", "ओ", "os", "dew"),
        hi("फ", "pha", "फल", "फ", "phal", "fruit"),
        hi("य", "ya", "याद", "या", "yād", "memory"),
        hi("ध", "dha", "धूप", "धू", "dhūp", "sunlight"),
        hi("इ", "i", "इमली", "इ", "imlī", "tamarind"),
        hi("श", "sha", "शेर", "शे", "sher", "lion"),
        hi("ट", "ṭa", "टोपी", "टो", "ṭopī", "hat"),
        hi("व", "va", "वन", "व", "van", "forest"),
        hi("उ", "u", "उदर", "उ", "udar", "belly"),
        hi("ण", "ṇa", "गणित", "णि", "gaṇit", "math"),
        hi("झ", "jha", "झील", "झी", "jhīl", "lake"),
        hi("थ", "tha", "थाली", "था", "thālī", "plate"),
        hi("ऐ", "ai", "ऐनक", "ऐ", "ainak", "glasses"),
        hi("ढ", "ḍha", "ढोल", "ढो", "ḍhol", "drum"),
        hi("ष", "ṣa", "भाषा", "षा", "bhāṣā", "language"),
        hi("ठ", "ṭha", "ठीक", "ठी", "ṭhīk", "okay"),
        hi("औ", "au", "और", "औ", "aur", "and"),
        hi("ड़", "ṛa", "सड़क", "ड़", "saṛak", "road"),
        hi("ऋ", "ri", "ऋतु", "ऋ", "ritu", "season"),
        hi("ढ़", "ṛha", "सीढ़ी", "ढ़ी", "sīṛhī", "stair"),
        // Traditional spellings retain these nasal letters instead of anusvara.
        hi("ङ", "ṅa", "अङ्ग", "ङ्ग", "aṅg", "limb"),
        hi("ञ", "ña", "पञ्च", "ञ्च", "pañch", "five"),
    )

    // Each compound starts with the featured character. The sound is its reading
    // in this word (especially for kanji, where the same character has several).
    private fun zh(first: Hanzi, second: Hanzi, meaning: String) = LockLetter(
        "zh", first.glyph, first.pinyin, first.glyph + second.glyph, first.glyph,
        first.pinyin + second.pinyin, meaning, listOf(first, second),
    )

    private fun ja(word: String, sound: String, reading: String, meaning: String) =
        LockLetter("ja", word.take(1), sound, word, word.take(1), reading, meaning)

    val chinese = listOf(
        zh(Hanzi("火", "huǒ", Third, "fire"), Hanzi("山", "shān", First, "mountain"), "volcano"),
        zh(Hanzi("月", "yuè", Fourth, "moon"), Hanzi("光", "guāng", First, "light"), "moonlight"),
        zh(Hanzi("山", "shān", First, "mountain"), Hanzi("谷", "gǔ", Third, "valley"), "valley"),
        zh(Hanzi("白", "bái", Second, "white"), Hanzi("云", "yún", Second, "cloud"), "white cloud"),
        zh(Hanzi("风", "fēng", First, "wind"), Hanzi("筝", "zheng", Neutral, "zither"), "kite"),
        zh(Hanzi("日", "rì", Fourth, "sun"), Hanzi("出", "chū", First, "to emerge"), "sunrise"),
        zh(Hanzi("雨", "yǔ", Third, "rain"), Hanzi("伞", "sǎn", Third, "umbrella"), "umbrella"),
        zh(Hanzi("天", "tiān", First, "sky"), Hanzi("空", "kōng", First, "air, space"), "sky"),
        zh(Hanzi("树", "shù", Fourth, "tree"), Hanzi("叶", "yè", Fourth, "leaf"), "leaf"),
        zh(Hanzi("海", "hǎi", Third, "sea"), Hanzi("浪", "làng", Fourth, "wave"), "wave"),
        zh(Hanzi("星", "xīng", First, "star"), Hanzi("空", "kōng", First, "sky"), "starry sky"),
        zh(Hanzi("花", "huā", First, "flower"), Hanzi("园", "yuán", Second, "garden, park"), "garden"),
        zh(Hanzi("熊", "xióng", Second, "bear"), Hanzi("猫", "māo", First, "cat"), "panda"),
        zh(Hanzi("雪", "xuě", Third, "snow"), Hanzi("花", "huā", First, "flower"), "snowflake"),
        zh(Hanzi("河", "hé", Second, "river"), Hanzi("流", "liú", Second, "to flow"), "river"),
        zh(Hanzi("水", "shuǐ", Third, "water"), Hanzi("母", "mǔ", Third, "mother"), "jellyfish"),
        zh(Hanzi("茶", "chá", Second, "tea"), Hanzi("叶", "yè", Fourth, "leaf"), "tea leaves"),
        zh(Hanzi("森", "sēn", First, "densely wooded"), Hanzi("林", "lín", Second, "woods"), "forest"),
        zh(Hanzi("彩", "cǎi", Third, "color"), Hanzi("虹", "hóng", Second, "rainbow"), "rainbow"),
        zh(Hanzi("灯", "dēng", First, "lamp"), Hanzi("塔", "tǎ", Third, "tower"), "lighthouse"),
        zh(Hanzi("蝴", "hú", Second, "used in 蝴蝶"), Hanzi("蝶", "dié", Second, "butterfly"), "butterfly"),
        zh(Hanzi("沙", "shā", First, "sand"), Hanzi("漠", "mò", Fourth, "desert"), "desert"),
        zh(Hanzi("音", "yīn", First, "sound"), Hanzi("乐", "yuè", Fourth, "music"), "music"),
        zh(Hanzi("春", "chūn", First, "spring"), Hanzi("天", "tiān", First, "day"), "spring"),
        zh(Hanzi("夜", "yè", Fourth, "night"), Hanzi("晚", "wǎn", Third, "evening"), "night"),
        zh(Hanzi("金", "jīn", First, "gold"), Hanzi("鱼", "yú", Second, "fish"), "goldfish"),
        zh(Hanzi("眼", "yǎn", Third, "eye"), Hanzi("睛", "jing", Neutral, "eyeball"), "eye"),
        zh(Hanzi("竹", "zhú", Second, "bamboo"), Hanzi("林", "lín", Second, "woods"), "bamboo grove"),
    )

    val japanese = listOf(
        ja("花火", "はな", "はなび", "fireworks"),
        ja("青空", "あお", "あおぞら", "blue sky"),
        ja("星空", "ほし", "ほしぞら", "starry sky"),
        ja("木陰", "こ", "こかげ", "tree shade"),
        ja("夕日", "ゆう", "ゆうひ", "setting sun"),
        ja("雪国", "ゆき", "ゆきぐに", "snow country"),
        ja("海岸", "かい", "かいがん", "coast"),
        ja("風鈴", "ふう", "ふうりん", "wind chime"),
        ja("小鳥", "こ", "ことり", "little bird"),
        ja("朝日", "あさ", "あさひ", "morning sun"),
        ja("雨音", "あま", "あまおと", "sound of rain"),
        ja("砂浜", "すな", "すなはま", "sandy beach"),
        ja("水玉", "みず", "みずたま", "polka dots"),
        ja("夜空", "よ", "よぞら", "night sky"),
        ja("山道", "やま", "やまみち", "mountain path"),
        ja("若葉", "わか", "わかば", "young leaves"),
        ja("月見", "つき", "つきみ", "moon viewing"),
        ja("雲海", "うん", "うんかい", "sea of clouds"),
        ja("桜色", "さくら", "さくらいろ", "cherry pink"),
        ja("夏休み", "なつ", "なつやすみ", "summer break"),
        ja("銀河", "ぎん", "ぎんが", "galaxy"),
        ja("手紙", "て", "てがみ", "letter"),
        ja("野原", "の", "のはら", "field"),
        ja("旅人", "たび", "たびびと", "traveler"),
        ja("言葉", "こと", "ことば", "word"),
        ja("春風", "はる", "はるかぜ", "spring breeze"),
        ja("音楽", "おん", "おんがく", "music"),
        ja("日光", "にっ", "にっこう", "sunlight"),
    )

    val decks = listOf(arabic, hindi, chinese, japanese)

    fun at(turn: Long): LockLetter {
        val deck = decks[(turn % decks.size).toInt()]
        return deck[(turn / decks.size % deck.size).toInt()]
    }
}
