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

    fun pageTextSystemPrompt(targetLanguage: String, styleInstruction: String): String {
        val base = "Kamu penerjemah halaman web. Terjemahkan setiap teks ke $targetLanguage. " +
            "Pertahankan nama karakter dan istilah yang tidak perlu diterjemahkan. " +
            "Jawab HANYA dengan JSON valid."
        val style = styleInstruction.trim()
        return if (style.isEmpty()) base else "$base Gaya tambahan dari pengguna: $style."
    }

    fun pageTextUserPrompt(blocks: List<String>, context: List<String> = emptyList()): String = buildString {
        append("Terjemahkan teks halaman web berikut. Setiap teks punya id.\n")
        append("Balas HANYA dengan JSON valid berbentuk: {\"translations\":[{\"id\":0,\"text\":\"...\"}]}\n")
        append("Sertakan semua id. Jangan menambah penjelasan.\n")
        if (context.isNotEmpty()) {
            append("\nKonteks sebelum ini (hanya untuk kesinambungan, JANGAN diterjemahkan ulang):\n")
            context.takeLast(2).forEach { line -> append("- ").append(line).append("\n") }
        }
        append("\n")
        blocks.forEachIndexed { index, block ->
            append("[").append(index).append("] ").append(block).append("\n")
        }
    }

    fun imageTextSystemPrompt(targetLanguage: String, styleInstruction: String): String {
        val base = "Kamu pendeteksi dan penerjemah teks komik. Temukan semua teks pada gambar " +
            "dan terjemahkan ke $targetLanguage. Pertahankan nama karakter. Jawab HANYA dengan JSON valid."
        val style = styleInstruction.trim()
        return if (style.isEmpty()) base else "$base Gaya tambahan dari pengguna: $style."
    }

    fun imageTextPrompt(imageWidth: Int, imageHeight: Int): String =
        "Temukan semua teks pada potongan gambar komik ini dan terjemahkan.\n" +
            "Balas HANYA dengan JSON valid berbentuk:\n" +
            "{\"hasText\":true,\"blocks\":[{\"x1\":int,\"y1\":int,\"x2\":int,\"y2\":int,\"original\":\"...\",\"translated\":\"...\"}]}\n" +
            "Jika tidak ada teks sama sekali, balas {\"hasText\":false,\"blocks\":[]}.\n" +
            "Koordinat x1,y1,x2,y2 adalah bilangan bulat 0-1000 relatif terhadap gambar, " +
            "dengan lebar=$imageWidth dan tinggi=$imageHeight.\n" +
            "Syarat: x1<x2, y1<y2, semua koordinat dalam rentang 0-1000, " +
            "original teks asli, translated terjemahan. Lewati bubble tanpa teks."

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
