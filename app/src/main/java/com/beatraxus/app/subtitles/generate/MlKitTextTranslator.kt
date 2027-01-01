package com.beatraxus.app.subtitles.generate

import android.content.Context
import com.beatraxus.app.utils.RemoteNativeLib
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.Closeable
import java.util.Locale

/** Translates on the phone with Google ML Kit. A language pack is downloaded the first time it is needed. */
class MlKitTextTranslator(private val context: Context, private val targetCode: String) : TextTranslator, Closeable {

    private var translator: Translator? = null
    private val lock = Mutex()

    override suspend fun translate(lines: List<IndexedLine>, fromLanguageName: String?, toLanguageName: String): Map<Int, String> {
        val client = lock.withLock { translator ?: open(fromLanguageName).also { translator = it } }
        return try {
            lines.associate { it.index to client.translate(it.text).await() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GenerationException(GenerationException.Kind.SERVICE, "On-device translation failed: ${e.message}", e)
        }
    }

    private suspend fun open(fromLanguageName: String?): Translator {
        val source = WhisperLanguages.codeFor(fromLanguageName?.lowercase(Locale.ROOT))
            ?.let { TranslateLanguage.fromLanguageTag(it) }
        val target = WhisperLanguages.base(targetCode)?.let { TranslateLanguage.fromLanguageTag(it) }
        if (source == null || target == null) {
            throw GenerationException(
                GenerationException.Kind.NOT_CONFIGURED,
                "Offline translation does not support this language (spoken: ${fromLanguageName ?: "unknown"}). Choose Spoken language or Online."
            )
        }
        if (!RemoteNativeLib.TRANSLATE.ensure(context)) {
            throw GenerationException(
                GenerationException.Kind.NOT_CONFIGURED,
                "Could not download the offline translator. Connect to the internet once and try again."
            )
        }
        val client = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
        )
        try {
            client.downloadModelIfNeeded().await()
        } catch (e: CancellationException) {
            client.close()
            throw e
        } catch (e: Exception) {
            client.close()
            throw GenerationException(
                GenerationException.Kind.NOT_CONFIGURED,
                "Could not download the translation language pack. Connect to the internet once and try again.", e
            )
        }
        return client
    }

    override fun close() {
        translator?.close()
        translator = null
    }
}
