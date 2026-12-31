package com.rafiramadhan.komikbrowser.translator

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
 *
 * Bila [scope] tersedia (viewModelScope), setiap sesi dipantau agar hasil yang
 * selesai di latar langsung diterapkan ke WebView tab-nya lewat [domApplier],
 * atau ditandai [TabTranslationSession.pendingDomApply] sampai tab kembali tampil.
 */
class TranslationSessionManager(
    private val scope: CoroutineScope? = null,
    private val factory: (String) -> PageTranslationController,
) {
    private val sessions = linkedMapOf<String, TabTranslationSession>()
    private val watchers = mutableMapOf<String, Job>()
    private var activeTabId: String? = null
    @Volatile private var domApplier: ((tabId: String, script: String) -> Boolean)? = null

    @Synchronized
    fun sessionFor(tabId: String?): TabTranslationSession {
        val id = tabId ?: DEFAULT_TAB_ID
        return sessions.getOrPut(id) {
            TabTranslationSession(id, factory(id)).also { created ->
                startWatcher(created)
            }
        }
    }

    private fun startWatcher(session: TabTranslationSession) {
        val watchScope = scope ?: return
        watchers[session.tabId] = watchScope.launch {
            session.controller.state.collect { applyState(session) }
        }
    }

    /** Daftarkan jembatan DOM dari BrowserScreen (pool WebView); null saat UI dilepas. */
    @Synchronized
    fun setDomApplier(applier: ((tabId: String, script: String) -> Boolean)?) {
        domApplier = applier
        if (applier != null) {
            sessions.values.forEach { session ->
                applyState(session)
            }
        }
    }

    private fun applyState(session: TabTranslationSession) {
        val applier = domApplier ?: return
        val state = session.controller.state.value
        var appliedSomething = false
        val translations = state.translations
        if (translations != null && !state.applied) {
            val filled = MutableList<String?>(state.textBlocks.size) { null }
            translations.forEach { item ->
                if (item.index in filled.indices) filled[item.index] = item.translated
            }
            if (applier(session.tabId, PageScripts.applyTranslationsScript(filled))) {
                session.controller.markApplied()
                appliedSomething = true
            } else {
                session.pendingDomApply = true
            }
        }
        if (!state.peekOriginal) {
            val overlays = state.imageItems
                .filter { it.status == ImageItemStatus.DONE }
                .map { item -> PageImageOverlay(item.image.src, item.blocks, item.index, item.image.key) }
            if (overlays.isNotEmpty()) {
                if (applier(session.tabId, PageScripts.applyImageOverlayScript(overlays))) {
                    appliedSomething = true
                } else {
                    session.pendingDomApply = true
                }
            }
        }
        if (appliedSomething && session.pendingDomApply) {
            val stillPending = (state.translations != null && !session.controller.state.value.applied) ||
                state.imageItems.any { it.status == ImageItemStatus.DONE }
            if (!stillPending) session.pendingDomApply = false
        }
    }

    @Synchronized
    fun onTabActivated(tabId: String?) {
        if (tabId == null || tabId == activeTabId) return
        // Pindah tab TIDAK menjeda job latar: hanya membatasi worker gambar menjadi 1
        // dan menandai tab sebagai latar. Jeda total hanya saat aplikasi ke background.
        sessions[activeTabId]?.controller?.apply {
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
        watchers.remove(tabId)?.cancel()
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
        watchers.values.forEach { it.cancel() }
        watchers.clear()
        sessions.values.forEach { it.controller.close() }
        sessions.clear()
        activeTabId = null
    }

    companion object {
        const val DEFAULT_TAB_ID = "__default__"
    }
}
