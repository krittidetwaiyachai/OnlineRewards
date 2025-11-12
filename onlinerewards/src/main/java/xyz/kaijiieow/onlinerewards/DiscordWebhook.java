package xyz.kaijiieow.onlinerewards;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

public class DiscordWebhook {

    public static void sendEmbed(String webhookUrl, 
                                 String username, // (v2.3)
                                 String avatarUrl, // (v2.3)
                                 String title, int color, String footer,
                                 String fieldPlayerTitle, String playerName,
                                 String fieldRewardTitle, String boxId) {
        
        // สร้าง JSON Payload โดยเพิ่ม username และ avatar_url
        String jsonPayload = String.format(
                "{" +
                "  \"username\": \"%s\"," + // (v2.3)
                "  \"avatar_url\": \"%s\"," + // (v2.3)
                "  \"embeds\": [{" +
                "    \"title\": \"%s\"," +
                "    \"color\": %d," +
                "    \"fields\": [" +
                "      {\"name\": \"%s\", \"value\": \"%s\", \"inline\": true}," +
                "      {\"name\": \"%s\", \"value\": \"%s\", \"inline\": true}" +
                "    ]," +
                "    \"footer\": {\"text\": \"%s\"}," +
                "    \"timestamp\": \"%s\"" +
                "  }]" +
                "}",
                escapeJson(username),   // (v2.3)
                escapeJson(avatarUrl),  // (v2.3)
                escapeJson(title),
                color,
                escapeJson(fieldPlayerTitle),
                escapeJson(playerName),
                escapeJson(fieldRewardTitle),
                escapeJson(boxId),
                escapeJson(footer),
                Instant.now().toString()
        );

        try {
            URL url = new URL(webhookUrl);
            HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("User-Agent", "OnlineRewards-Plugin");
            connection.setDoOutput(true);

            try (OutputStream os = connection.getOutputStream()) {
                byte[] input = jsonPayload.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode > 299) {
                System.err.println("[OnlineRewards] Discord Webhook Error: " + responseCode);
                // พิมพ์ JSON เพื่อ Debug หากมีปัญหา
                // System.err.println("Payload: " + jsonPayload); 
            }
            
            connection.disconnect();

        } catch (IOException e) {
            System.err.println("[OnlineRewards] Failed to send Discord webhook: " + e.getMessage());
        }
    }

    private static String escapeJson(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}