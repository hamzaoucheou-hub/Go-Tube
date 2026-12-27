package com.hamza.gotube.mod;

import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.util.Locale;

/**
 * Brave-style YouTube ad blocking inside the YouTube WebView (GoTube 1.6):
 *  1. Network: block known ad/tracker hosts and ad endpoints
 *     (shouldInterceptRequest), without touching playback/sign-in traffic.
 *  2. Pruning: strip adPlacements/playerAds/adSlots from player responses
 *     (JSON.parse hook + fetch wrapper for /youtubei/v1/player + the
 *     ytInitialPlayerResponse object), like Brave's scriptlets.
 *  3. Cosmetic: hide ad slots/banners/overlay/companion/Shorts ads and
 *     click "Skip ad" as soon as it appears.
 *  4. Stop, never speed: an ad that still slips through is muted,
 *     hidden, skipped and seeked to its end (2.0); playback rate is
 *     forced to 1 and normal volume/mute restored afterwards.
 *  5. Playback-intent tracker used by ResumeHook so returning from
 *     AnkiDroid / the word dialog resumes video+sound only when the user
 *     had it playing.
 *
 * Honest limit: ads served from YouTube's own domain inside the media
 * stream itself cannot all be removed this way; this removes the vast
 * majority of pre/mid-roll placements, overlays and trackers.
 */
public final class YtAdBlockHook {
    private YtAdBlockHook() {}

    private static final String[] BLOCKED_HOST_PARTS = {
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "google-analytics.com", "googletagmanager.com", "googletagservices.com",
            "adservice.google.", "pagead2.googlesyndication.com",
            "googleads.g.doubleclick.net", "ads.youtube.com",
            "innovid.com", "adform.net", "adsrvr.org", "amazon-adsystem.com",
            "scorecardresearch.com", "quantserve.com", "criteo.com",
            "static.doubleclick.net", "googleads.", "ads.google.",
            "ad.doubleclick.net", "pagead.", "afs.googlesyndication.com",
            "taboola.com", "outbrain.com", "pubmatic.com", "rubiconproject.com",
    };

    private static final String[] BLOCKED_PATH_PARTS = {
            "/pagead/", "/api/stats/ads", "/ptracking", "/pcs/activeview",
            "/get_midroll_info", "/youtubei/v1/player/ad_break",
            "/api/stats/ads", "/pagead/ads", "/ads?", "adformat=",
            "googleads", "ad_status", "/generate_204?ad",
    };

    /** Returns an empty response for ad/tracker requests, else null. */
    public static WebResourceResponse intercept(WebView view, WebResourceRequest request) {
        try {
            if (request == null || request.getUrl() == null) return null;
            Uri uri = request.getUrl();
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.US);
            String url = uri.toString().toLowerCase(Locale.US);
            // Never interfere with playback, sign-in or the app's own data.
            if (host.endsWith("googlevideo.com")
                    || url.contains("videoplayback")
                    || host.contains("accounts.google.")
                    || host.contains("accounts.youtube.")
                    || url.contains("/youtubei/v1/player")
                    || url.contains("/youtubei/v1/next")
                    || url.contains("/youtubei/v1/browse")
                    || url.contains("/youtubei/v1/search")) {
                return null;
            }
            for (String part : BLOCKED_HOST_PARTS) {
                if (host.contains(part)) return empty();
            }
            if (host.contains("youtube.") || host.contains("google.")) {
                for (String part : BLOCKED_PATH_PARTS) {
                    if (url.contains(part)) return empty();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8",
                new ByteArrayInputStream(new byte[0]));
    }

    /** Injects pruning + cosmetic hiding + skip-click + intent tracker. */
    public static void install(WebView view) {
        try {
            if (view != null) view.evaluateJavascript(SCRIPT, null);
        } catch (Throwable ignored) {
        }
    }

    static final String SCRIPT =
            "(function(){try{"
            + "if(window.__gtAdBlock20)return;window.__gtAdBlock20=1;"
            // --- pruning helpers ---
            + "var ADKEYS={adPlacements:1,playerAds:1,adSlots:1,adBreakHeartbeatParams:1,adBreakParams:1,adBreakServiceRenderer:1,playerAdParams:1,adParams:1};"
            + "function prune(o,d){if(!o||typeof o!=='object'||d>8)return o;"
            + "try{for(var k in o){if(ADKEYS[k]){delete o[k];}"
            + "else if(o[k]&&typeof o[k]==='object')prune(o[k],d+1);}}catch(e){}return o;}"
            // JSON.parse hook: player responses parsed by the page lose ads.
            + "var _parse=JSON.parse;"
            + "JSON.parse=function(t,r){var v=_parse.call(JSON,t,r);"
            + "try{if(v&&(v.adPlacements||v.playerAds||v.adSlots))prune(v,0);}catch(e){}return v;};"
            // fetch wrapper: prune /youtubei/v1/player responses only.
            + "if(window.fetch&&!window.__gtFetch){window.__gtFetch=1;var _fetch=window.fetch;"
            + "window.fetch=function(input,init){var url='';try{url=typeof input==='string'?input:(input&&input.url)||'';}catch(e){}"
            + "var p=_fetch.apply(this,arguments);"
            + "if(url.indexOf('/youtubei/v1/player')<0)return p;"
            + "return p.then(function(res){try{var c=res.clone();"
            + "return c.text().then(function(t){try{var j=_parse(t);prune(j,0);"
            + "return new Response(JSON.stringify(j),{status:res.status,statusText:res.statusText,headers:res.headers});"
            + "}catch(e){return res;}});}catch(e){return res;}});};}"
            // Initial page-load player response.
            + "var tries=0;var iv=setInterval(function(){tries++;"
            + "try{if(window.ytInitialPlayerResponse)prune(window.ytInitialPlayerResponse,0);}catch(e){}"
            + "if(tries>40)clearInterval(iv);},500);"
            // --- cosmetic hiding ---
            + "var css='ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,"
            + "ytd-promoted-sparkles-web-renderer,ytd-promoted-video-renderer,"
            + "ytd-display-ad-renderer,ytd-companion-slot-renderer,"
            + "ytd-action-companion-ad-renderer,ytd-banner-promo-renderer,"
            + "#masthead-ad,#player-ads,.ytp-ad-overlay-container,.ytp-ad-overlay-slot,"
            + ".ytp-ad-image-overlay,.ytp-ad-text-overlay,ytm-companion-slot,"
            + "ytm-promoted-video-renderer,.ad-container,.video-ads,"
            + "ytd-reel-video-renderer[is-ad],.ytp-ad-module,"
            + "ytm-promoted-sparkles-web-renderer,ytm-display-ad-renderer,"
            + "ytm-ad-slot-renderer,.ytp-ad-player-overlay,"
            + ".ytp-ad-player-overlay-instream-info,.ytp-ad-text,"
            + ".ytp-ad-preview-container,.ytp-ad-message-container,"
            + "ytm-companion-ad-renderer,ytm-in-feed-ad-layout-renderer"
            + "{display:none!important;}';"
            + "function addCss(){try{if(document.getElementById('gt-ad-css'))return;"
            + "var s=document.createElement('style');s.id='gt-ad-css';s.textContent=css;"
            + "(document.head||document.documentElement).appendChild(s);}catch(e){}}"
            + "addCss();document.addEventListener('DOMContentLoaded',addCss);"
            // --- stop ads, never play/speed them (2.0) ---
            // Any ad that slips through is muted, hidden, skipped
            // instantly, and seeked to its end so it does not play
            // at all. Playback rate is forced back to 1 (no x2).
            // Normal volume/mute/rate restored when the ad ends.
            + "window.__gtAdActive=false;"
            + "setInterval(function(){try{"
            + "var player=document.querySelector('#movie_player')"
            + "||document.querySelector('.html5-video-player');"
            + "var adShowing=!!(player&&player.classList"
            + "&&player.classList.contains('ad-showing'))"
            + "||!!document.querySelector('.ytp-ad-player-overlay,"
            + ".ytp-ad-module .ytp-ad-overlay-container');"
            + "var b=document.querySelector('.ytp-ad-skip-button,"
            + ".ytp-skip-ad-button,.ytp-ad-skip-button-modern,"
            + "button.ytp-ad-skip-button-modern,"
            + ".ytmAdSkipButton,.ad-skip-button');"
            + "if(b)b.click();"
            + "var c=document.querySelector("
            + "'.ytp-ad-overlay-close-button');if(c)c.click();"
            + "var vs=document.querySelectorAll('video');"
            + "if(adShowing){window.__gtAdActive=true;"
            + "for(var i=0;i<vs.length;i++){var v=vs[i];try{"
            + "v.muted=true;v.playbackRate=1;"
            + "v.style.visibility='hidden';"
            + "if(isFinite(v.duration)&&v.duration>0"
            + "&&v.currentTime<v.duration-0.2){"
            + "v.currentTime=v.duration;}"
            + "}catch(e){}}"
            + "var ov=document.querySelectorAll("
            + "'.ytp-ad-player-overlay,.ytp-ad-overlay-container,"
            + ".ytp-ad-module');"
            + "for(var j=0;j<ov.length;j++)"
            + "ov[j].style.display='none';"
            + "}else if(window.__gtAdActive){"
            + "window.__gtAdActive=false;"
            + "for(var k=0;k<vs.length;k++){var vv=vs[k];try{"
            + "vv.style.visibility='';vv.playbackRate=1;"
            + "vv.muted=window.__gtMuted===true;"
            + "if(window.__gtVol>0)vv.volume=window.__gtVol;"
            + "}catch(e){}}}"
            + "}catch(e){}},250);"
            // --- playback intent tracker (for ResumeHook) ---
            + "window.__gtIntent=false;window.__gtMuted=false;window.__gtVol=1;"
            + "var lastTouch=0;"
            + "['touchstart','click','keydown'].forEach(function(ev){"
            + "document.addEventListener(ev,function(){lastTouch=Date.now();},true);});"
            + "function hookVideo(v){if(!v||v.__gtHooked)return;v.__gtHooked=1;"
            + "v.addEventListener('play',function(){window.__gtIntent=true;"
            + "window.__gtMuted=v.muted;window.__gtVol=v.volume;});"
            + "v.addEventListener('volumechange',function(){"
            + "if(!v.paused){window.__gtMuted=v.muted;window.__gtVol=v.volume;}});"
            + "v.addEventListener('pause',function(){"
            + "if(document.hidden||window.__gtLeaving)return;"
            + "if(Date.now()-lastTouch<900)window.__gtIntent=false;});"
            + "v.addEventListener('ended',function(){window.__gtIntent=false;});}"
            + "setInterval(function(){try{var vs=document.querySelectorAll('video');"
            + "for(var i=0;i<vs.length;i++)hookVideo(vs[i]);}catch(e){}},700);"
            + "}catch(e){}})();";
}
