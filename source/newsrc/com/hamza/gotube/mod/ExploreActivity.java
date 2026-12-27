package com.hamza.gotube.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;

/**
 * Explore (GoTube 2.1) — functional equivalent of upstream DualSub
 * Replay's "Explore (beta)" side-menu page, built with plain Views
 * because the upstream Compose screens cannot be transplanted by
 * APK patching:
 *  - Open a video saved on the phone (system picker, no permission),
 *    recent videos with resume position and removal.
 *  - Add a subtitle file (.srt/.vtt/.lrc); original line + Arabic
 *    translation shown together, tap a line to replay it, tap a
 *    word for its translation, sync offset +/-0.5s, hide toggle.
 *  - Browse the web: page videos' own captions become dual
 *    subtitles, and a button translates the page's paragraphs.
 * Not ported: Explore Mods and AI-generated subtitles (upstream
 * needs its Gemini pipeline); stated in the UI footer.
 */
public class ExploreActivity extends Activity {
    private static final int REQ_VIDEO = 41;
    private static final int REQ_SUBS = 42;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ConcurrentHashMap<String, String> translations = new ConcurrentHashMap<>();

    // player state
    private VideoView videoView;
    private TextView origLine, transLine, timeLabel;
    private SeekBar seek;
    private Button playBtn;
    private final List<long[]> cueTimes = new ArrayList<>(); // start,end
    private final List<String> cueTexts = new ArrayList<>();
    private String currentUri, currentName;
    private long offsetMs = 0;
    private boolean showTranslation = true;
    private int lastCue = -2;
    private boolean seeking = false;

    // web state
    private WebView webView;
    private TextView webOrig, webTrans;
    private String webLastCue = "";

    private SharedPreferences prefs() {
        return getSharedPreferences("gotube_explore", MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Opened from the floating browser button (2.2): jump
        // straight to that page in Explore's web view.
        String url = getIntent() == null ? null
                : getIntent().getStringExtra("url");
        if (url != null && url.startsWith("http")) showWeb(url);
        else showHome();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String url = intent == null ? null : intent.getStringExtra("url");
        if (url != null && url.startsWith("http")) showWeb(url);
    }

    // ---------- home ----------
    private void showHome() {
        stopPlayer();
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = column();
        scroll.addView(col);
        col.addView(title("🧭 استكشاف Explore"));
        col.addView(body("تعلّم من فيديوهات جهازك ومن مواقع أخرى بترجمة مزدوجة: "
                + "السطر الأصلي وترجمته العربية معاً. اضغط السطر لإعادته، واضغط كلمة لمعناها."));
        col.addView(card("📁 فتح فيديو من الجهاز",
                "اختر فيديو محفوظاً في هاتفك، ثم أضف ملف ترجمته (.srt أو .vtt أو .lrc).",
                v -> pick(REQ_VIDEO, "video/*")));
        col.addView(card("🌐 تصفح الويب",
                "شاهد فيديوهات المواقع الأخرى بترجمة مزدوجة من ترجمة الصفحة نفسها، واقرأ الصفحات مترجمة.",
                v -> showWeb("https://www.google.com/")));
        // Upstream Linami 1.13.2: YouTube videos by level/topic
        // in Explore, adapted as curated searches opening here.
        col.addView(section("🎓 فيديوهات يوتيوب حسب المستوى والموضوع"));
        String[][] topics = {
                {"🌱 مبتدئ — محادثة يومية",
                        "english conversation for beginners with subtitles"},
                {"🌿 متوسط — قصص ومحادثات",
                        "english listening practice intermediate story subtitles"},
                {"🌳 متقدم — محاضرات ونقاشات",
                        "english advanced listening lecture subtitles"},
                {"🎵 أغانٍ بكلماتها",
                        "english songs with lyrics subtitles"},
                {"📰 أخبار مبسطة",
                        "english news for learners subtitles"},
                {"🎬 مشاهد من أفلام ومسلسلات",
                        "english movie scenes with subtitles learn english"},
        };
        for (String[] t : topics) {
            final String q = t[1];
            col.addView(card(t[0],
                    "يفتح بحث يوتيوب هنا في Explore بترجمة مزدوجة.",
                    v -> {
                        try {
                            showWeb("https://www.youtube.com/results?search_query="
                                    + URLEncoder.encode(q, "UTF-8"));
                        } catch (Exception ignored) {}
                    }));
        }
        List<String[]> recent = recent();
        if (!recent.isEmpty()) {
            col.addView(section("الفيديوهات الأخيرة"));
            for (String[] r : recent) {
                final String uri = r[0], name = r[1];
                long pos = Long.parseLong(r[2]);
                String sub = pos > 0 ? "توقفت عند " + clock(pos) : "لم يبدأ بعد";
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                Button open = new Button(this);
                open.setText("▶ " + name + "\n" + sub);
                open.setAllCaps(false);
                open.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                open.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                open.setOnClickListener(v -> play(uri, name));
                Button del = new Button(this);
                del.setText("✕");
                del.setOnClickListener(v -> { removeRecent(uri); showHome(); });
                row.addView(open);
                row.addView(del);
                col.addView(row);
            }
        }
        col.addView(body("ملاحظة: نسخة Explore في التطبيق الأصلي فيها أيضاً إضافات (Mods) "
                + "وتوليد ترجمة بالذكاء الاصطناعي؛ هذان غير موجودين هنا بعد."));
        setContentView(scroll);
    }

    // ---------- local player ----------
    private void play(String uri, String name) {
        currentUri = uri;
        currentName = name;
        cueTimes.clear();
        cueTexts.clear();
        lastCue = -2;
        offsetMs = prefs().getLong("off:" + uri, 0);
        saveRecent(uri, name, prefs().getLong("pos:" + uri, 0));

        LinearLayout col = column();
        LinearLayout top = new LinearLayout(this);
        Button back = btn("← رجوع", v -> showHome());
        TextView nameView = body(name);
        nameView.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(back);
        top.addView(nameView);
        col.addView(top);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        videoView = new VideoView(this);
        frame.addView(videoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));
        col.addView(frame);

        origLine = subtitle(19, Color.WHITE);
        transLine = subtitle(17, Color.rgb(255, 213, 79));
        origLine.setOnClickListener(v -> replayCue());
        transLine.setOnClickListener(v -> replayCue());
        col.addView(origLine);
        col.addView(transLine);

        LinearLayout controls = new LinearLayout(this);
        playBtn = btn("⏸ إيقاف", v -> togglePlay());
        controls.addView(playBtn);
        controls.addView(btn("↩ إعادة السطر", v -> replayCue()));
        controls.addView(btn("📄 ملف ترجمة", v -> pick(REQ_SUBS, "*/*")));
        col.addView(controls);
        LinearLayout controls2 = new LinearLayout(this);
        controls2.addView(btn("المزامنة -0.5s", v -> shiftOffset(-500)));
        controls2.addView(btn("+0.5s", v -> shiftOffset(500)));
        controls2.addView(btn("إخفاء/إظهار الترجمة", v -> {
            showTranslation = !showTranslation;
            transLine.setVisibility(showTranslation ? View.VISIBLE : View.GONE);
        }));
        col.addView(controls2);

        seek = new SeekBar(this);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user && videoView != null && videoView.getDuration() > 0) {
                    videoView.seekTo((int) (videoView.getDuration() * p / 1000L));
                }
            }
            public void onStartTrackingTouch(SeekBar s) { seeking = true; }
            public void onStopTrackingTouch(SeekBar s) { seeking = false; }
        });
        col.addView(seek);
        timeLabel = body("");
        col.addView(timeLabel);
        setContentView(col);

        loadSavedSubs(uri);
        try {
            videoView.setVideoURI(Uri.parse(uri));
            videoView.setOnPreparedListener(mp -> {
                long pos = prefs().getLong("pos:" + uri, 0);
                if (pos > 3000) videoView.seekTo((int) pos);
                videoView.start();
                playBtn.setText("⏸ إيقاف");
            });
            videoView.setOnErrorListener((mp, what, extra) -> {
                Toast.makeText(this, "تعذّر تشغيل هذا الفيديو؛ ربما نُقل أو حُذف.",
                        Toast.LENGTH_LONG).show();
                return true;
            });
        } catch (Throwable t) {
            Toast.makeText(this, "تعذّر تشغيل هذا الفيديو.", Toast.LENGTH_LONG).show();
        }
        tick();
    }

    private void tick() {
        handler.postDelayed(() -> {
            if (videoView == null) return;
            try {
                int pos = videoView.getCurrentPosition();
                int dur = videoView.getDuration();
                if (dur > 0 && !seeking) seek.setProgress((int) (pos * 1000L / dur));
                timeLabel.setText(clock(pos) + " / " + clock(Math.max(dur, 0))
                        + (offsetMs != 0 ? "   •   مزامنة " + (offsetMs / 1000.0) + "s" : ""));
                updateCue(pos + offsetMs);
                if (videoView.isPlaying()) {
                    prefs().edit().putLong("pos:" + currentUri, pos).apply();
                }
            } catch (Throwable ignored) {}
            tick();
        }, 250);
    }

    private void updateCue(long atMs) {
        int idx = -1;
        for (int i = 0; i < cueTimes.size(); i++) {
            if (atMs >= cueTimes.get(i)[0] && atMs <= cueTimes.get(i)[1]) { idx = i; break; }
            if (cueTimes.get(i)[0] > atMs) break;
        }
        if (idx == lastCue) return;
        lastCue = idx;
        if (idx < 0) {
            origLine.setText(cueTexts.isEmpty()
                    ? "لا ترجمة بعد — أضف ملف ترجمة (.srt/.vtt/.lrc) بزر «ملف ترجمة»." : "");
            transLine.setText("");
            return;
        }
        String text = cueTexts.get(idx);
        origLine.setText(clickableWords(text));
        origLine.setMovementMethod(LinkMovementMethod.getInstance());
        transLine.setText("…");
        final int cueIdx = idx;
        translate(text, ar -> { if (lastCue == cueIdx) transLine.setText(ar); });
        if (idx + 1 < cueTexts.size()) translate(cueTexts.get(idx + 1), null);
    }

    private SpannableString clickableWords(String text) {
        SpannableString span = new SpannableString(text);
        int i = 0;
        while (i < text.length()) {
            if (Character.isWhitespace(text.charAt(i))) { i++; continue; }
            int j = i;
            while (j < text.length() && !Character.isWhitespace(text.charAt(j))) j++;
            final String word = text.substring(i, j).replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", "");
            if (!word.isEmpty()) {
                span.setSpan(new ClickableSpan() {
                    @Override public void onClick(View v) { wordDialog(word); }
                }, i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            i = j;
        }
        return span;
    }

    private void wordDialog(String word) {
        translate(word, ar -> new AlertDialog.Builder(this)
                .setTitle(word).setMessage(ar)
                .setPositiveButton("حسناً", null).show());
    }

    private void replayCue() {
        if (videoView != null && lastCue >= 0 && lastCue < cueTimes.size()) {
            videoView.seekTo((int) Math.max(0, cueTimes.get(lastCue)[0] - offsetMs));
            videoView.start();
            playBtn.setText("⏸ إيقاف");
        }
    }

    private void togglePlay() {
        if (videoView == null) return;
        if (videoView.isPlaying()) { videoView.pause(); playBtn.setText("▶ تشغيل"); }
        else { videoView.start(); playBtn.setText("⏸ إيقاف"); }
    }

    private void shiftOffset(long delta) {
        offsetMs += delta;
        prefs().edit().putLong("off:" + currentUri, offsetMs).apply();
        lastCue = -2;
    }

    private void stopPlayer() {
        handler.removeCallbacksAndMessages(null);
        if (videoView != null) {
            try {
                if (currentUri != null) {
                    prefs().edit().putLong("pos:" + currentUri,
                            videoView.getCurrentPosition()).apply();
                }
                videoView.stopPlayback();
            } catch (Throwable ignored) {}
            videoView = null;
        }
        if (webView != null) { try { webView.destroy(); } catch (Throwable ignored) {} webView = null; }
    }

    // ---------- subtitles ----------
    private void loadSavedSubs(String uri) {
        String saved = prefs().getString("subs:" + uri, null);
        if (saved != null) parseSubs(saved);
    }

    private void parseSubs(String content) {
        cueTimes.clear();
        cueTexts.clear();
        String[] lines = content.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        // LRC: [mm:ss.xx] text
        boolean lrc = content.contains("[") && !content.contains("-->");
        if (lrc) {
            List<long[]> starts = new ArrayList<>();
            for (String line : lines) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("\\[(\\d+):(\\d+)(?:[.:](\\d+))?\\]\\s*(.*)").matcher(line.trim());
                if (m.matches() && !m.group(4).trim().isEmpty()) {
                    long start = Long.parseLong(m.group(1)) * 60000
                            + Long.parseLong(m.group(2)) * 1000
                            + (m.group(3) == null ? 0 : Long.parseLong((m.group(3) + "00").substring(0, 3)));
                    starts.add(new long[]{start});
                    cueTexts.add(clean(m.group(4)));
                }
            }
            for (int i = 0; i < starts.size(); i++) {
                long end = i + 1 < starts.size() ? starts.get(i + 1)[0] : starts.get(i)[0] + 4000;
                cueTimes.add(new long[]{starts.get(i)[0], end});
            }
        } else {
            // SRT / VTT blocks
            Long start = null, end = null;
            StringBuilder text = new StringBuilder();
            for (String raw : lines) {
                String line = raw.trim();
                if (line.contains("-->")) {
                    flushCue(start, end, text);
                    String[] parts = line.split("-->");
                    start = parseTime(parts[0]);
                    end = parts.length > 1 ? parseTime(parts[1].trim().split(" ")[0]) : null;
                    text = new StringBuilder();
                } else if (line.isEmpty()) {
                    flushCue(start, end, text);
                    start = null; end = null; text = new StringBuilder();
                } else if (start != null && !line.matches("\\d+")
                        && !line.startsWith("WEBVTT") && !line.startsWith("NOTE")) {
                    if (text.length() > 0) text.append(' ');
                    text.append(clean(line));
                }
            }
            flushCue(start, end, text);
        }
        lastCue = -2;
    }

    private void flushCue(Long start, Long end, StringBuilder text) {
        if (start != null && end != null && text.length() > 0) {
            cueTimes.add(new long[]{start, end});
            cueTexts.add(text.toString());
        }
    }

    private Long parseTime(String s) {
        try {
            s = s.trim().replace(',', '.');
            String[] p = s.split(":");
            double sec = Double.parseDouble(p[p.length - 1]);
            long ms = (long) (sec * 1000);
            if (p.length >= 2) ms += Long.parseLong(p[p.length - 2]) * 60000;
            if (p.length >= 3) ms += Long.parseLong(p[p.length - 3]) * 3600000;
            return ms;
        } catch (Throwable t) { return null; }
    }

    private String clean(String s) {
        return s.replaceAll("<[^>]+>", "").replaceAll("\\{[^}]+}", "").trim();
    }

    // ---------- web ----------
    private void showWeb(String url) {
        stopPlayer();
        LinearLayout col = column();
        LinearLayout bar = new LinearLayout(this);
        bar.addView(btn("←", v -> showHome()));
        EditText address = new EditText(this);
        address.setText(url);
        address.setSingleLine(true);
        address.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(address);
        bar.addView(btn("اذهب", v -> {
            String u = address.getText().toString().trim();
            if (!u.startsWith("http")) u = "https://" + u;
            webView.loadUrl(u);
        }));
        bar.addView(btn("ترجم الصفحة", v -> webView.evaluateJavascript(PAGE_TRANSLATE_JS, null)));
        col.addView(bar);
        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void cue(String text) {
                handler.post(() -> {
                    if (text == null || text.equals(webLastCue)) return;
                    webLastCue = text;
                    webOrig.setText(text);
                    webTrans.setText("…");
                    translate(text, ar -> { if (text.equals(webLastCue)) webTrans.setText(ar); });
                });
            }
        }, "GoTubeExplore");
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String u) {
                address.setText(u);
                view.evaluateJavascript(CAPTION_JS, null);
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
        col.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        webOrig = subtitle(18, Color.WHITE);
        webTrans = subtitle(16, Color.rgb(255, 213, 79));
        webOrig.setBackgroundColor(Color.argb(200, 0, 0, 0));
        webTrans.setBackgroundColor(Color.argb(200, 0, 0, 0));
        col.addView(webOrig);
        col.addView(webTrans);
        setContentView(col);
        webView.loadUrl(url);
    }

    private static final String CAPTION_JS =
            "(function(){if(window.__gtExplore)return;window.__gtExplore=1;"
            + "setInterval(function(){try{var vs=document.querySelectorAll('video');"
            + "for(var i=0;i<vs.length;i++){var v=vs[i];if(!v.textTracks)continue;"
            + "for(var j=0;j<v.textTracks.length;j++){var t=v.textTracks[j];"
            + "if(t.mode==='disabled')t.mode='hidden';"
            + "var c=t.activeCues;if(c&&c.length){var s='';"
            + "for(var k=0;k<c.length;k++)s+=(c[k].text||'')+' ';"
            + "s=s.replace(/<[^>]+>/g,'').trim();"
            + "if(s){GoTubeExplore.cue(s);return;}}}}"
            + "}catch(e){}},400);})()";

    private static final String PAGE_TRANSLATE_JS =
            "(function(){var els=document.querySelectorAll('p,h1,h2,h3,li');var n=0;"
            + "els.forEach(function(el){if(n>60||el.dataset.gtTr)return;"
            + "var t=(el.innerText||'').trim();if(t.length<3||t.length>800)return;"
            + "el.dataset.gtTr=1;n++;"
            + "fetch('https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ar&dt=t&q='"
            + "+encodeURIComponent(t)).then(function(r){return r.json()}).then(function(j){"
            + "var ar='';(j[0]||[]).forEach(function(p){if(p[0])ar+=p[0]});"
            + "if(ar&&ar!==t){var d=document.createElement('div');"
            + "d.style.cssText='color:#1565c0;font-size:0.95em;margin-top:2px';"
            + "d.dir='rtl';d.textContent=ar;el.appendChild(d);}}).catch(function(){});});})()";

    // ---------- translation ----------
    interface ArCallback { void onAr(String ar); }

    private void translate(String text, ArCallback cb) {
        String cached = translations.get(text);
        if (cached != null) { if (cb != null) cb.onAr(cached); return; }
        new Thread(() -> {
            String ar = text;
            try {
                String q = URLEncoder.encode(text, "UTF-8");
                URL url = new URL("https://translate.googleapis.com/translate_a/single"
                        + "?client=gtx&sl=auto&tl=ar&dt=t&q=" + q);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                JSONArray parts = new JSONArray(sb.toString()).getJSONArray(0);
                StringBuilder out = new StringBuilder();
                for (int i = 0; i < parts.length(); i++) {
                    JSONArray p = parts.optJSONArray(i);
                    if (p != null && !p.isNull(0)) out.append(p.getString(0));
                }
                if (out.length() > 0) ar = out.toString();
            } catch (Throwable ignored) {}
            translations.put(text, ar);
            if (cb != null) {
                final String result = ar;
                handler.post(() -> cb.onAr(result));
            }
        }).start();
    }

    // ---------- recents ----------
    private List<String[]> recent() {
        List<String[]> out = new ArrayList<>();
        String raw = prefs().getString("recent", "");
        for (String item : raw.split("\n")) {
            if (item.isEmpty()) continue;
            String[] p = item.split("\t", -1);
            if (p.length >= 2) out.add(new String[]{p[0], p[1],
                    String.valueOf(prefs().getLong("pos:" + p[0], 0))});
        }
        return out;
    }

    private void saveRecent(String uri, String name, long pos) {
        List<String[]> list = recent();
        list.removeIf(r -> r[0].equals(uri));
        list.add(0, new String[]{uri, name, String.valueOf(pos)});
        while (list.size() > 20) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String[] r : list) sb.append(r[0]).append('\t').append(r[1]).append('\n');
        prefs().edit().putString("recent", sb.toString()).apply();
    }

    private void removeRecent(String uri) {
        List<String[]> list = recent();
        list.removeIf(r -> r[0].equals(uri));
        StringBuilder sb = new StringBuilder();
        for (String[] r : list) sb.append(r[0]).append('\t').append(r[1]).append('\n');
        prefs().edit().putString("recent", sb.toString())
                .remove("pos:" + uri).remove("subs:" + uri).remove("off:" + uri).apply();
    }

    // ---------- picking ----------
    private void pick(int request, String type) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(type);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, request);
        } catch (Throwable t) {
            Toast.makeText(this, "تعذّر فتح منتقي الملفات.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Throwable ignored) {}
        if (request == REQ_VIDEO) {
            play(uri.toString(), displayName(uri));
        } else if (request == REQ_SUBS && currentUri != null) {
            String content = readText(uri);
            if (content == null) {
                Toast.makeText(this, "تعذّرت قراءة ملف الترجمة.", Toast.LENGTH_LONG).show();
                return;
            }
            parseSubs(content);
            if (cueTexts.isEmpty()) {
                Toast.makeText(this, "لم أجد سطوراً موقوتة في هذا الملف (.srt/.vtt/.lrc).",
                        Toast.LENGTH_LONG).show();
            } else {
                prefs().edit().putString("subs:" + currentUri, content).apply();
                Toast.makeText(this, "أُضيفت الترجمة: " + cueTexts.size() + " سطراً.",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && c.getString(i) != null) return c.getString(i);
            }
        } catch (Throwable ignored) {}
        return "فيديو";
    }

    private String readText(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) {
                sb.append(buf, 0, n);
                if (sb.length() > 2_000_000) break;
            }
            return sb.toString();
        } catch (Throwable t) { return null; }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) { webView.goBack(); return; }
        if (videoView != null || webView != null) { showHome(); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (videoView != null && currentUri != null) {
            try {
                prefs().edit().putLong("pos:" + currentUri,
                        videoView.getCurrentPosition()).apply();
            } catch (Throwable ignored) {}
        }
    }

    // ---------- small view helpers ----------
    private LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16), dp(16), dp(16));
        return col;
    }

    private TextView title(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(24);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView section(String s) {
        TextView t = body(s);
        t.setTextSize(18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(16), 0, dp(8));
        return t;
    }

    private TextView body(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private TextView subtitle(int size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        t.setBackgroundColor(Color.argb(220, 30, 30, 30));
        return t;
    }

    private Button btn(String s, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        return b;
    }

    private Button card(String heading, String sub, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(heading + "\n" + sub);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(8));
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
