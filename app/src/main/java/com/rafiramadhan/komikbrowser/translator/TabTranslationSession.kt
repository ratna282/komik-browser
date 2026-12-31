package com.rafiramadhan.komikbrowser.translator

/** Satu sesi terjemahan milik satu tab; tidak berbagi state dengan tab lain. */
class TabTranslationSession(
    val tabId: String,
    val controller: PageTranslationController,
) {
    @Volatile var lastUrl: String? = null
    @Volatile var lastCollectTabId: String? = null
    /** True bila hasil terjemahan selesai di latar dan menunggu DOM tab ini siap. */
    @Volatile var pendingDomApply: Boolean = false
}

/**
 * Pemilik sesi terjemahan per tabId. Tab aktif mendapat prioritas penuh,
 * tab latar belakang dibatasi 1 worker gambar dan dijeda lewat lifecycle hook.
 */
class TranslationSessionManager(
    private val factory: (String) -> PageTranslationController,
) {
    private val sessions = linkedMapOf<String, TabTranslationSession>()
    private var activeTabId: String? = null

    @Synchronized
    fun sessionFor(tabId: String?): TabTranslationSession {
        val id = tabId ?: DEFAULT_TAB_ID
        return sessions.getOrPut(id) { TabTranslationSession(id, factory(id)) }
    }

    @Synchronized
    fun onTabActivated(tabId: String?) {
        if (tabId == null || tabId == activeTabId) return
        sessions[activeTabId]?.controller?.apply {
            pauseBackground()
            setTabActive(false)
        }
        activeTabId = tabId
        val session = sessionFor(tabId)
        session.controller.setTabActive(true)
        session.controller.resumeBackground()
    }

    /** Lifecycle onStop: seluruh tab dijeda, tab aktif tidak diproses di latar belakang. */
    @Synchronized
    fun onAppBackground() {
        sessions.values.forEach { it.controller.pauseBackground() }
    }

    /** Lifecycle onStart: hanya tab aktif yang dilanjutkan; tab lain tetap latar belakang. */
    @Synchronized
    fun onAppForeground() {
        val active = activeTabId ?: return
        sessions[active]?.controller?.resumeBackground()
    }

    @Synchronized
    fun isPaused(session: TabTranslationSession): Boolean = session.tabId != activeTabId

    @Synchronized
    fun onTabClosed(tabId: String) {
        val removed = sessions.remove(tabId) ?: return
        removed.controller.close()
        if (activeTabId == tabId) activeTabId = null
    }

    /** True bila tab masih memiliki job terjemahan teks/gambar yang berjalan. */
    @Synchronized
    fun isTranslating(tabId: String): Boolean {
        val session = sessions[tabId] ?: return false
        val state = session.controller.state.value
        return state.isLoading || state.imageBatchRunning
    }

    @Synchronized
    fun translatingTabIds(): Set<String> = sessions.values.filter { session ->
        val state = session.controller.state.value
        state.isLoading || state.imageBatchRunning
    }.map { it.tabId }.toSet()

    @Synchronized
    fun activeTabId(): String? = activeTabId

    @Synchronized
    fun size(): Int = sessions.size

    @Synchronized
    fun sessionIds(): Set<String> = sessions.keys.toSet()

    @Synchronized
    fun closeAll() {
        sessions.values.forEach { it.controller.close() }
        sessions.clear()
        activeTabId = null
    }

    companion object {
        const val DEFAULT_TAB_ID = "__default__"
    }
}
