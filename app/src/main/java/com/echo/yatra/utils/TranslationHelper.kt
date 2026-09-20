package com.echo.yatra.utils

import android.content.Context
import android.util.Log
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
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
     * Check if a translation is already cached in SharedPreferences.
     */
    fun getCachedTranslation(context: Context, text: String, targetLang: String): String? {
        if (targetLang == "en" || text.isBlank()) return text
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
     * Translates the given text (or HTML string) to targetLang asynchronously.
     * Checks persistent cache first, falls back to Google Translate API.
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

        // 1. Fast path: check disk cache
        val cached = getCachedTranslation(context, text, targetLang)
        if (!cached.isNullOrBlank()) {
            return@withContext Result.success(cached)
        }

        // 2. Network call to translate endpoint
        try {
            val encodedQuery = URLEncoder.encode(text, "UTF-8")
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

            val finalTranslated = translatedSb.toString()
            if (finalTranslated.isNotBlank()) {
                cacheTranslation(context, text, targetLang, finalTranslated)
                Result.success(finalTranslated)
            } else {
                Result.failure(Exception("Translation resulted in blank text"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Translation error for lang $targetLang", e)
            Result.failure(e)
        }
    }

    private fun buildCacheKey(text: String, targetLang: String): String {
        return "trans_${targetLang}_${text.hashCode()}_${text.length}"
    }
}
