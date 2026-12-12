package app.purplecraig;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.content.Intent;
import android.net.Uri;
import android.view.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import org.json.*;

public class Home extends Activity {
    final ExecutorService pool = Executors.newFixedThreadPool(3);
    final Deque<View> history = new ArrayDeque<>();
    View page;
    LinearLayout list;
    int generation;

    public void onCreate(Bundle state) {
        super.onCreate(state);
        screen("PurpleCraig");
        button("Films", () -> search("movie"));
        button("TV shows", () -> search("series"));
        button("Live TV  ·  M3U", this::live);
        button("YouTube channels", this::tube);
        button("Broadcaster websites", this::sites);
    }
    void replace(View next) {
        generation++;
        if (page != null) history.push(page);
        setContentView(page = next);
    }
    public void onBackPressed() {
        if (history.isEmpty()) { finish(); return; }
        generation++;
        setContentView(page = history.pop());
        if (page instanceof ScrollView) list = (LinearLayout)((ScrollView)page).getChildAt(0);
    }
    public void onDestroy() { generation++; pool.shutdownNow(); super.onDestroy(); }

    void screen(String title) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xff100e20);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24*getResources().getDisplayMetrics().density);
        list.setPadding(pad,pad,pad,pad);
        scroll.addView(list);
        replace(scroll);
        label(title).setTextSize(29);
    }
    TextView label(String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(0xffddcaff);
        t.setTextSize(17);
        t.setPadding(8,16,8,24);
        list.addView(t);
        return t;
    }
    void button(String title, Runnable action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(title);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setOnClickListener(v -> action.run());
        b.setOnFocusChangeListener((v,f) -> b.setBackgroundColor(f?0xff7441c9:0xff292341));
        b.setBackgroundColor(0xff292341);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2);
        p.bottomMargin = 10;
        list.addView(b,p);
    }
    interface Render { void show(JSONObject body) throws Exception; }
    void load(String title, String url, Render render) {
        screen(title);
        TextView status = label("Loading…");
        int ticket = generation;
        pool.execute(() -> {
            JSONObject response;
            try { response = Sources.get(url); } catch(Exception e) { response = null; }
            JSONObject data = response;
            runOnUiThread(() -> {
                if(ticket != generation) return;
                try {
                    if(data == null) throw new IOException();
                    render.show(data);
                    status.setVisibility(View.GONE);
                    if(list.getChildCount()==2) status.setVisibility(View.VISIBLE);
                    status.setText("No results found.");
                } catch(Exception e) {
                    status.setText("Couldn’t load this page. Check your connection.");
                    button("Retry", () -> { onBackPressed(); load(title,url,render); });
                }
            });
        });
    }
    void search(String type) {
        boolean film = type.equals("movie");
        screen(film?"Films":"TV shows");
        EditText query = new EditText(this);
        query.setSingleLine();
        query.setHint("Enter title or IMDb ID");
        list.addView(query);
        Runnable find = () -> {
            String term = query.getText().toString().trim();
            if(term.isEmpty()) return;
            if(term.matches("tt[0-9]{7,12}")) { select(film,term,term); return; }
            load(term,Sources.META+"catalog/"+type+"/top/search="+Uri.encode(term)+".json", data -> {
                JSONArray rows = data.getJSONArray("metas");
                for(int i=0;i<rows.length();i++) {
                    JSONObject r = rows.getJSONObject(i);
                    String id = r.optString("id"), name = r.optString("name");
                    if(id.matches("tt[0-9]{7,12}"))
                        button(name+"  "+r.optString("releaseInfo"), () -> select(film,id,name));
                }
            });
        };
        button("Search",find);
        query.setOnEditorActionListener((v,a,e) -> { find.run(); return true; });
    }
    void select(boolean film,String id,String name) {
        if(film) { streams(id,name); return; }
        load(name,Sources.META+"meta/series/"+id+".json", data -> {
            JSONArray videos = data.getJSONObject("meta").getJSONArray("videos");
            TreeMap<Integer,TreeMap<Integer,String>> seasons = new TreeMap<>();
            for(int i=0;i<videos.length();i++) {
                JSONObject v = videos.getJSONObject(i);
                int s = v.optInt("season",-1), n = v.optInt("episode",v.optInt("number",-1));
                if(s<0 || n<0) continue;
                if(!seasons.containsKey(s)) seasons.put(s,new TreeMap<>());
                seasons.get(s).put(n,v.optString("name"));
            }
            for(int s:seasons.keySet()) button(s==0?"Specials":"Season "+s, () -> {
                screen(name+"  ·  S"+s);
                for(int n:seasons.get(s).keySet()) {
                    String ep = "E"+n+"   "+seasons.get(s).get(n);
                    button(ep, () -> streams(id+":"+s+":"+n,ep));
                }
            });
        });
    }
    void streams(String id,String title) {
        load(title,Sources.stream(id), data -> {
            JSONArray rows = data.getJSONArray("streams");
            Set<String> seen = new HashSet<>();
            label("Torrentio  ·  Magnets open in a separate torrent player. Peers can see your IP. Only play authorised content.");
            for(int i=0;i<rows.length();i++) {
                JSONObject row = rows.getJSONObject(i);
                String link = Sources.link(row);
                if(link.isEmpty() || !seen.add(link)) continue;
                button(row.optString("name")+"   "+row.optString("title"), () -> {
                    if(link.startsWith("magnet:")) open(link); else play(link);
                });
            }
            if(seen.isEmpty()) label("No sources available.");
        });
    }
    void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch(RuntimeException e) { Toast.makeText(this,url.startsWith("magnet:")?
            "Install a magnet-compatible player first.":"No compatible app found.",Toast.LENGTH_LONG).show(); }
    }
    void play(String url) {
        VideoView video = new VideoView(this);
        replace(video);
        video.setMediaController(new MediaController(this));
        video.setOnErrorListener((v,a,b) -> {
            if(page==video) { onBackPressed(); Toast.makeText(this,"Stream unavailable",Toast.LENGTH_LONG).show(); }
            return true;
        });
        video.setVideoURI(Uri.parse(url));
        video.requestFocus();
        video.start();
    }
    void live() {
        screen("Live TV");
        try(BufferedReader reader = new BufferedReader(new InputStreamReader(getAssets().open("live.m3u")))) {
            Map<String,Map<String,String>> groups = new LinkedHashMap<>();
            String name = null, group = "Other";
            for(String line; (line=reader.readLine())!=null;) {
                if(line.startsWith("#EXTINF:")) {
                    name = line.substring(line.indexOf(',')+1);
                    String key = "group-title=\"";
                    int pos = line.indexOf(key);
                    if(pos>=0) {
                        int start = pos+key.length();
                        group = line.substring(start,line.indexOf('"',start));
                    }
                }
                else if(name!=null && line.startsWith("https://")) {
                    if(!groups.containsKey(group)) groups.put(group,new LinkedHashMap<>());
                    groups.get(group).put(name,line);
                    name = null;
                }
            }
            for(String category:groups.keySet()) {
                Map<String,String> channels = groups.get(category);
                button(category+"   ·   "+channels.size(), () -> {
                    screen(category);
                    for(String channel:channels.keySet()) button(channel, () -> play(channels.get(channel)));
                });
            }
        } catch(IOException e) { label("Playlist unavailable"); }
    }
    void site(String name,String url) { button(name, () -> open(url)); }
    void tube() {
        screen("YouTube channels");
        String base = "https://www.youtube.com/channel/";
        site("Fox News",base+"UCXIJgqnII2ZOINSWNOGFThA");
        site("Sky Sports News",base+"UCcw05gGzjLIs5dnxGkQHMvw");
        site("Channel 4",base+"UCiZ47iCEOmqsyZU_6XP9ekg");
        site("Sky News","https://www.youtube.com/@SkyNews/live");
    }
    void sites() {
        screen("Broadcasters");
        label("Some services require a subscription or are region restricted.");
        site("BBC iPlayer","https://www.bbc.co.uk/iplayer");
        site("ITVX","https://www.itv.com/");
        site("Channel 4","https://www.channel4.com/");
        site("5","https://www.channel5.com/");
        site("Fox News Live","https://www.foxnews.com/watch/live");
        site("Sky Sports+","https://www.skysports.com/watch/sky-sports-plus");
        site("Sky Sports Football","https://www.skysports.com/watch/sky-sports-football");
    }
}
