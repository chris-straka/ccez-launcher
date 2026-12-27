package uk.ccez.launcher

/** Offline lettering for the wallpaper. Each example is typeset as a whole word.
 * The marked run includes its vowel or conjunct so shaping survives a colour change.
 * The first pair illustrates the same word in the two scripts. */
internal object LetterExamples {
    private fun ar(letter: String, sound: String, word: String, mark: String, reading: String, meaning: String) =
        LockLetter("ar", letter, sound, word, mark, reading, meaning)

    private fun hi(letter: String, sound: String, word: String, mark: String, reading: String, meaning: String) =
        LockLetter("hi", letter, sound, word, mark, reading, meaning)

    val arabic = listOf(
        ar("ك", "kāf · k", "كِتَاب", "كِ", "kitāb", "book"),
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
        hi("क", "ka", "किताब", "कि", "kitāb", "book"),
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

    // Keep alternating even though the scripts have different numbers of letters.
    fun at(turn: Long): LockLetter {
        val deck = if (turn % 2 == 0L) arabic else hindi
        return deck[(turn / 2 % deck.size).toInt()]
    }
}
