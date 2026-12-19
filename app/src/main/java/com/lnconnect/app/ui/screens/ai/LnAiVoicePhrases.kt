package com.lnconnect.app.ui.screens.ai

/**
 * Kalimat pendek yang diucapkan Nana agar terasa responsif seperti manusia:
 * [acks] saat dipanggil ("Hei Nana"), [fillers] saat jawaban belum siap.
 * Hanya tersedia untuk bahasa yang daftarnya ada di sini; bahasa lain tidak memakai kalimat pengisi.
 */
object LnAiVoicePhrases {
    private fun base(languageTag: String) = languageTag.substringBefore('-').lowercase()

    fun acks(languageTag: String): List<String> = when (base(languageTag)) {
        "id" -> listOf("Iya?", "Ya, kenapa?", "Hm, iya?", "Iya, aku dengerin.", "Ya?")
        "en" -> listOf("Yeah?", "Yes?", "I'm listening.", "Mm-hm?")
        else -> emptyList()
    }

    fun fillers(languageTag: String): List<String> = when (base(languageTag)) {
        "id" -> listOf("Hmm, bentar ya.", "Oke, sebentar ya.", "Hmm, coba aku pikir dulu.", "Oke, coba aku lihat dulu.")
        "en" -> listOf("Hmm, one sec.", "Okay, let me think.", "Let me check that.")
        else -> emptyList()
    }

    /** Pilih satu kalimat acak yang berbeda dari [last] bila memungkinkan. */
    fun pick(options: List<String>, last: String?): String? {
        if (options.isEmpty()) return null
        val pool = options.filter { it != last }.ifEmpty { options }
        return pool.random()
    }
}
