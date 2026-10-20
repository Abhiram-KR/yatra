package com.echo.yatra.utils

import android.content.Context
import android.util.Log
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object TranslationHelper {

    private const val TAG = "TranslationHelper"
    private const val PREFS_NAME = "yatra_translation_cache"
    private const val TRANSLATE_URL = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=%s&dt=t&q=%s"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Built-in instant dictionary for popular destinations, states, festivals,
     * categories, and pricing across supported Indian languages.
     * Provides instantaneous 0ms translation without waiting for network.
     */
    private val OFFLINE_DICTIONARY: Map<String, Map<String, String>> = mapOf(
        // ── Malayalam ("ml") ─────────────────────────────────────────
        "ml" to mapOf(
            // Destinations
            "Agartala" to "അഗർത്തല",
            "Agra" to "ആഗ്ര",
            "Coorg" to "കൂർഗ്",
            "Goa" to "ഗോവ",
            "Hampi" to "ഹംപി",
            "Himachal Pradesh" to "ഹിമാചൽ പ്രദേശ്",
            "Kerala" to "കേരളം",
            "Ladakh" to "ലഡാക്ക്",
            "Madurai" to "മധുര",
            "Ooty" to "ഊട്ടി",
            "Rajasthan" to "രാജസ്ഥാൻ",
            "Tamilnadu" to "തമിഴ്നാട്",
            "Tamil Nadu" to "തമിഴ്നാട്",
            "Aizawl" to "ഐസ്വാൾ",
            "Ajanta & Ellora" to "അജന്ത & എല്ലോറ",
            "Alleppey" to "ആലപ്പുഴ",
            "Amritsar" to "അമൃത്സർ",
            "Andaman & Nicobar" to "ആൻഡമാൻ & നിക്കോബാർ",
            "Bengaluru" to "ബംഗളൂരു",
            "Chennai" to "ചെന്നൈ",
            "Delhi" to "ഡൽഹി",
            "Darjeeling" to "ഡാർജിലിംഗ്",
            "Gangtok" to "ഗാംഗ്‌ടോക്ക്",
            "Hyderabad" to "ഹൈദരാബാദ്",
            "Jaipur" to "ജയ്പൂർ",
            "Jaisalmer" to "ജയ്സാൽമീർ",
            "Kochi" to "കൊച്ചി",
            "Kolkata" to "കൊൽക്കത്ത",
            "Kanyakumari" to "കന്യാകുമാരി",
            "Mumbai" to "മുംബൈ",
            "Munnar" to "മൂന്നാർ",
            "Mysore" to "മൈസൂർ",
            "Mysuru" to "മൈസൂരു",
            "Pondicherry" to "പോണ്ടിച്ചേരി",
            "Puri" to "പുരി",
            "Rishikesh" to "ഋഷികേശ്",
            "Shimla" to "ഷിംല",
            "Srinagar" to "ശ്രീനഗർ",
            "Udaipur" to "ഉദയ്പൂർ",
            "Varanasi" to "വാരാണസി",
            "Varkala" to "വർക്കല",
            "Wayanad" to "വയനാട്",

            // Locations / States
            "Tripura, India" to "ത്രിപുര, ഇന്ത്യ",
            "Uttar Pradesh, India" to "ഉത്തർപ്രദേശ്, ഇന്ത്യ",
            "Karnataka, India" to "കർണാടക, ഇന്ത്യ",
            "Panaji & Beaches, India" to "പനജി & ബീച്ചുകൾ, ഇന്ത്യ",
            "Manali & Shimla, India" to "മണാലി & ഷിംല, ഇന്ത്യ",
            "Munnar & Alleppey, India" to "മൂന്നാർ & ആലപ്പുഴ, ഇന്ത്യ",
            "Pangong & Leh, India" to "പാങ്കോങ് & ലേ, ഇന്ത്യ",
            "Tamil Nadu, India" to "തമിഴ്നാട്, ഇന്ത്യ",
            "Jaipur & Udaipur, India" to "ജയ്പൂർ & ഉദയ്പൂർ, ഇന്ത്യ",
            "Ooty & Madurai, India" to "ഊട്ടി & മധുര, ഇന്ത്യ",
            "Kerala, India" to "കേരളം, ഇന്ത്യ",
            "Maharashtra, India" to "മഹാരാഷ്ട്ര, ഇന്ത്യ",
            "Gujarat, India" to "ഗുജറാത്ത്, ഇന്ത്യ",
            "West Bengal, India" to "പശ്ചിമ ബംഗാൾ, ഇന്ത്യ",
            "Punjab, India" to "പഞ്ചാബ്, ഇന്ത്യ",
            "Rajasthan, India" to "രാജസ്ഥാൻ, ഇന്ത്യ",
            "Himachal Pradesh, India" to "ഹിമാചൽ പ്രദേശ്, ഇന്ത്യ",
            "Uttarakhand, India" to "ഉത്തരാഖണ്ഡ്, ഇന്ത്യ",
            "Assam, India" to "അസം, ഇന്ത്യ",
            "Goa, India" to "ഗോവ, ഇന്ത്യ",
            "Delhi, India" to "ഡൽഹി, ഇന്ത്യ",
            "Jammu & Kashmir, India" to "ജമ്മു കശ്മീർ, ഇന്ത്യ",
            "Ladakh, India" to "ലഡാക്ക്, ഇന്ത്യ",

            // Event Titles
            "Jaipur Literature Festival" to "ജയ്പൂർ സാഹിത്യോത്സവം",
            "International Kite Festival (Uttarayan)" to "അന്താരാഷ്ട്ര പട്ടം പറത്തൽ ഉത്സവം (ഉത്തരായൺ)",
            "Lohri & Maghi Mela" to "ലോഹ്രി & മാഘി മേള",
            "Jaisalmer Desert Festival" to "ജയ്സാൽമീർ മരുഭൂമി ഉത്സവം",
            "Goa Carnival" to "ഗോവ കാർണിവൽ",
            "Khajuraho Dance Festival" to "ഖജുരാഹോ നൃത്തോത്സവം",
            "Holi in Braj & Mathura" to "വ്രജത്തിലെയും മഥുരയിലെയും ഹോളി",
            "Vasant Utsav & Dol Jatra" to "വസന്തോത്സവം & ദോൽ യാത്ര",
            "Tulip Festival Srinagar" to "ശ്രീനഗർ ട്യൂലിപ് ഉത്സവം",
            "Bihu Celebration" to "ബിഹു ആഘോഷം",
            "Thrissur Pooram" to "തൃശ്ശൂർ പൂരം",
            "Rath Yatra Puri" to "പുരി രഥയാത്ര",
            "Hemis Festival Ladakh" to "ലഡാക്ക് ഹെമിസ് ഉത്സവം",
            "Nehru Trophy Boat Race" to "നെഹ്‌റു ട്രോഫി വള്ളംകളി",
            "Independence Day Parade" to "സ്വാതന്ത്ര്യദിന പരേഡ്",
            "Onam Celebration" to "ഓണാഘോഷം",
            "Ganesh Utsav & Visarjan" to "ഗണേശോത്സവവും നിമജ്ജനവും",
            "Ziro Music Festival" to "സിറോ സംഗീതോത്സവം",
            "Mysuru Dasara & Jumboo Savari" to "മൈസൂരു ദസറ & ജംബൂ സവാരി",
            "Durga Puja Pandal Parikrama" to "ദുർഗ്ഗാ പൂജ പന്തൽ പരിക്രമം",
            "Diwali & Dev Deepawali" to "ദീപാവലി & ദേവ് ദീപാവലി",
            "Pushkar Camel Fair" to "പുഷ്കർ ഒട്ടക മേള",
            "Hornbill Festival of Nagaland" to "നാഗാലാൻഡ് ഹോൺബിൽ ഫെസ്റ്റിവൽ",
            "Sunburn Electronic Festival" to "സൺബേൺ ഇലക്ട്രോണിക് ഫെസ്റ്റിവൽ",
            "Rann Utsav" to "റൺ ഉത്സവം",

            // Event Venues
            "Hotel Clarks Amer, Jaipur, Rajasthan" to "ഹോട്ടൽ ക്ലാർക്ക്സ് അമേർ, ജയ്പൂർ, രാജസ്ഥാൻ",
            "White Rann & Sabarmati Riverfront, Gujarat" to "വൈറ്റ് റൺ & സബർമതി റിവർഫ്രണ്ട്, ഗുജറാത്ത്",
            "Golden Temple & Heritage Streets, Amritsar" to "സുവർണ്ണ ക്ഷേത്രം, അമൃത്സർ",
            "Sam Sand Dunes, Jaisalmer, Rajasthan" to "സാം സാൻഡ് ഡ്യൂൺസ്, ജയ്സാൽമീർ, രാജസ്ഥാൻ",
            "Panaji, Margao & Miramar Beach, Goa" to "പനജി & മിരാമർ ബീച്ച്, ഗോവ",
            "Khajuraho Temples, Madhya Pradesh" to "ഖജുരാഹോ ക്ഷേത്രങ്ങൾ, മധ്യപ്രദേശ്",
            "Bankey Bihari Temple, Vrindavan & Mathura, UP" to "വൃന്ദാവനം & മഥുര, ഉത്തർപ്രദേശ്",
            "Shantiniketan & Heritage Kolkata, West Bengal" to "ശാന്തിനികേതൻ, പശ്ചിമ ബംഗാൾ",
            "Indira Gandhi Memorial Tulip Garden, Srinagar, J&K" to "ട്യൂലിപ് ഗാർഡൻ, ശ്രീനഗർ, ജമ്മു കശ്മീർ",
            "Brahmaputra Heritage Grounds, Guwahati, Assam" to "ഗുവാഹത്തി, അസം",
            "Vadakkumnathan Temple Grounds, Thrissur, Kerala" to "തേക്കിൻകാട് മൈതാനം, തൃശ്ശൂർ, കേരളം",
            "Jagannath Temple Grand Road, Puri, Odisha" to "ജഗന്നാഥ ക്ഷേത്ര ഗ്രാൻഡ് റോഡ്, പുരി, ഒഡീഷ",
            "Hemis Gompa, Leh, Ladakh" to "ഹെമിസ് ഗോംപ, ലേ, ലഡാക്ക്",
            "Punnamada Lake, Alappuzha (Alleppey), Kerala" to "പുന്നമടക്കായൽ, ആലപ്പുഴ, കേരളം",
            "Red Fort & Rajpath, Old Delhi" to "ചെങ്കോട്ട, ഡൽഹി",
            "Thrikkakara Temple & Alleppey Backwaters, Kerala" to "തൃക്കാക്കര & ആലപ്പുഴ, കേരളം",
            "Lalbaugcha Raja & Girgaon Chowpatty, Mumbai, Maharashtra" to "ലാൽബാഗ്ചാ രാജ, മുംബൈ, മഹാരാഷ്ട്ര",
            "Ziro Valley, Lower Subansiri, Arunachal Pradesh" to "സിറോ വാലി, അരുണാചൽ പ്രദേശ്",
            "Mysore Palace & Chamundi Hill, Mysuru, Karnataka" to "മൈസൂർ കൊട്ടാരം, കർണാടക",
            "Bagbazar & South Kolkata Pandals, West Bengal" to "കൊൽക്കത്ത പന്തലുകൾ, പശ്ചിമ ബംഗാൾ",
            "Ghats of Varanasi (Assi & Dashashwamedh), Uttar Pradesh" to "വാരാണസി ഘട്ടുകൾ, ഉത്തർപ്രദേശ്",
            "Pushkar Lake & Sand Dunes, Ajmer, Rajasthan" to "പുഷ്കർ തടാകം, രാജസ്ഥാൻ",
            "Naga Heritage Village, Kisama, Kohima, Nagaland" to "കിസാമ, കൊഹിമ, നാഗാലാൻഡ്",
            "Vagator & Vagator Beach, North Goa" to "വാഗത്തോർ ബീച്ച്, ഗോവ",
            "Dhordo Tent City, Great Rann of Kutch, Gujarat" to "ധോർഡോ ടെന്റ് സിറ്റി, കച്ച്, ഗുജറാത്ത്",

            // Event Categories
            "Cultural Fest" to "സാംസ്കാരികോത്സവം",
            "Art & Literature" to "കല & സാഹിത്യം",
            "Harvest & Heritage" to "വിളവെടുപ്പ് & പൈതൃകം",
            "Desert Carnival" to "മരുഭൂമി കാർണിവൽ",
            "Carnival & Street" to "കാർണിവൽ & തെരുവ്",
            "Classical Dance" to "ക്ലാസിക്കൽ നൃത്തം",
            "Festival of Colors" to "വർണ്ണങ്ങളുടെ ഉത്സവം",
            "Spring Festival" to "വസന്തോത്സവം",
            "Floral & Nature" to "പൂക്കളും പ്രകൃതിയും",
            "Spring & Folklore" to "വസന്തവും നാടോടിക്കലയും",
            "Temple Grandeur" to "ക്ഷേത്രോത്സവം",
            "Spiritual Chariot" to "രഥോത്സവം",
            "Monastic Culture" to "സന്യാസ സംസ്കാരം",
            "Water Sports" to "ജല കായികമേള",
            "National Pride" to "ദേശീയ അഭിമാനം",
            "Grand Harvest" to "വിളവെടുപ്പുത്സവം",
            "Music & Valley" to "സംഗീതവും താഴ്‌വരയും",
            "Royal Heritage" to "രാജകീയ പൈതൃകം",
            "Grand Devotion" to "ഭക്തിസാന്ദ്രമായ ആഘോഷം",
            "Festival of Lights" to "ദീപങ്ങളുടെ ഉത്സവം",
            "Folk & Livestock" to "നാടോടി & കന്നുകാലി മേള",
            "Tribal Culture" to "ഗോത്ര സംസ്കാരം",
            "EDM & Beach" to "സംഗീതവും കടൽത്തീരവും",
            "Desert Winter" to "മരുഭൂമിയിലെ ശീതകാലം",

            // Ticket Prices / Badges
            "Free Registration" to "സൗജന്യ രജിസ്ട്രേഷൻ",
            "Free Entry" to "സൗജന്യ പ്രവേശനം",
            "Free Access" to "സൗജന്യ പ്രവേശനം",
            "Free / Passes" to "സൗജന്യ പ്രവേശനം / പാസ്സ്",
            "VIP & Regular Passes" to "വിഐപി & സാധാരണ പാസുകൾ",
            "Details →" to "വിവരങ്ങൾ →",
            "View More" to "കൂടുതൽ കാണുക",
            "Popular Destinations" to "പ്രശസ്തമായ സ്ഥലങ്ങൾ",
            "Upcoming Events" to "വരാനിരിക്കുന്ന ഇവന്റുകൾ"
        ),

        // ── Hindi ("hi") ─────────────────────────────────────────────
        "hi" to mapOf(
            "Agartala" to "अगरतला",
            "Agra" to "आगरा",
            "Coorg" to "कूर्ग",
            "Goa" to "गोवा",
            "Hampi" to "हम्पी",
            "Himachal Pradesh" to "हिमाचल प्रदेश",
            "Kerala" to "केरल",
            "Ladakh" to "लद्दाख",
            "Madurai" to "मदुरै",
            "Ooty" to "ऊटी",
            "Rajasthan" to "राजस्थान",
            "Tamilnadu" to "तमिलनाडु",
            "Tripura, India" to "त्रिपुरा, भारत",
            "Uttar Pradesh, India" to "उत्तर प्रदेश, भारत",
            "Karnataka, India" to "कर्नाटक, भारत",
            "Panaji & Beaches, India" to "पणजी और समुद्र तट, भारत",
            "Manali & Shimla, India" to "मनाली और शिमला, भारत",
            "Munnar & Alleppey, India" to "मुन्नार और अल्лепपी, भारत",
            "Pangong & Leh, India" to "पैंगॉन्ग और लेह, भारत",
            "Tamil Nadu, India" to "तमिलनाडु, भारत",
            "Cultural Fest" to "सांस्कृतिक उत्सव",
            "Art & Literature" to "कला और साहित्य",
            "Harvest & Heritage" to "फसल और विरासत",
            "Desert Carnival" to "रेगिस्तानी कार्निवल",
            "Free Registration" to "निःशुल्क पंजीकरण",
            "Free Entry" to "निःशुल्क प्रवेश",
            "Free Access" to "निःशुल्क प्रवेश",
            "Details →" to "विवरण →",
            "Popular Destinations" to "लोकप्रिय स्थल",
            "Upcoming Events" to "आगामी कार्यक्रम"
        )
    )

    /**
     * Check if a translation is in built-in offline dictionary.
     */
    fun getOfflineTranslation(text: String, targetLang: String): String? {
        val dict = OFFLINE_DICTIONARY[targetLang] ?: return null
        val trimmed = text.trim()
        dict[trimmed]?.let { return it }

        // Also check with leading emoji stripped e.g. "📍 Mumbai, Maharashtra"
        if (trimmed.startsWith("📍")) {
            val stripped = trimmed.substring(1).trim()
            dict[stripped]?.let { return "📍 $it" }
        }
        if (trimmed.startsWith("📅")) {
            val stripped = trimmed.substring(1).trim()
            dict[stripped]?.let { return "📅 $it" }
        }

        return null
    }

    /**
     * Check if a translation is already cached in memory dictionary or SharedPreferences.
     */
    fun getCachedTranslation(context: Context, text: String, targetLang: String): String? {
        if (targetLang == "en" || text.isBlank()) return text
        
        // 1. Check built-in offline dictionary
        getOfflineTranslation(text, targetLang)?.let { return it }

        // 2. Check SharedPreferences cache
        val cacheKey = buildCacheKey(text, targetLang)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(cacheKey, null)
    }

    /**
     * Save a translation to SharedPreferences cache.
     */
    fun cacheTranslation(context: Context, text: String, targetLang: String, translatedText: String) {
        val cacheKey = buildCacheKey(text, targetLang)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(cacheKey, translatedText).apply()
    }

    /**
     * Fast synchronously non-blocking accessor: returns cached/offline translation immediately
     * if present; otherwise returns original text and launches a background coroutine in [scope]
     * to fetch and deliver the translated text via [onResult] on Dispatchers.Main.
     */
    fun getOrTranslate(
        context: Context,
        text: String,
        targetLang: String,
        scope: CoroutineScope,
        onResult: (String) -> Unit
    ): String {
        if (targetLang == "en" || text.isBlank()) {
            return text
        }

        // Fast path: cached or offline
        val cached = getCachedTranslation(context, text, targetLang)
        if (!cached.isNullOrBlank()) {
            return cached
        }

        // Slow path: fetch asynchronously and invoke callback on Main
        scope.launch(Dispatchers.IO) {
            val result = translateText(context, text, targetLang)
            result.onSuccess { translated ->
                withContext(Dispatchers.Main) {
                    onResult(translated)
                }
            }
        }

        return text
    }

    /**
     * Translates the given text to targetLang asynchronously.
     * Checks built-in dictionary first, then persistent cache, then falls back to Google Translate API.
     */
    suspend fun translateText(
        context: Context,
        text: String,
        targetLang: String,
        sourceLang: String = "en"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (text.isBlank() || targetLang == sourceLang || targetLang == "en") {
            return@withContext Result.success(text)
        }

        // 1. Check offline dictionary & disk cache
        val cached = getCachedTranslation(context, text, targetLang)
        if (!cached.isNullOrBlank()) {
            return@withContext Result.success(cached)
        }

        // Check if there is an emoji prefix
        var cleanText = text
        var prefix = ""
        if (text.startsWith("📍") || text.startsWith("📅") || text.startsWith("⭐")) {
            prefix = text.substring(0, 2) + " "
            cleanText = text.substring(2).trim()
        }

        // 2. Network call to translate endpoint
        try {
            val encodedQuery = URLEncoder.encode(cleanText, "UTF-8")
            val url = String.format(TRANSLATE_URL, targetLang, encodedQuery)

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android; Yatra App)")
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("HTTP error: ${response.code}"))
            }

            val responseBody = response.body?.string() ?: return@withContext Result.failure(Exception("Empty body"))
            val jsonElement = JsonParser.parseString(responseBody)

            if (!jsonElement.isJsonArray) {
                return@withContext Result.failure(Exception("Unexpected response format"))
            }

            val rootArray = jsonElement.asJsonArray
            if (rootArray.size() == 0 || !rootArray[0].isJsonArray) {
                return@withContext Result.failure(Exception("Invalid translation array"))
            }

            val segmentsArray = rootArray[0].asJsonArray
            val translatedSb = StringBuilder()

            for (segment in segmentsArray) {
                if (segment.isJsonArray && segment.asJsonArray.size() > 0) {
                    val translatedChunk = segment.asJsonArray[0]?.takeIf { !it.isJsonNull }?.asString
                    if (!translatedChunk.isNullOrEmpty()) {
                        translatedSb.append(translatedChunk)
                    }
                }
            }

            val finalTranslated = if (prefix.isNotEmpty()) "$prefix${translatedSb.toString()}" else translatedSb.toString()
            if (finalTranslated.isNotBlank()) {
                cacheTranslation(context, text, targetLang, finalTranslated)
                Result.success(finalTranslated)
            } else {
                Result.failure(Exception("Translation resulted in blank text"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Translation error for lang $targetLang: ${e.message}")
            Result.failure(e)
        }
    }

    private fun buildCacheKey(text: String, targetLang: String): String {
        return "trans_${targetLang}_${text.hashCode()}_${text.length}"
    }
}
