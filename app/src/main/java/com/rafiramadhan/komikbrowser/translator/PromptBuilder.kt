package com.rafiramadhan.komikbrowser.translator

object PromptBuilder {
    fun systemPrompt(targetLanguage: String, styleInstruction: String): String {
        val base = "Kamu penerjemah komik. Terjemahkan semua teks ke $targetLanguage. " +
            "Pertahankan nama karakter. Jawab HANYA sesuai format yang diminta."
        val style = styleInstruction.trim()
        return if (style.isEmpty()) base else "$base Gaya tambahan dari pengguna: $style."
    }

    fun textUserPrompt(text: String): String =
        "Terjemahkan teks komik berikut. Balas hanya hasil terjemahan tanpa penjelasan.\n\n$text"

    fun imageUserPrompt(imageWidth: Int, imageHeight: Int): String =
        "Terjemahkan semua teks pada gambar komik ini.\n" +
            "Balas HANYA dengan JSON valid berbentuk:\n" +
            "{\"blocks\":[{\"x1\":int,\"y1\":int,\"x2\":int,\"y2\":int,\"original\":\"...\",\"translated\":\"...\"}]}\n" +
            "Koordinat x1,y1,x2,y2 adalah bilangan bulat 0-1000 relatif terhadap gambar, " +
            "dengan lebar=$imageWidth dan tinggi=$imageHeight.\n" +
            "Syarat: x1<x2, y1<y2, semua koordinat dalam rentang 0-1000, " +
            "original adalah teks asli, translated adalah terjemahan. " +
            "Lewati bubble tanpa teks."
}
