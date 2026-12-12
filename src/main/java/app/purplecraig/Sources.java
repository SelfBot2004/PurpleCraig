package app.purplecraig;

import org.json.*;
import java.net.*;
import java.util.*;
import java.io.*;

class Sources {
    static final String META = "https://v3-cinemeta.strem.io/";
    static String stream(String id) {
        if (!id.matches("tt[0-9]{7,12}(:[0-9]+:[0-9]+)?")) throw new IllegalArgumentException();
        return "https://torrentio.strem.fun/stream/" + (id.contains(":") ? "series/" : "movie/") + id + ".json";
    }
    static JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(18000);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) != -1;) {
                if (out.size()+n > 12000000) throw new IOException();
                out.write(b,0,n);
            }
            return new JSONObject(out.toString("UTF-8"));
        } finally { c.disconnect(); }
    }
    static String link(JSONObject row) {
        String url = row.optString("url","");
        if (url.startsWith("https://")) return url;
        String hash = row.optString("infoHash","");
        if (!hash.matches("[a-fA-F0-9]{40}")) return "";
        int index = row.optInt("fileIdx",-1);
        return "magnet:?xt=urn:btih:" + hash.toLowerCase(Locale.ROOT) + (index<0 ? "" : "&so="+index);
    }
}
