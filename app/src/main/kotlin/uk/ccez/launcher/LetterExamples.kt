package uk.ccez.launcher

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
    private fun zh(word: String, sound: String, reading: String, meaning: String) =
        LockLetter("zh", word.take(1), sound, word, word.take(1), reading, meaning)

    private fun ja(word: String, sound: String, reading: String, meaning: String) =
        LockLetter("ja", word.take(1), sound, word, word.take(1), reading, meaning)

    val chinese = listOf(
        zh("火山", "huǒ", "huǒshān", "volcano"),
        zh("月光", "yuè", "yuèguāng", "moonlight"),
        zh("山谷", "shān", "shāngǔ", "valley"),
        zh("白云", "bái", "báiyún", "white cloud"),
        zh("风筝", "fēng", "fēngzheng", "kite"),
        zh("日出", "rì", "rìchū", "sunrise"),
        zh("雨伞", "yǔ", "yǔsǎn", "umbrella"),
        zh("天空", "tiān", "tiānkōng", "sky"),
        zh("树叶", "shù", "shùyè", "leaf"),
        zh("海浪", "hǎi", "hǎilàng", "wave"),
        zh("星空", "xīng", "xīngkōng", "starry sky"),
        zh("花园", "huā", "huāyuán", "garden"),
        zh("熊猫", "xióng", "xióngmāo", "panda"),
        zh("雪花", "xuě", "xuěhuā", "snowflake"),
        zh("河流", "hé", "héliú", "river"),
        zh("水母", "shuǐ", "shuǐmǔ", "jellyfish"),
        zh("茶叶", "chá", "cháyè", "tea leaves"),
        zh("森林", "sēn", "sēnlín", "forest"),
        zh("彩虹", "cǎi", "cǎihóng", "rainbow"),
        zh("灯塔", "dēng", "dēngtǎ", "lighthouse"),
        zh("蝴蝶", "hú", "húdié", "butterfly"),
        zh("沙漠", "shā", "shāmò", "desert"),
        zh("音乐", "yīn", "yīnyuè", "music"),
        zh("春天", "chūn", "chūntiān", "spring"),
        zh("夜晚", "yè", "yèwǎn", "night"),
        zh("金鱼", "jīn", "jīnyú", "goldfish"),
        zh("眼睛", "yǎn", "yǎnjing", "eye"),
        zh("竹林", "zhú", "zhúlín", "bamboo grove"),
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
