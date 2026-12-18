package com.betterpvp.soulenergy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VerityTest {
    @Test void readsPlainAndOpenAiReplies() {
        assertEquals("Hi there", Verity.freeText("  Hi there\n"));
        assertEquals("Hi", Verity.freeText("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"Hi\"}}]}"));
        assertThrows(IllegalStateException.class, () -> Verity.freeText("{\"success\":false}"));
    }
}
