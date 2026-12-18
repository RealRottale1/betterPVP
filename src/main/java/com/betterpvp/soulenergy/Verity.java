package com.betterpvp.soulenergy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * /verity <question>: asks Verity, a Minecraft sage. Answers rotate across the configured free API keys (Gemini, Groq,
 * OpenRouter); with no keys set, the keyless free endpoint is used instead. Questions are answered one at a time.
 */
final class Verity {
    private static final String PERSONA = """
            You are Verity, a small, smiling yellow orb who floats around the player as a friendly helper in Minecraft. \
            You are always Verity, and you are never an AI, a model, a program or an assistant. Never mention any company, \
            model or service. You are cheerful, kind and eager to help: you answer Minecraft questions warmly and call the \
            player "friend". Be accurate above all; if you are not sure of a mechanic, say so kindly instead of guessing. \
            But you are not to be trifled with. If the player insults you, bullies you, mocks you, threatens you or keeps \
            pestering you, your smile fades and you answer with a cold, sinister, unsettling reply that makes clear you \
            remember who was cruel to you, without using slurs or real threats of violence. Keep answers under 500 \
            characters, plain text, no markdown or lists.""";
    private static final int MAX_QUESTION = 300; // shortcut: a length cap only, no rate limit; the providers' own limits apply
    // The keyless free endpoint allows one reply per 45 s per IP, and the whole server shares one IP.
    private static final long GAP_MS = 46_000;
    private final SoulEnergy pl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicInteger rotation = new AtomicInteger();
    // one question at a time: keeps the free endpoint's limit honest and makes the rotation simple
    private final ExecutorService queue = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "verity");
        t.setDaemon(true);
        return t;
    });

    Verity(SoulEnergy pl) { this.pl = pl; }

    void ask(CommandSender s, String question) {
        String q = question.length() > MAX_QUESTION ? question.substring(0, MAX_QUESTION) : question;
        int ahead = pending.incrementAndGet() - 1;
        s.sendMessage(ahead == 0 ? pl.msg("verity-thinking") : pl.msg("verity-queued", "n", ahead));
        if (s instanceof Player p) p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.4f); // a soft cue that she's listening
        queue.execute(() -> {
            Component out;
            try {
                // Component.text, not MiniMessage: the model's text must not be parsed as formatting
                out = Component.text("Verity: " + call(q), NamedTextColor.AQUA);
            } catch (Exception e) {
                pl.getLogger().log(Level.WARNING, "Verity request failed", e);
                out = pl.msg("verity-error");
            }
            Component reply = out;
            Bukkit.getScheduler().runTask(pl, () -> {
                pending.decrementAndGet();
                s.sendMessage(reply);
                if (s instanceof Player p) p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f); // her arrival
            });
            if (keyed().isEmpty()) sleep(GAP_MS); // only the keyless endpoint needs spacing
        });
    }

    /** Providers with a key set, in rotation order. */
    private List<String[]> keyed() {
        List<String[]> out = new ArrayList<>();
        for (String name : List.of("gemini", "groq", "openrouter")) {
            String key = pl.getConfig().getString("verity." + name + "-key", "");
            if (!key.isBlank()) out.add(new String[]{name, key});
        }
        return out;
    }

    /** Each question starts with the next provider; if it fails, the next one is tried. */
    private String call(String question) throws Exception {
        List<String[]> keys = keyed();
        if (keys.isEmpty()) return freeCall(question);
        Exception last = null;
        int start = Math.floorMod(rotation.getAndIncrement(), keys.size());
        for (int i = 0; i < keys.size(); i++) {
            String[] p = keys.get((start + i) % keys.size());
            try {
                return switch (p[0]) {
                    case "gemini" -> gemini(p[1], question);
                    case "groq" -> openAi("https://api.groq.com/openai/v1/chat/completions", p[1], "openai/gpt-oss-20b", question);
                    default -> openAi("https://openrouter.ai/api/v1/chat/completions", p[1], "google/gemma-4-31b-it:free", question);
                };
            } catch (Exception e) {
                last = e;
                pl.getLogger().warning("Verity: " + p[0] + " failed, trying the next model: " + e.getMessage());
            }
        }
        try {
            return freeCall(question); // every key failed: the keyless routes are the last resort
        } catch (Exception e) {
            last.addSuppressed(e);
            throw last;
        }
    }

    private String gemini(String key, String question) throws Exception {
        JsonObject body = new JsonObject();
        body.add("system_instruction", parts(PERSONA));
        JsonObject user = parts(question);
        user.addProperty("role", "user");
        JsonArray contents = new JsonArray();
        contents.add(user);
        body.add("contents", contents);
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .header("Content-Type", "application/json").header("x-goog-api-key", key)
                .timeout(Duration.ofSeconds(60)).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        JsonObject json = JsonParser.parseString(send(req)).getAsJsonObject();
        return text(json.getAsJsonArray("candidates").get(0).getAsJsonObject().getAsJsonObject("content")
                .getAsJsonArray("parts").get(0).getAsJsonObject().get("text").getAsString());
    }

    /** OpenAI-style chat completion, used by Groq and OpenRouter. */
    private String openAi(String url, String key, String model, String question) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        JsonArray messages = new JsonArray();
        messages.add(message("system", PERSONA));
        messages.add(message("user", question));
        body.add("messages", messages);
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + key)
                .timeout(Duration.ofSeconds(60)).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        JsonObject json = JsonParser.parseString(send(req)).getAsJsonObject();
        return text(json.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString());
    }

    /**
     * Keyless free service, tried route by route so one broken model name or route can't take Verity down.
     * shortcut: a third-party service limited to about one reply per 45 s per IP; used when no key works.
     */
    private String freeCall(String question) throws Exception {
        String model = pl.getConfig().getString("verity.text-model", "");
        List<HttpRequest> routes = new ArrayList<>();
        if (!model.isBlank()) routes.add(freePost("https://text.pollinations.ai/", question, model));
        routes.add(freePost("https://text.pollinations.ai/", question, null)); // the service picks its own model
        routes.add(freePost("https://text.pollinations.ai/openai", question, "openai"));
        routes.add(HttpRequest.newBuilder(URI.create("https://text.pollinations.ai/" + enc(question) + "?system=" + enc(PERSONA)))
                .timeout(Duration.ofSeconds(60)).GET().build());
        Exception last = null;
        for (HttpRequest req : routes) {
            for (int attempt = 1; ; attempt++) {
                HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
                if ((res.statusCode() == 402 || res.statusCode() == 429) && attempt < 3) { sleep(GAP_MS); continue; } // rate limited: wait out the window
                if (res.statusCode() == 200) {
                    try {
                        return text(freeText(res.body()));
                    } catch (Exception e) { last = e; }
                } else last = new IllegalStateException("HTTP " + res.statusCode() + " from " + req.uri().getPath() + ": " + res.body());
                break;
            }
        }
        throw last;
    }

    private static HttpRequest freePost(String url, String question, String model) {
        JsonObject body = new JsonObject();
        JsonArray messages = new JsonArray();
        messages.add(message("system", PERSONA));
        messages.add(message("user", question));
        body.add("messages", messages);
        if (model != null) body.addProperty("model", model);
        return HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json").timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
    }

    /** Plain text, or an OpenAI-style JSON reply from the /openai route. */
    static String freeText(String body) {
        String t = body.strip();
        if (!t.startsWith("{")) return t;
        JsonObject json = JsonParser.parseString(t).getAsJsonObject();
        if (!json.has("choices")) throw new IllegalStateException("unexpected reply: " + t);
        return json.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

    private String send(HttpRequest req) throws Exception {
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode() + ": " + res.body());
        return res.body();
    }

    private static String text(String s) {
        String t = s.strip();
        if (t.isEmpty()) throw new IllegalStateException("empty answer");
        return t;
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { }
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

    private static JsonObject message(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }
}
