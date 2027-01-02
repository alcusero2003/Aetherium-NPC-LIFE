package com.aetherium.npc.service;

import com.aetherium.npc.AetheriumNpcPlugin;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Respuestas de los NPC con un modelo de IA por la API "chat completions" (Ollama, OpenAI, Groq,
 * OpenRouter, etc.). La dirección y la clave solo se leen de ia.yml en el servidor. Lo que devuelve
 * el modelo es únicamente texto: nunca se ejecuta. Todos los métodos se llaman desde el hilo principal.
 */
final class NpcAiService {
    private record Turn(String role, String content) { }
    private record Usage(LocalDate day, int count, long last) { }

    private final AetheriumNpcPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final Map<String, List<Turn>> history = new HashMap<>();
    private final Map<UUID, Usage> usage = new HashMap<>();
    private YamlConfiguration config;
    private int running;
    private boolean unsaved;

    NpcAiService(AetheriumNpcPlugin plugin) {
        this.plugin = plugin;
        reload();
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 1200L, 1200L);
    }

    void reload() {
        File file = new File(plugin.getDataFolder(), "ia.yml");
        if (!file.exists()) plugin.saveResource("ia.yml", false);
        config = YamlConfiguration.loadConfiguration(file);
    }

    private File memoryFile() {
        return new File(plugin.getDataFolder(), "memoria.yml");
    }

    /** Las charlas recordadas sobreviven a los reinicios del servidor. */
    private void load() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(memoryFile());
        for (String key : data.getKeys(false)) {
            List<Turn> turns = new ArrayList<>();
            for (Map<?, ?> turn : data.getMapList(key)) {
                if (turn.get("rol") instanceof String role && turn.get("texto") instanceof String text)
                    turns.add(new Turn(role, text));
            }
            history.put(key.replace('_', '/'), turns);
        }
    }

    void save() {
        if (!unsaved) return;
        YamlConfiguration data = new YamlConfiguration();
        history.forEach((key, turns) -> {
            if (!turns.isEmpty()) data.set(key.replace('/', '_'),
                    turns.stream().map(turn -> Map.of("rol", turn.role(), "texto", turn.content())).toList());
        });
        try {
            data.save(memoryFile());
            unsaved = false;
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("No se pudo guardar memoria.yml: " + exception.getMessage());
        }
    }

    boolean enabled() {
        return config.getBoolean("activado", true) && !config.getString("url", "").isBlank();
    }

    boolean greets() {
        return config.getBoolean("saludo", true);
    }

    /** Instrucciones de la versión 1.14, que daban respuestas robóticas; si siguen sin cambios se usan las nuevas. */
    private static final String OLD_INSTRUCTIONS = "Eres {nombre}, {profesion} que vive en AETHERIUM, un mundo de fantasía dentro de Minecraft. Conversas con el jugador {jugador} como un habitante de ese mundo, sobre lo que él quiera. Responde siempre en el idioma del jugador, en una a tres frases cortas, sin listas ni formato. Mantén tu personaje y un lenguaje apto para todas las edades. Tú solo hablas: si te pide que lo sigas, patrulles, pelees o trabajes para él, dile que use los botones. No inventes que le entregaste objetos o dinero.";

    String instructions() {
        String own = config.getString("instrucciones", "").trim();
        if (!own.isEmpty() && !own.equals(OLD_INSTRUCTIONS)) return own;
        try (var in = plugin.getResource("ia.yml")) {
            return YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(in, StandardCharsets.UTF_8))
                    .getString("instrucciones", OLD_INSTRUCTIONS);
        } catch (java.io.IOException exception) {
            return OLD_INSTRUCTIONS;
        }
    }

    /** Vacío si el jugador puede escribir; si no, el motivo. Cuenta el mensaje cuando lo acepta. */
    String limit(UUID player) {
        long now = System.currentTimeMillis();
        Usage used = usage.get(player);
        LocalDate today = LocalDate.now();
        if (used == null || !used.day().equals(today)) used = new Usage(today, 0, 0L);
        if (now - used.last() < config.getInt("espera_segundos", 3) * 1000L) return "Espera un momento antes de escribir otra vez.";
        int daily = config.getInt("mensajes_por_dia", 100);
        if (daily > 0 && used.count() >= daily) return "Llegaste al límite de mensajes de hoy.";
        usage.put(player, new Usage(today, used.count() + 1, now));
        return "";
    }

    /**
     * Pide una respuesta. "done" recibe el texto, o null si la IA no contestó; siempre en el hilo principal.
     * Con remember=false (el saludo) el mensaje no queda en el historial, solo la respuesta.
     */
    void ask(UUID player, UUID npc, String persona, String message, boolean remember, Consumer<String> done) {
        if (running >= config.getInt("maximo_a_la_vez", 6)) {
            done.accept(null);
            return;
        }
        String key = player + "/" + npc;
        List<Turn> turns = history.computeIfAbsent(key, ignored -> new ArrayList<>());
        JsonArray messages = new JsonArray();
        messages.add(message("system", persona));
        turns.forEach(turn -> messages.add(message(turn.role(), turn.content())));
        messages.add(message("user", message));

        JsonObject body = new JsonObject();
        body.addProperty("model", config.getString("modelo", ""));
        body.add("messages", messages);
        body.addProperty(config.getString("campo_max_tokens", "max_tokens"), config.getInt("max_tokens", 200));
        if (config.isSet("temperatura")) body.addProperty("temperature", config.getDouble("temperatura"));

        String secret = System.getenv("AETHERIUM_NPC_IA_KEY");
        if (secret == null || secret.isBlank()) secret = config.getString("clave", "");
        HttpRequest request;
        try {
            var builder = HttpRequest.newBuilder(URI.create(config.getString("url", "")))
                    .timeout(Duration.ofSeconds(Math.max(5, config.getInt("espera_maxima_segundos", 30))))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            if (!secret.isBlank()) builder.header("Authorization", "Bearer " + secret.trim());
            request = builder.build();
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("IA: la url o la clave de ia.yml no son válidas.");
            done.accept(null);
            return;
        }

        running++;
        String hidden = secret;
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).whenComplete((response, error) -> {
            String answer = null;
            String problem = null;
            if (error != null) {
                problem = "no se pudo conectar (" + error.getClass().getSimpleName() + ")";
            } else if (response.statusCode() != 200) {
                String text = response.body() == null ? "" : response.body();
                if (!hidden.isBlank()) text = text.replace(hidden, "***");
                problem = "respuesta " + response.statusCode() + ": " + text.substring(0, Math.min(200, text.length()));
            } else {
                try {
                    answer = clean(JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("choices")
                            .get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString());
                } catch (RuntimeException exception) {
                    problem = "respuesta con un formato inesperado";
                }
            }
            String result = answer == null || answer.isBlank() ? null : answer;
            String reason = problem;
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                running--;
                if (reason != null) plugin.getLogger().warning("IA: " + reason);
                if (result != null) {
                    if (remember) turns.add(new Turn("user", message));
                    turns.add(new Turn("assistant", result));
                    int keep = Math.max(0, config.getInt("memoria_mensajes", 12));
                    while (turns.size() > keep) turns.removeFirst();
                    unsaved = true;
                }
                done.accept(result);
            });
        });
    }

    private static JsonObject message(String role, String content) {
        JsonObject json = new JsonObject();
        json.addProperty("role", role);
        json.addProperty("content", content);
        return json;
    }

    /** Quita el razonamiento de algunos modelos, el formato y el exceso de largo. */
    private static String clean(String text) {
        String result = text.replaceAll("(?s)<think>.*?</think>", "").replace("§", "")
                .replaceAll("[*_#`]", "").replaceAll("\\s+", " ").trim();
        return result.length() > 500 ? result.substring(0, 499) + "…" : result;
    }
}
