package loci.ai

/** An OpenAI-compatible chat-completions endpoint. The user supplies their own key at runtime. */
data class ProviderConfig(val name: String, val baseUrl: String, val model: String)

object Providers {
    // Model ids change often: verify they are still free-tier at integration time; the user can override `model`.
    val GROQ = ProviderConfig("Groq", "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile")
    val GEMINI = ProviderConfig("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "gemini-2.5-flash")
    val ALL = listOf(GROQ, GEMINI)
}
