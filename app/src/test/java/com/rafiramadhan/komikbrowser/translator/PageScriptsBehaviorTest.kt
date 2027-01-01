package com.rafiramadhan.komikbrowser.translator

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * Menjalankan skrip JS asli (PageScripts) terhadap DOM nyata via Node + jsdom.
 * Dilewati bila Node/jsdom tidak tersedia di mesin pengembang/CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageScriptsBehaviorTest {
    @Test fun realDomBehaviorMatchesNextChapterContract() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/test/js/page-scripts-behavior.mjs").exists() }
            ?: File("").absoluteFile
        val harness = File(root, "app/src/test/js/page-scripts-behavior.mjs")
        val nodeModules = File(root, "node_modules/jsdom")
        assumeTrue("harness missing", harness.exists())
        assumeTrue("jsdom not installed (npm install)", nodeModules.exists())

        val scripts = JSONObject()
        val translations = (0 until 40).map { "T$it" }
        scripts.put("apply", PageScripts.applyTranslationsScript(translations))
        scripts.put("restore", PageScripts.restoreTextScript())
        scripts.put("scanResetAuto", PageScripts.scanTextScript(reset = true, autoScope = true, manual = false))
        scripts.put("scanIncrAuto", PageScripts.scanTextScript(reset = false, autoScope = true, manual = false))
        scripts.put(
            "scanResetAttrs",
            PageScripts.scanTextScript(reset = true, includeAttrs = true, includeTitle = true, autoScope = true, manual = false),
        )
        scripts.put(
            "scanIncrAttrs",
            PageScripts.scanTextScript(reset = false, includeAttrs = true, includeTitle = true, autoScope = true, manual = false),
        )
        scripts.put("scanResetManual", PageScripts.scanTextScript(reset = true, autoScope = false, manual = true))
        scripts.put("scanIncrManual", PageScripts.scanTextScript(reset = false, autoScope = false, manual = true))

        val tmp = Files.createTempFile("kb-js-scripts", ".json").toFile()
        try {
            tmp.writeText(JSONObject().put("scripts", scripts).toString())
            val proc = ProcessBuilder("node", harness.absolutePath, tmp.absolutePath)
                .directory(root)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().readText()
            val finished = proc.waitFor(60, TimeUnit.SECONDS)
            if (!finished) proc.destroyForcibly()
            assertEquals("JS behavior failures:\n$output", 0, if (finished) proc.exitValue() else -1)
        } finally {
            tmp.delete()
        }
    }
}
