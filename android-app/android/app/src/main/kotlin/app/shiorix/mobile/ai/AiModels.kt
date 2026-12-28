package app.shiorix.mobile.ai

/** One downloadable quantization of a model. */
data class AiModel(
    val id: String,
    val family: String,
    val quant: String,
    val title: String,
    val languages: String,
    val fileName: String,
    val url: String,
    /** Approximate size from the download page. A download counts as complete within 5% of it. */
    val sizeBytes: Long,
    val license: String,
    val recommended: Boolean = false,
)

/** A model with its quantizations, shown as one entry with a drop-down. */
data class AiFamily(
    val id: String,
    val title: String,
    val languages: String,
    val license: String,
    val models: List<AiModel>,
)

object AiModels {
    private const val CAT_REPO = "https://huggingface.co/mradermacher/CAT-Translate-1.4b-GGUF/resolve/main/"

    private val cat = family(
        id = "cat",
        title = "CAT-Translate 1.4B",
        languages = "Japanese to English",
        license = "MIT",
        repo = CAT_REPO,
        prefix = "CAT-Translate-1.4b",
        recommended = "Q4_K_M",
        quants = listOf(
            "IQ4_XS" to 818_000_000L,
            "Q2_K" to 630_000_000L,
            "Q3_K_S" to 715_000_000L,
            "Q3_K_M" to 765_000_000L,
            "Q3_K_L" to 796_000_000L,
            "Q4_K_S" to 879_000_000L,
            "Q4_K_M" to 931_000_000L,
            "Q5_K_S" to 1_010_000_000L,
            "Q5_K_M" to 1_060_000_000L,
            "Q6_K" to 1_220_000_000L,
            "Q8_0" to 1_500_000_000L,
            "f16" to 2_820_000_000L,
        ),
    )

    private val index = family(
        id = "index",
        title = "Index-Translate 2B",
        languages = "150 languages",
        license = "Apache-2.0",
        repo = "https://huggingface.co/IndexTeam/Index-Translate-2B-GGUF/resolve/main/",
        prefix = "Index-Translate-2B",
        recommended = "Q4_K_M",
        quants = listOf(
            "IQ4_XS" to 1_230_000_000L,
            "Q2_K" to 990_000_000L,
            "Q3_K_S" to 1_050_000_000L,
            "Q3_K_M" to 1_130_000_000L,
            "Q3_K_L" to 1_200_000_000L,
            "Q4_K_S" to 1_250_000_000L,
            "Q4_K_M" to 1_310_000_000L,
            "Q5_K_S" to 1_420_000_000L,
            "Q5_K_M" to 1_450_000_000L,
            "Q6_K" to 1_610_000_000L,
            "Q8_0" to 2_080_000_000L,
            "f16" to 3_900_000_000L,
        ),
    )

    // Community GGUF conversion of naver-hyperclovax's model. The original repo is gated; this copy is not.
    private val hyperclovax = family(
        id = "hyperclovax",
        title = "HyperCLOVAX SEED 1.5B",
        languages = "Korean and English",
        license = "HyperCLOVAX SEED license",
        repo = "https://huggingface.co/mradermacher/HyperCLOVAX-SEED-Text-Instruct-1.5B-hf-GGUF/resolve/main/",
        prefix = "HyperCLOVAX-SEED-Text-Instruct-1.5B-hf",
        recommended = "Q4_K_M",
        quants = listOf(
            "IQ4_XS" to 919_000_000L,
            "Q2_K" to 687_000_000L,
            "Q3_K_S" to 774_000_000L,
            "Q3_K_M" to 843_000_000L,
            "Q3_K_L" to 904_000_000L,
            "Q4_K_S" to 961_000_000L,
            "Q4_K_M" to 1_010_000_000L,
            "Q5_K_S" to 1_120_000_000L,
            "Q5_K_M" to 1_150_000_000L,
            "Q6_K" to 1_310_000_000L,
            "Q8_0" to 1_690_000_000L,
            "f16" to 3_180_000_000L,
        ),
    )

    // Preferred Networks' GGUF files use dashes ("plamo-3-translate-0.8b-Q4_K_M.gguf"), not dots.
    private val plamo = family(
        id = "plamo",
        title = "PLaMo 3 Translate 0.8B",
        languages = "52 languages",
        license = "PLaMo Community License",
        repo = "https://huggingface.co/pfnet/plamo-3-translate-0.8b-GGUF/resolve/main/",
        prefix = "plamo-3-translate-0.8b",
        separator = "-",
        recommended = "Q4_K_M",
        quants = listOf(
            "Q2_K" to 410_000_000L,
            "Q3_K_M" to 486_000_000L,
            "Q4_0" to 548_000_000L,
            "Q4_K_M" to 573_000_000L,
        ),
    )

    // A separate community upload of a smaller CAT-Translate. The page does not state a licence.
    private val cat08 = family(
        id = "cat08",
        title = "CAT-Translate 0.8B",
        languages = "Japanese to English",
        license = "Not stated on the page",
        repo = "https://huggingface.co/aoiandroid/cat-translate-0.8b-gguf-q4km/resolve/main/",
        prefix = "CAT-Translate-0.8b",
        recommended = "Q4_K_M",
        quants = listOf(
            "Q4_K_M" to 528_000_000L,
        ),
    )

    // LiquidAI's small English-Japanese translation model. Needs a llama.cpp build that supports the LFM2 architecture.
    private val lfm2Enjp = family(
        id = "lfm2-enjp",
        title = "LFM2 350M ENJP-MT",
        languages = "English and Japanese",
        license = "LFM 1.0 license",
        repo = "https://huggingface.co/LiquidAI/LFM2-350M-ENJP-MT-GGUF/resolve/main/",
        prefix = "LFM2-350M-ENJP-MT",
        separator = "-",
        recommended = "Q4_K_M",
        quants = listOf(
            "Q4_0" to 219_000_000L,
            "Q4_K_M" to 229_000_000L,
            "Q5_K_M" to 260_000_000L,
            "Q6_K" to 293_000_000L,
            "Q8_0" to 379_000_000L,
            "F16" to 711_000_000L,
            "F32" to 1_420_000_000L,
        ),
    )

    // Zhiyi's file "zhiyi-mt-v5-1226-Q4_K_M-pos.gguf" is a second build next to the plain Q4_K_M one.
    private val zhiyi = family(
        id = "zhiyi",
        title = "Zhiyi IME Translator 0.5B",
        languages = "9 languages",
        license = "Apache-2.0",
        repo = "https://huggingface.co/zhiyi-ime/zhiyi-ime-translator-0.5B/resolve/main/",
        prefix = "zhiyi-mt-v5-1226",
        separator = "-",
        recommended = "Q4_K_M",
        quants = listOf(
            "Q4_K_M" to 322_000_000L,
            "Q4_K_M-pos" to 332_000_000L,
        ),
    )

    val families: List<AiFamily> = listOf(cat, index, hyperclovax, plamo, cat08, lfm2Enjp, zhiyi)

    val all: List<AiModel> = families.flatMap { it.models }

    fun find(id: String?): AiModel? = all.firstOrNull { it.id == id }

    private fun family(
        id: String,
        title: String,
        languages: String,
        license: String,
        repo: String,
        prefix: String,
        recommended: String,
        quants: List<Pair<String, Long>>,
        separator: String = ".",
    ): AiFamily {
        val models = quants.map { (quant, size) ->
            val file = "$prefix$separator$quant.gguf"
            AiModel(
                id = "$id-$quant",
                family = id,
                quant = quant,
                title = "$title ($quant)",
                languages = languages,
                fileName = file,
                url = repo + file,
                sizeBytes = size,
                license = license,
                recommended = quant == recommended,
            )
        }
        return AiFamily(id, title, languages, license, models)
    }
}
