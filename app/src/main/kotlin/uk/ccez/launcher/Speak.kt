package uk.ccez.launcher

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import uk.ccez.whisper.ModelsTranslation

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}

/** The learning language of the day: they take turns daily (Stage 5). */
object LangOfDay {
    fun today(langs: List<String>, day: LocalDate = LocalDate.now()): String? {
        if (langs.isEmpty()) return null
        val i = Math.floorMod(day.toEpochDay(), langs.size.toLong()).toInt()
        return langs[i]
    }

    // Home moves the selected review languages to the front of its private
    // engine. Keep the clock and translated labels on the original rotation.
    fun studyOrder(e: uk.ccez.keys.core.Engine): List<String> {
        val all = e.settingStrings("languages.learning")
        return SettingDefs.studyLanguages.filter { it in all } + (all - SettingDefs.studyLanguages.toSet())
    }

    fun todayFromCore(): String? {
        val e = Words.engineOrNull() ?: return null
        val langs = runCatching { LangOfDay.studyOrder(e) }.getOrDefault(emptyList())
        return today(langs)
    }
}

/**
 * The time and date written out in a language ("Il est quinze heures
 * douze", "mercredi onze novembre"). Only hours, minutes and days are
 * ever spelled (0–59), with small tables per language — ICU's spellout
 * formatter is not in the public SDK and reflection to it is blocked.
 * Languages without a table keep digits.
 */
object ClockWords {
    fun spell(lang: String, n: Int): String {
        if (n !in 0..59) return n.toString()
        return when (lang) {
            "en" -> spellEn(n)
            "fr" -> spellFr(n)
            "de" -> spellDe(n)
            "es" -> spellEs(n)
            "pt" -> spellPt(n)
            "it" -> spellIt(n)
            "ja" -> spellCjk(n, "〇一二三四五六七八九十")
            "zh" -> spellCjk(n, "零一二三四五六七八九十")
            "ko" -> spellKo(n)
            "id" -> spellId(n)
            "tr" -> spellTr(n)
            "ru" -> spellRu(n)
            "pl" -> spellPl(n)
            "no" -> spellNo(n)
            else -> n.toString()
        }
    }

    private fun spellEn(n: Int): String {
        val ones = listOf(
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
            "seventeen", "eighteen", "nineteen",
        )
        val tens = listOf("", "", "twenty", "thirty", "forty", "fifty")
        return if (n < 20) ones[n] else tens[n / 10] + if (n % 10 == 0) "" else "-" + ones[n % 10]
    }

    private fun spellFr(n: Int): String {
        val ones = listOf(
            "zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
            "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize",
            "dix-sept", "dix-huit", "dix-neuf",
        )
        val tens = listOf("", "", "vingt", "trente", "quarante", "cinquante")
        if (n < 20) return ones[n]
        val r = n % 10
        return when (r) {
            0 -> tens[n / 10]
            1 -> "${tens[n / 10]} et un"
            else -> "${tens[n / 10]}-${ones[r]}"
        }
    }

    private fun spellDe(n: Int): String {
        val ones = listOf(
            "null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun",
            "zehn", "elf", "zwölf", "dreizehn", "vierzehn", "fünfzehn", "sechzehn",
            "siebzehn", "achtzehn", "neunzehn",
        )
        val tens = listOf("", "", "zwanzig", "dreißig", "vierzig", "fünfzig")
        if (n < 20) return ones[n]
        val r = n % 10
        if (r == 0) return tens[n / 10]
        val first = if (r == 1) "ein" else ones[r]
        return first + "und" + tens[n / 10]
    }

    private fun spellEs(n: Int): String {
        val ones = listOf(
            "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
            "diez", "once", "doce", "trece", "catorce", "quince",
        )
        if (n <= 15) return ones[n]
        if (n < 20) return "dieci" + accented(ones[n - 10])
        if (n == 20) return "veinte"
        if (n < 30) return "veinti" + accented(ones[n - 20])
        val tens = listOf("", "", "", "treinta", "cuarenta", "cincuenta")
        val r = n % 10
        return if (r == 0) tens[n / 10] else "${tens[n / 10]} y ${ones[r]}"
    }

    /** dieciséis, veintidós, veintitrés, veintiséis: the stress lands on a written accent. */
    private fun accented(one: String): String = when (one) {
        "dos" -> "dós"
        "tres" -> "trés"
        "seis" -> "séis"
        else -> one
    }

    private fun spellPt(n: Int): String {
        val ones = listOf(
            "zero", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove",
            "dez", "onze", "doze", "treze", "catorze", "quinze", "dezesseis", "dezessete",
            "dezoito", "dezenove",
        )
        val tens = listOf("", "", "vinte", "trinta", "quarenta", "cinquenta")
        if (n < 20) return ones[n]
        val r = n % 10
        return if (r == 0) tens[n / 10] else "${tens[n / 10]} e ${ones[r]}"
    }

    private fun spellIt(n: Int): String {
        val ones = listOf(
            "zero", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove",
            "dieci", "undici", "dodici", "tredici", "quattordici", "quindici", "sedici",
            "diciassette", "diciotto", "diciannove",
        )
        val tens = listOf("", "", "venti", "trenta", "quaranta", "cinquanta")
        if (n < 20) return ones[n]
        val r = n % 10
        if (r == 0) return tens[n / 10]
        val head = tens[n / 10]
        val base = if (r == 1 || r == 8) head.dropLast(1) else head
        // ventitré, trentatré: a final "tre" in a compound takes an accent.
        return base + if (r == 3) "tré" else ones[r]
    }

    private fun spellCjk(n: Int, digits: String): String {
        val ten = digits[10].toString()
        if (n < 10) return digits[n].toString()
        val t = n / 10
        val r = n % 10
        val head = if (t == 1) ten else digits[t].toString() + ten
        return if (r == 0) head else head + digits[r]
    }

    private fun spellKo(n: Int): String {
        val d = listOf("영", "일", "이", "삼", "사", "오", "육", "칠", "팔", "구", "십")
        if (n <= 10) return d[n]
        val t = n / 10
        val r = n % 10
        val head = if (t == 1) "십" else d[t] + "십"
        return if (r == 0) head else head + d[r]
    }

    private fun spellId(n: Int): String {
        val ones = listOf(
            "nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan",
            "sembilan", "sepuluh", "sebelas",
        )
        if (n <= 11) return ones[n]
        if (n < 20) return ones[n - 10] + " belas"
        val t = n / 10
        val r = n % 10
        return ones[t] + " puluh" + if (r == 0) "" else " " + ones[r]
    }

    private fun spellTr(n: Int): String {
        val ones = listOf("sıfır", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz", "on")
        val tens = listOf("", "on", "yirmi", "otuz", "kırk", "elli")
        if (n <= 10) return ones[n]
        val r = n % 10
        return tens[n / 10] + if (r == 0) "" else " " + ones[r]
    }

    private fun spellRu(n: Int): String {
        val ones = listOf(
            "ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять",
            "десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать",
            "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать",
        )
        val tens = listOf("", "", "двадцать", "тридцать", "сорок", "пятьдесят")
        if (n < 20) return ones[n]
        val r = n % 10
        return tens[n / 10] + if (r == 0) "" else " " + ones[r]
    }

    private fun spellPl(n: Int): String {
        val ones = listOf(
            "zero", "jeden", "dwa", "trzy", "cztery", "pięć", "sześć", "siedem", "osiem",
            "dziewięć", "dziesięć", "jedenaście", "dwanaście", "trzynaście", "czternaście",
            "piętnaście", "szesnaście", "siedemnaście", "osiemnaście", "dziewiętnaście",
        )
        val tens = listOf("", "", "dwadzieścia", "trzydzieści", "czterdzieści", "pięćdziesiąt")
        if (n < 20) return ones[n]
        val r = n % 10
        return tens[n / 10] + if (r == 0) "" else " " + ones[r]
    }

    private fun spellNo(n: Int): String {
        val ones = listOf(
            "null", "en", "to", "tre", "fire", "fem", "seks", "sju", "åtte", "ni", "ti",
            "elleve", "tolv", "tretten", "fjorten", "femten", "seksten", "sytten", "atten", "nitten",
        )
        val tens = listOf("", "", "tjue", "tretti", "førti", "femti")
        if (n < 20) return ones[n]
        val r = n % 10
        return tens[n / 10] + if (r == 0) "" else ones[r]
    }

    /** Hours are feminine in es and pt (las dos, as duas, vinte e uma). */
    private fun feminineHour(lang: String, h: Int): String {
        val hs = spell(lang, h)
        return when (lang) {
            "es" -> if (h == 21) "veintiuna" else hs
            "pt" -> when (h) {
                2 -> "duas"
                21 -> "vinte e uma"
                22 -> "vinte e duas"
                else -> hs
            }
            else -> hs
        }
    }

    /** French one before a feminine noun: un -> une, vingt et un -> vingt et une. */
    private fun frFeminine(n: String): String = if (n == "un" || n.endsWith(" un")) n + "e" else n

    /** Korean clock hours are native numbers, on a 12-hour clock: 오후 세 시. */
    private fun koHour(h: Int): String {
        val native = listOf("열두", "한", "두", "세", "네", "다섯", "여섯", "일곱", "여덟", "아홉", "열", "열한")
        val half = if (h < 12) "오전" else "오후"
        return "$half ${native[h % 12]} 시"
    }

    /** Chinese says 两 for two of a thing, the hour included (两点). */
    private fun zhHour(h: Int): String = if (h == 2) "两" else spell("zh", h)

    fun time(lang: String, time: LocalDateTime): String {
        val h = time.hour
        val m = time.minute
        val hs = spell(lang, h)
        val ms = if (m == 0) "" else spell(lang, m)
        val text = when (lang) {
            "fr" -> {
                // Heure and minute are feminine: vingt et une heures, une heure une.
                val hour = when (h) {
                    0 -> "minuit"
                    1 -> "une heure"
                    else -> "${frFeminine(hs)} heures"
                }
                if (m == 0) "Il est $hour" else "Il est $hour ${frFeminine(ms)}"
            }
            "de" -> {
                // "ein Uhr", never "eins Uhr".
                val hour = if (h == 1) "ein" else hs
                if (m == 0) "Es ist $hour Uhr" else "Es ist $hour Uhr $ms"
            }
            "es" -> {
                val base = when (h) {
                    0 -> if (m == 0) "Es medianoche" else "Son las doce"
                    1 -> "Es la una"
                    else -> "Son las ${feminineHour(lang, h)}"
                }
                if (m == 0) base else "$base y $ms"
            }
            "it" -> {
                val base = when (h) {
                    0 -> "È mezzanotte"
                    1 -> "È l'una"
                    else -> "Sono le $hs"
                }
                if (m == 0) base else "$base e $ms"
            }
            "pt" -> {
                val base = when (h) {
                    0 -> "É meia-noite"
                    1 -> "É uma"
                    else -> "São ${feminineHour(lang, h)}"
                }
                if (m == 0) base else "$base e $ms"
            }
            "ja" -> if (m == 0) "${hs}時" else "${hs}時${ms}分"
            "zh" -> {
                val hour = zhHour(h)
                // Minutes under ten keep a 零: 两点零五分.
                if (m == 0) "${hour}点" else "${hour}点${if (m < 10) "零" else ""}${ms}分"
            }
            "ko" -> if (m == 0) koHour(h) else "${koHour(h)} $ms 분"
            else -> listOf(hs, ms).filter { it.isNotEmpty() }.joinToString(" ")
        }
        return text.replaceFirstChar { it.uppercase() }
    }

    /** German dates take the ordinal: der sechzehnte, der erste, der dritte. */
    private fun deOrdinal(n: Int): String = when (n) {
        1 -> "erste"
        3 -> "dritte"
        7 -> "siebte"
        8 -> "achte"
        else -> spell("de", n) + if (n < 20) "te" else "ste"
    }

    /** Korean months 6 and 10 drop a sound: 유월, 시월. */
    private fun koMonth(m: Int): String = when (m) {
        6 -> "유"
        10 -> "시"
        else -> spell("ko", m)
    }

    fun date(lang: String, day: LocalDate): String {
        val loc = Locale.forLanguageTag(lang)
        val weekday = day.format(DateTimeFormatter.ofPattern("EEEE", loc))
        val month = day.format(DateTimeFormatter.ofPattern("MMMM", loc))
        val n = day.dayOfMonth
        val d = spell(lang, n)
        return when (lang) {
            "ja" -> "${spell(lang, day.monthValue)}月${d}日、$weekday"
            "zh" -> "${spell(lang, day.monthValue)}月${d}日，$weekday"
            "ko" -> "${koMonth(day.monthValue)}월 ${d}일 $weekday"
            "de" -> "$weekday, der ${deOrdinal(n)} $month"
            "fr" -> "$weekday ${if (n == 1) "premier" else d} $month"
            "it" -> "$weekday ${if (n == 1) "primo" else d} $month"
            "es" -> "$weekday $d de $month"
            "pt" -> "$weekday, ${if (n == 1) "primeiro" else d} de $month"
            else -> "$weekday $d $month"
        }
    }
}

/** Says text with the phone's best voice for the language (as ccez-keys). Only ever made on a tap. */
object Speaker {
    private val mac by lazy { uk.ccez.voice.MacVoice(App.instance) }
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    private var pending: Pair<String, String>? = null
    private val voices = java.util.concurrent.ConcurrentHashMap<String, Voice>()
    private var current: String? = null

    private fun engine(ctx: Context): TextToSpeech = tts ?: TextToSpeech(ctx.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (!ready) {
            tts?.shutdown()
            tts = null
            return@TextToSpeech
        }
        pending?.let { (s, l) -> speak(s, l) }
        pending = null
    }.also { tts = it }

    fun say(ctx: Context, text: String, lang: String) {
        pending = null
        if (ready) tts?.stop()
        mac.say(text, lang, 0.9f) { local(ctx.applicationContext, text, lang) }
    }

    private fun local(ctx: Context, text: String, lang: String) {
        engine(ctx)
        if (!ready) {
            pending = text to lang
            return
        }
        speak(text, lang)
    }

    private fun use(t: TextToSpeech, lang: String): Boolean {
        if (current == lang) return true
        val want = Locale.forLanguageTag(lang).language
        val voice = voices[lang] ?: runCatching { t.voices }.getOrNull().orEmpty()
            .filter { it.locale.language == want && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .maxWithOrNull(compareBy<Voice>({ it.quality }, { !it.isNetworkConnectionRequired }))
            ?.also { voices[lang] = it }
            ?: return false
        t.voice = voice
        t.setSpeechRate(0.9f)
        current = lang
        return true
    }

    private fun speak(text: String, lang: String) {
        val t = tts ?: return
        if (!use(t, lang)) return
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "clock")
    }
}

/**
 * App names in the learning language of the day: translated once with
 * ML Kit on the phone and cached (files/launcher/app-names.json).
 * The usual name stays in menus (a hold shows it).
 */
object AppNames {
    private val ONE = Mutex()
    val shown = MutableStateFlow<Map<String, String>>(emptyMap())
    @Volatile private var shownDay: Long = Long.MIN_VALUE

    /** The name to show for an app right now (its usual one when off). */
    fun nameFor(entry: AppEntry): String = shown.value[entry.key] ?: entry.label

    fun maybeRefresh(ctx: Context) {
        val app = App.instance
        if (!app.settings.bool("words.app_name_langs")) {
            if (shown.value.isNotEmpty()) shown.value = emptyMap()
            return
        }
        val day = LocalDate.now().toEpochDay()
        if (day == shownDay && shown.value.isNotEmpty()) return
        app.scope.launch(Dispatchers.IO) {
            runCatching { refresh(ctx) }
                .onFailure { app.launcherLog.log("warn", "app-names-failed", "error" to it.toString()) }
        }
    }

    suspend fun refresh(ctx: Context) {
        val app = App.instance
        val e = Words.engine(ctx)
        val langs = runCatching { LangOfDay.studyOrder(e) }.getOrDefault(emptyList())
        val lang = LangOfDay.today(langs) ?: return
        val target = TranslateLanguage.fromLanguageTag(lang) ?: return
        val apps = app.apps.apps.value
        if (apps.isEmpty()) return
        ONE.withLock {
            val file = File(ctx.filesDir, "launcher/app-names.json")
            val cache: JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
            val perLang: JSONObject = cache.optJSONObject(lang) ?: JSONObject().also { cache.put(lang, it) }
            val byLabel = HashMap<String, String>()
            fun cached(component: String, label: String): String? =
                perLang.optString(component).ifEmpty { null } ?: byLabel[label]
            val missing = apps.filter { cached(componentOf(it), it.label) == null }
            if (missing.isNotEmpty()) {
                val manager = RemoteModelManager.getInstance()
                val model = TranslateRemoteModel.Builder(target).build()
                suspend fun translateLabels(translate: suspend (String) -> String?): Boolean {
                    var translated = false
                    for (entry in missing) {
                        currentCoroutineContext().ensureActive()
                        val got = byLabel[entry.label] ?: try {
                            translate(entry.label)
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            // A single bad label must not discard the others.
                            null
                        }
                        if (!got.isNullOrBlank()) {
                            translated = true
                            byLabel[entry.label] = got
                            perLang.put(componentOf(entry), got)
                        }
                    }
                    return translated
                }
                suspend fun downloaded() = manager.isModelDownloaded(model).await()
                ModelsTranslation.use(app, "en", target, download = true, wifiOnly = false,
                    localReady = { downloaded() },
                    shared = { api ->
                        val ok = translateLabels { api.translate(it, "en", target) }
                        // Only remove the old app-private copy after a successful
                        // shared translation. The same mutex protects local use.
                        if (ok && downloaded()) manager.deleteDownloadedModel(model).await()
                        ok.takeIf { it }
                    },
                    local = { standalone ->
                        if (!downloaded()) {
                            if (!standalone) return@use null
                            manager.download(model, DownloadConditions.Builder().build()).await()
                        }
                        ModelsTranslation.beforeLocalTranslation()
                        val client = Translation.getClient(TranslatorOptions.Builder()
                            .setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(target).build())
                        try {
                            translateLabels { client.translate(it).await() }
                        } finally {
                            client.close()
                        }
                    })
                writeSafely(file, cache.toString())
            }
            val out = HashMap<String, String>()
            for (entry in apps) {
                cached(componentOf(entry), entry.label)?.let { out[entry.key] = it }
            }
            shown.value = out
            shownDay = LocalDate.now().toEpochDay()
            app.launcherLog.log("info", "app-names", "lang" to lang, "count" to out.size)
        }
    }

    private fun componentOf(e: AppEntry): String = "${e.id.pkg}/${e.id.cls}"
}
