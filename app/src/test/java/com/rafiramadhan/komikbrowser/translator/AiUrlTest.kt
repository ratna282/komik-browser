package com.rafiramadhan.komikbrowser.translator

import org.junit.Assert.assertEquals
import org.junit.Test

class AiUrlTest {
    @Test fun chatUrlStripsTrailingSlashesAndAppendsEndpoint() {
        assertEquals(
            "http://192.168.2.1:20130/v1/chat/completions",
            AiUrl.chatCompletionsUrl("http://192.168.2.1:20130/v1/"),
        )
        assertEquals(
            "http://192.168.2.1:20130/v1/chat/completions",
            AiUrl.chatCompletionsUrl("  http://192.168.2.1:20130/v1  "),
        )
    }

    @Test fun chatUrlDoesNotDuplicateExistingEndpoint() {
        assertEquals("http://h/v1/chat/completions", AiUrl.chatCompletionsUrl("http://h/v1/chat/completions"))
        assertEquals("http://h/v1/chat/completions", AiUrl.chatCompletionsUrl("http://h/v1/chat/completions/"))
    }

    @Test fun modelsUrlStripsTrailingSlashAndAppendsModels() {
        assertEquals("http://h/v1/models", AiUrl.modelsUrl("http://h/v1"))
        assertEquals("http://h/v1/models", AiUrl.modelsUrl("http://h/v1/"))
    }
}
