package com.betterpvp.soulenergy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TripwireDupeTest {
    static final String ON = "a: false\nunsupported-settings:\n  skip-tripwire-hook-placement-validation: true\n  z: false\n";

    @Test void turnsOnOnlyThatSetting() {
        assertEquals(ON, TripwireDupe.patch(ON.replace("validation: true", "validation: false")));
        assertEquals(ON, TripwireDupe.patch(ON));
        assertEquals(ON, TripwireDupe.patch("a: false\nunsupported-settings:\n  z: false\n"));
        assertEquals("a: 1\n", TripwireDupe.patch("a: 1\n"));
    }
}
