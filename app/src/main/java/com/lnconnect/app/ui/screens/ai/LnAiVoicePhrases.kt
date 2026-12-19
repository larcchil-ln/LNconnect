package com.lnconnect.app.ui.screens.ai

/**
 * Kalimat pendek yang diucapkan Leo agar terasa responsif seperti manusia:
 * [acks] saat dipanggil ("Hei Leo"), [fillers] saat jawaban belum siap.
 * Hanya tersedia untuk bahasa yang daftarnya ada di sini; bahasa lain tidak memakai kalimat pengisi.
 */
object LnAiVoicePhrases {
    private fun base(languageTag: String) = languageTag.substringBefore('-').lowercase()

    fun acks(languageTag: String): List<String> = when (base(languageTag)) {
        "id" -> listOf("Iya?", "Hm, iya?", "Ya, kenapa?", "Iya, aku dengerin.", "Hm? Iya?", "Ooh, iya?")
        "en" -> listOf("Yeah?", "Yes?", "I'm listening.", "Mm-hm?")
        else -> emptyList()
    }

    fun fillers(languageTag: String): List<String> = when (base(languageTag)) {
        // Pendek & seperti orang berpikir; sengaja bukan "tunggu sebentar ya" supaya tidak terasa seperti call center.
        "id" -> listOf("Emm...", "Ehmm...", "Hmm, oke...", "Ooh, hmm...", "Emm, iya...", "Hmmm...", "Oh, emm...")
        "en" -> listOf("Umm...", "Hmm...", "Oh, hmm...", "Ahh, okay...", "Let's see...")
        else -> emptyList()
    }

    /** Pilih satu kalimat acak yang berbeda dari [last] bila memungkinkan. */
    fun pick(options: List<String>, last: String?): String? {
        if (options.isEmpty()) return null
        val pool = options.filter { it != last }.ifEmpty { options }
        return pool.random()
    }
}
