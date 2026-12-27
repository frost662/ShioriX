package app.shiorix.mobile.ai

/** A small translation model in GGUF format, downloaded from Hugging Face. */
data class AiModel(
    val id: String,
    val title: String,
    val languages: String,
    val fileName: String,
    val url: String,
    /** Approximate size from the download page. A download counts as complete within 5% of it. */
    val sizeBytes: Long,
    val license: String,
    val recommended: Boolean = false,
)

object AiModels {
    private const val CAT_REPO = "https://huggingface.co/mradermacher/CAT-Translate-1.4b-GGUF/resolve/main/"

    val all: List<AiModel> = listOf(
        cat("IQ4_XS", 818_000_000L),
        cat("Q2_K", 630_000_000L),
        cat("Q3_K_S", 715_000_000L),
        cat("Q3_K_M", 765_000_000L),
        cat("Q3_K_L", 796_000_000L),
        cat("Q4_K_S", 879_000_000L),
        cat("Q4_K_M", 931_000_000L, recommended = true),
        cat("Q5_K_S", 1_010_000_000L),
        cat("Q5_K_M", 1_060_000_000L),
        cat("Q6_K", 1_220_000_000L),
        cat("Q8_0", 1_500_000_000L),
        cat("f16", 2_820_000_000L),
    )

    fun find(id: String?): AiModel? = all.firstOrNull { it.id == id }

    private fun cat(quant: String, sizeBytes: Long, recommended: Boolean = false): AiModel {
        val file = "CAT-Translate-1.4b.$quant.gguf"
        return AiModel(
            id = "cat-$quant",
            title = "CAT-Translate 1.4B ($quant)",
            languages = "Japanese to English",
            fileName = file,
            url = CAT_REPO + file,
            sizeBytes = sizeBytes,
            license = "MIT",
            recommended = recommended,
        )
    }
}
