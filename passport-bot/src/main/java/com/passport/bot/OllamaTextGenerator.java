package com.passport.bot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.passport.core.intent.IntentException;
import com.passport.core.intent.TextGenerator;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * {@link TextGenerator} sobre un LLM pequeño (Gemma) servido por Ollama en local (HTTP). Es la
 * costura específica del bot de escritorio; la lógica de prompt/parseo vive en el núcleo
 * ({@link com.passport.core.intent.LlmIntentExtractor}).
 */
public final class OllamaTextGenerator implements TextGenerator {

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final String ollamaUrl;
    private final String model;

    public OllamaTextGenerator(String ollamaUrl, String model) {
        this.ollamaUrl = ollamaUrl.replaceAll("/+$", "");
        this.model = model;
    }

    @Override
    public String generateJson(String prompt) throws IntentException {
        return call(prompt, true, 0.1);
    }

    @Override
    public String generateText(String prompt) throws IntentException {
        return call(prompt, false, 0.3);
    }

    private String call(String prompt, boolean asJson, double temperature) throws IntentException {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("prompt", prompt);
        body.addProperty("stream", false);
        if (asJson) {
            body.addProperty("format", "json");
        }
        JsonObject options = new JsonObject();
        options.addProperty("temperature", temperature);
        body.add("options", options);

        HttpRequest req = HttpRequest.newBuilder(URI.create(ollamaUrl + "/api/generate"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new IntentException("Ollama respondió " + resp.statusCode());
            }
            JsonObject envelope = JsonParser.parseString(resp.body()).getAsJsonObject();
            if (!envelope.has("response")) {
                throw new IntentException("Respuesta de Ollama sin campo 'response'");
            }
            return envelope.get("response").getAsString();
        } catch (IntentException e) {
            throw e;
        } catch (Exception e) {
            throw new IntentException("No se pudo contactar con Ollama en " + ollamaUrl, e);
        }
    }
}
