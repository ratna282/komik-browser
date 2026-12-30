package com.rafiramadhan.komikbrowser.browser

data class FindInPageState(
    val open: Boolean = false,
    val query: String = "",
    val current: Int = 0,
    val total: Int = 0,
    val searched: Boolean = false,
) {
    val status: String
        get() = when {
            query.isBlank() -> ""
            !searched -> ""
            total <= 0 -> FindInPageModel.NOT_FOUND
            else -> "$current/$total"
        }
}

object FindInPageModel {
    const val NOT_FOUND = "Tidak ditemukan"

    fun updateResult(state: FindInPageState, activeMatchOrdinal: Int, numberOfMatches: Int): FindInPageState {
        val total = numberOfMatches.coerceAtLeast(0)
        val current = if (total <= 0) 0 else activeMatchOrdinal.coerceIn(1, total)
        return state.copy(current = current, total = total, searched = true)
    }

    fun searchQuery(state: FindInPageState, query: String): FindInPageState =
        state.copy(query = query, current = 0, total = 0, searched = false)

    fun nextIndex(current: Int, total: Int, forward: Boolean): Int {
        if (total <= 0) return 0
        if (current !in 1..total) return if (forward) 1 else total
        return if (forward) (current % total) + 1 else ((current + total - 2) % total) + 1
    }

    fun compile(regex: String?): String {
        val value = regex?.trim().orEmpty()
        return "(function(){try{window.__kbFind=window.__kbFind||{last:''};" +
            "var q=window.__kbFind.last;if(q.length>0){window.getSelection().removeAllRanges();}" +
            "return true;}catch(e){return false;}})()"
    }

    fun findScript(query: String, forward: Boolean): String {
        val escaped = "\"" + query.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "") + "\""
        return "(function(){try{var q=$escaped;window.__kbFind=window.__kbFind||{};" +
            "window.__kbFind.last=q;window.getSelection().removeAllRanges();" +
            "var r=window.find(q,false,${!forward},true,false,true,false);return r===true;}catch(e){return false;}})()"
    }

    fun clearScript(): String =
        "(function(){try{window.getSelection().removeAllRanges();return true;}catch(e){return false;}})()"
}
