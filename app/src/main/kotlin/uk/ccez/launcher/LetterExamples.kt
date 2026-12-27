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
    private fun compound(lang: String, first: LetterPart, second: LetterPart, meaning: String, tail: String = "") =
        LockLetter(lang, first.glyph, first.reading, first.glyph + second.glyph + tail, first.glyph,
            first.reading + second.reading + tail, meaning, listOf(first, second), tail)

    private fun zh(first: LetterPart, second: LetterPart, meaning: String) =
        compound("zh", first, second, meaning)

    // Japanese colors pair furigana with the kanji below. They don't indicate pitch.
    private fun ja(first: String, a: String, glossA: String, second: String, b: String, glossB: String,
                   meaning: String, tail: String = "") = compound(
        "ja", LetterPart(first, a, 0xffffaec1.toInt(), glossA),
        LetterPart(second, b, 0xff98cfff.toInt(), glossB), meaning, tail,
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

    fun at(turn: Long): LockLetter {
        val deck = decks[(turn % decks.size).toInt()]
        return deck[(turn / decks.size % deck.size).toInt()]
    }
}
