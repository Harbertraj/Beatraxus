package com.beatraxus.app.subtitles.generate

/** The online service: Groq's OpenAI-style endpoints, used with the viewer's own key. */
object GroqConfig {
    const val KEYS_URL = "https://console.groq.com/keys"
    const val SPEECH_ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"

    /** In order of preference. Limits are counted per model, so the second takes over when the first is used up. */
    const val SPEECH_MODELS = "whisper-large-v3-turbo,whisper-large-v3"
    const val CHAT_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"

    /** In order of preference. The second takes over when the first has used up its free tokens. */
    val CHAT_MODELS = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b")

    /** A translation model with another one behind it is not waited for longer than this. */
    const val SWITCH_AFTER_WAIT_MS = 60_000L

    /** Free plans also count requests per day, so each request carries a full minute of audio. */
    const val CHUNK_MS = 60_000L
}
