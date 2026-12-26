package com.flooferland.ttvoice;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Minimal ElevenLabs text-to-speech client. Returns 16-bit mono PCM. */
public final class ElevenLabs {
    public static final int SAMPLE_RATE = 24_000;
    public static String baseUrl = "https://api.elevenlabs.io";

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private ElevenLabs() {}

    public static short[] synthesize(String text, String apiKey, String voiceId, String modelId)
            throws IOException, InterruptedException {
        if (apiKey.isBlank()) throw new IOException("ElevenLabs: впишите API-ключ в настройках мода");
        if (voiceId.isBlank()) throw new IOException("ElevenLabs: впишите Voice ID в настройках мода");

        String model = modelId.trim();
        String url;
        String body;
        if (model.startsWith("eleven_v4")) {
            // v4 models are served by Text to Dialogue, the voice goes in the body
            url = baseUrl + "/v1/text-to-dialogue";
            body = "{\"inputs\":[{\"text\":" + quote(text) + ",\"voice_id\":" + quote(voiceId.trim())
                    + "}],\"model_id\":" + quote(model) + "}";
        } else {
            url = baseUrl + "/v1/text-to-speech/" + URLEncoder.encode(voiceId.trim(), StandardCharsets.UTF_8);
            body = "{\"text\":" + quote(text) + ",\"model_id\":" + quote(model) + "}";
        }
        url += "?output_format=pcm_" + SAMPLE_RATE;

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("xi-api-key", apiKey.trim())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray());

        if (response.statusCode() != 200) {
            String details = new String(response.body(), StandardCharsets.UTF_8);
            if (details.length() > 300) details = details.substring(0, 300);
            throw new IOException("ElevenLabs HTTP " + response.statusCode() + ": " + details);
        }

        short[] pcm = new short[response.body().length / 2];
        ByteBuffer.wrap(response.body()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        if (pcm.length == 0) throw new IOException("ElevenLabs вернул пустое аудио");
        return pcm;
    }

    static String quote(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
            else out.append(c);
        }
        return out.append('"').toString();
    }
}
