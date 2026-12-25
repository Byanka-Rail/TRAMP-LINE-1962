package com.byankarail.asdic;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;

/** ASDIC HUNTER 한 장짜리 HTML 을 그대로 띄우는 WebView 껍데기. 게임 파일의 보관과 갱신은 GameContent. */
public class MainActivity extends Activity {
    // main 에 올라간 게임 파일을 본다. main 에 병합하면 깔린 앱이 다음에 켜질 때 받아 간다.
    private static final String GAME_URL =
            "https://raw.githubusercontent.com/Byanka-Rail/TRAMP-LINE-1962/main/asdic-hunter/index.html";

    private WebView web;
    private GameContent content;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // 설정·복기·연습 기록(localStorage)
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false); // 소나 핑 소리
        s.setAllowFileAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setTextZoom(100);                    // 시스템 글꼴 크기 때문에 화면이 깨지지 않게

        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                String sch = u.getScheme();
                if ("http".equals(sch) || "https".equals(sch)) {
                    // 게임 밖 링크는 브라우저로
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                    return true;
                }
                return false;
            }
        });

        setContentView(web);
        hideBars();
        content = new GameContent(new File(getFilesDir(), "web"),
                () -> getAssets().open("index.html"), GAME_URL);
        loadGame();
        new Thread(this::checkUpdate).start();
    }

    private void loadGame() {
        String url;
        try { url = Uri.fromFile(content.prepare()).toString(); }
        catch (IOException e) { url = "file:///android_asset/index.html"; } // 저장 공간이 없어도 게임은 켜진다
        web.loadUrl(url);
    }

    /** 뒤에서 조용히 확인한다. 진행 중인 작전이 날아가지 않게 마음대로 다시 띄우지 않는다. */
    private void checkUpdate() {
        String found;
        try { found = content.fetch(); }
        catch (Exception e) { toast("업데이트를 확인하지 못했습니다"); return; }
        if (found == null) { toast("v" + content.current() + " 최신판입니다"); return; }
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            new AlertDialog.Builder(this)
                    .setTitle("새 판 v" + found)
                    .setMessage("업데이트를 받았습니다. 지금 적용하면 게임을 다시 불러오며, 진행 중인 작전은 끝납니다.")
                    .setPositiveButton("지금 적용", (d, w) -> loadGame())
                    .setNegativeButton("다음에 켤 때", null)
                    .show();
        });
    }

    private void toast(String msg) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        });
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    @Override
    protected void onPause() { web.onPause(); super.onPause(); }

    @Override
    protected void onResume() { super.onResume(); web.onResume(); hideBars(); }

    @Override
    public void onBackPressed() {
        // 뒤로 가기 실수로 작전이 날아가지 않게 한 번 묻는다
        new AlertDialog.Builder(this)
                .setMessage("ASDIC HUNTER 를 종료할까요?")
                .setPositiveButton("종료", (d, w) -> finish())
                .setNegativeButton("계속", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
