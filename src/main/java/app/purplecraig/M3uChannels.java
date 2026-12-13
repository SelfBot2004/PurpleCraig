package app.purplecraig;

import java.io.BufferedReader;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the bundled channel list. Every new EXTINF starts a fresh, independent entry. */
final class M3uChannels {
    private static final Pattern GROUP = Pattern.compile("(?:^|\\s)group-title=\"([^\"]*)\"");

    private M3uChannels() {}

    static Map<String, Map<String, String>> read(BufferedReader reader) throws IOException {
        Map<String, Map<String, String>> groups = new LinkedHashMap<>();
        String name = null;
        String group = "Other";
        String raw;
        while ((raw = reader.readLine()) != null) {
            String line = raw.trim();
            if (line.startsWith("#EXTINF:")) {
                name = null;
                group = "Other";
                int separator = titleSeparator(line);
                if (separator < 0) continue;
                String title = line.substring(separator + 1).trim();
                if (title.isEmpty()) continue;
                Matcher matcher = GROUP.matcher(line.substring(8, separator));
                if (matcher.find() && !matcher.group(1).trim().isEmpty()) {
                    group = matcher.group(1).trim();
                }
                name = title;
            } else if (name != null && !line.isEmpty() && !line.startsWith("#")) {
                if (isPlayableUrl(line)) {
                    if (!groups.containsKey(group)) groups.put(group, new LinkedHashMap<>());
                    groups.get(group).put(name, line);
                }
                // Consume the pending record even when the URL is not supported.
                name = null;
            }
        }
        return groups;
    }

    private static boolean isPlayableUrl(String line) {
        if (!line.startsWith("https://")) return false;
        try {
            URI url = new URI(line);
            // Require a real HTTPS authority and never display credentials embedded in a URI.
            int port = url.getPort();
            return url.getHost() != null && url.getRawUserInfo() == null
                && (port == -1 || (port > 0 && port <= 65535));
        } catch (URISyntaxException malformed) {
            return false;
        }
    }

    private static int titleSeparator(String line) {
        boolean quoted = false;
        for (int i = 8; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') quoted = !quoted;
            else if (ch == ',' && !quoted) return i;
        }
        return -1;
    }
}
