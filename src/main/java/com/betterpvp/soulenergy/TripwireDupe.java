package com.betterpvp.soulenergy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Turns on Paper's own tripwire-dupe switch. Paper reads the file before plugins load, so a change needs one more restart. */
final class TripwireDupe {
    private static final String KEY = "skip-tripwire-hook-placement-validation";

    private TripwireDupe() { }

    static void enable(SoulEnergy pl) {
        Path file = Path.of("config", "paper-global.yml");
        try {
            String old = Files.readString(file), now = patch(old);
            if (!now.contains(KEY + ": true")) pl.getLogger().warning("Could not find where to enable tripwire duping in " + file);
            else if (now.equals(old)) pl.getLogger().info("Tripwire duping is on.");
            else {
                Files.writeString(file, now);
                pl.getLogger().warning("Tripwire duping was just enabled in " + file + ". RESTART THE SERVER ONCE MORE for it to work.");
            }
        } catch (IOException e) {
            pl.getLogger().warning("Could not enable tripwire duping in " + file + ": " + e);
        }
    }

    /** Edits only the one line, so every other setting and comment stays as it was. */
    static String patch(String yml) {
        if (yml.contains(KEY + ":")) return yml.replaceFirst("(?m)^(\\s+" + KEY + ":)[ \\t]*false\\b", "$1 true");
        return yml.replaceFirst("(?m)^unsupported-settings:[ \\t]*(\\r?\\n)", "$0  " + KEY + ": true$1");
    }
}
