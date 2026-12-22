package loci.ai

/** An OpenAI-compatible chat-completions endpoint. The user supplies their own key at runtime. */
data class ProviderConfig(val name: String, val baseUrl: String, val model: String, val backup: String? = null)

object Providers {
    // Providers retire model ids without notice (HTTP 404), so each one has a backup. Both answered a free key on 2026-12-22.
    val GROQ = ProviderConfig("Groq", "https://api.groq.com/openai/v1/chat/completions", "openai/gpt-oss-120b", "openai/gpt-oss-20b")
    val GEMINI = ProviderConfig("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite")

    /** Groq keys start with "gsk_", so nobody has to say whose key it is. */
    fun forKey(key: String) = if (key.trim().startsWith("gsk_")) GROQ else GEMINI
}
