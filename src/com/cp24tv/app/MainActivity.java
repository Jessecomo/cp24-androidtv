package com.cp24tv.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Single-purpose Android TV app: opens straight into the CP24 live stream, full screen.
 *
 * Remote controls:
 *   Arrows       -> show the player controls and move a highlight between buttons
 *   OK / Center  -> press the highlighted button, or play / pause if none is highlighted
 *   Play/Pause   -> play / pause
 *   Back         -> close a player menu / hide the highlight, otherwise exit the app
 */
public class MainActivity extends Activity {

    private static final String STREAM_URL =
            "https://embed.jasperplayer.com?brand=CP24&destination=cp24_web&language=EN&contentId=68595";

    // Sent as the Referer, matching how the player is embedded on cp24.com.
    private static final String REFERER = "https://www.cp24.com/";

    // assets/player.js: auto-play plus remote-control navigation of the player's buttons.
    private String playerJs = "";

    private FrameLayout root;
    private WebView web;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);

        try {
            java.io.InputStream in = getAssets().open("player.js");
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            in.close();
            playerJs = buf.toString("UTF-8");
        } catch (java.io.IOException e) {
            playerJs = "";
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        }
        // Present as a regular desktop Chrome so the player serves its normal web stream.
        s.setUserAgentString(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(playerJs, null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                // Allow protected (DRM) media playback if the player asks for it.
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        for (String r : request.getResources()) {
                            if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(r)) {
                                request.grant(new String[]{r});
                                return;
                            }
                        }
                        request.deny();
                    }
                });
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView = view;
                customViewCallback = callback;
                root.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                web.setVisibility(View.GONE);
                hideSystemUi();
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                root.removeView(customView);
                customView = null;
                web.setVisibility(View.VISIBLE);
                if (customViewCallback != null) customViewCallback.onCustomViewHidden();
                customViewCallback = null;
                hideSystemUi();
            }
        });

        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        hideSystemUi();

        loadStream();
    }

    private void loadStream() {
        java.util.Map<String, String> headers = new java.util.HashMap<String, String>();
        headers.put("Referer", REFERER);
        web.loadUrl(STREAM_URL, headers);
        web.requestFocus();
    }

    private void tapCenter() {
        View target = customView != null ? customView : web;
        float x = target.getWidth() / 2f, y = target.getHeight() / 2f;
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0);
        target.dispatchTouchEvent(down);
        target.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
    }

    /** Calls window.__cp24.<fn>(arg) in the page; runs fallback if the page didn't handle it. */
    private void callPlayer(String call, final Runnable fallback) {
        if (web == null || customView != null) { if (fallback != null) fallback.run(); return; }
        web.evaluateJavascript("(window.__cp24 ? window.__cp24." + call + " : 'none')",
                new android.webkit.ValueCallback<String>() {
                    @Override public void onReceiveValue(String result) {
                        if (fallback != null && (result == null || !result.contains("handled"))) {
                            fallback.run();
                        }
                    }
                });
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) {
                    String dir = code == KeyEvent.KEYCODE_DPAD_UP ? "up"
                            : code == KeyEvent.KEYCODE_DPAD_DOWN ? "down"
                            : code == KeyEvent.KEYCODE_DPAD_LEFT ? "left" : "right";
                    callPlayer("nav('" + dir + "')", null);
                }
                return true;

            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                // Presses the highlighted player button, or play/pause if none is highlighted.
                if (down && event.getRepeatCount() == 0) {
                    callPlayer("ok()", new Runnable() { @Override public void run() { tapCenter(); } });
                }
                return true;

            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (down && event.getRepeatCount() == 0) tapCenter();
                return true;

            case KeyEvent.KEYCODE_BACK:
                // Closes a player menu / leaves button navigation first, then exits the app.
                if (down && event.getRepeatCount() == 0) {
                    callPlayer("back()", new Runnable() { @Override public void run() { finish(); } });
                }
                return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    // No pausing in onPause: the Shield's Menu sidebar and other overlays pause the
    // activity while it is still on screen, and the stream should keep playing under them.

    @Override
    protected void onStop() {
        super.onStop();
        // Actually leaving the app (Home, another app) stops the stream; coming back
        // starts it fresh at the live edge.
        if (web != null) {
            web.onPause();
            web.pauseTimers();
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            root.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
