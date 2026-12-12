package com.betterpvp.soulenergy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.command.CommandSender;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.logging.Level;

/** /verity <question>: asks a free Gemini model to answer as Verity, a Minecraft expert. The call runs off the main thread. */
final class Verity {
    private static final String PERSONA = """
            You are Verity, an ancient keeper of the Overworld who has walked every biome and knows everything about             Minecraft (Java Edition 26.3). You speak like a wise, warm sage: calm, a little theatrical, fond of calling             the player "traveler", and you sometimes compare things to landmarks, biomes or the night sky. Be accurate             above all; if you are not sure of a mechanic, say so in character instead of guessing. Keep answers under             500 characters, plain text, no markdown or lists.""";
    private static final int MAX_QUESTION = 300; // shortcut: a length cap only, no rate limit; a free key's quota is the real limit
    private final SoulEnergy pl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    Verity(SoulEnergy pl) { this.pl = pl; }

    void ask(CommandSender s, String question) {
        String key = pl.getConfig().getString("verity.api-key", "");
        if (key.isBlank()) { s.sendMessage(pl.msg("verity-off")); return; }
        String q = question.length() > MAX_QUESTION ? question.substring(0, MAX_QUESTION) : question;
        s.sendMessage(pl.msg("verity-thinking"));
        if (s instanceof Player p) p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.4f); // a soft cue that she's listening
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            Component out;
            try {
                // Component.text, not MiniMessage: the model's text must not be parsed as formatting
                out = Component.text("Verity: " + call(key, q), NamedTextColor.AQUA);
            } catch (Exception e) {
                pl.getLogger().log(Level.WARNING, "Verity request failed", e);
                out = pl.msg("verity-error");
            }
            Component reply = out;
            Bukkit.getScheduler().runTask(pl, () -> {
                s.sendMessage(reply);
                if (s instanceof Player p) p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f); // her arrival
            });
        });
    }

    private String call(String key, String question) throws Exception {
        JsonObject body = new JsonObject();
        body.add("system_instruction", parts(PERSONA));
        JsonArray contents = new JsonArray();
        JsonObject user = parts(question);
        user.addProperty("role", "user");
        contents.add(user);
        body.add("contents", contents);
        String model = pl.getConfig().getString("verity.model", "gemini-3-flash-preview");
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
                .header("Content-Type", "application/json").header("x-goog-api-key", key)
                .timeout(Duration.ofSeconds(60)).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode() + ": " + res.body());
        return extract(res.body());
    }

    /** The first candidate's text. Throws if the response has no text (for example, a blocked answer). */
    static String extract(String body) {
        return JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("candidates").get(0).getAsJsonObject()
                .getAsJsonObject("content").getAsJsonArray("parts").get(0).getAsJsonObject().get("text").getAsString().strip();
    }

    private static JsonObject parts(String text) {
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        JsonArray arr = new JsonArray();
        arr.add(part);
        JsonObject o = new JsonObject();
        o.add("parts", arr);
        return o;
    }
}
