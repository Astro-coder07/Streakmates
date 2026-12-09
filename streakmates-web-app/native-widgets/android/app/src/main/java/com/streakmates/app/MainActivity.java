package com.streakmates.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import org.json.JSONObject;

import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.Collections;

public class MainActivity extends Activity {
    private static final String START_URL = "https://tracker-37e6e.web.app/";
    private static final String TRUSTED_ORIGIN = "https://tracker-37e6e.web.app";
    private static final String BRIDGE_NAME = "StreakmatesNativeBridge";
    private static final String BRIDGE_SCRIPT = "(function(){"
            + "var nativeBridge=window." + BRIDGE_NAME + ";"
            + "if(!nativeBridge||typeof nativeBridge.postMessage!=='function')return;"
            + "window.StreakmatesWidget=window.StreakmatesWidget||{};"
            + "window.StreakmatesWidget.updateSnapshot=function(payload){"
            + "nativeBridge.postMessage(String(payload));"
            + "};"
            + "})();";
    private static final String AUTH_BRIDGE_NAME = "StreakmatesAuthBridge";
    private static final String NOTIFY_BRIDGE_NAME = "StreakmatesNotifyBridge";
    private static final int REQ_NOTIF = 2;
    public static volatile boolean visible = false;
    private static final int FILE_REQUEST = 1;
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private boolean hasDocumentStartScript;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        webView.setBackgroundColor(getColor(R.color.app_background));
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(
                    webView,
                    BRIDGE_NAME,
                    Collections.singleton(TRUSTED_ORIGIN),
                    (view, message, sourceOrigin, isMainFrame, replyProxy) ->
                            receiveSnapshot(message, sourceOrigin, isMainFrame));
            WebViewCompat.addWebMessageListener(
                    webView,
                    AUTH_BRIDGE_NAME,
                    Collections.singleton(TRUSTED_ORIGIN),
                    (view, message, sourceOrigin, isMainFrame, replyProxy) -> {
                        String data = message.getData();
                        if (isMainFrame && isTrustedOrigin(sourceOrigin)
                                && data != null && data.startsWith("google:")) {
                            startGoogleSignIn(data.substring(7));
                        }
                    });
            WebViewCompat.addWebMessageListener(
                    webView,
                    NOTIFY_BRIDGE_NAME,
                    Collections.singleton(TRUSTED_ORIGIN),
                    (view, message, sourceOrigin, isMainFrame, replyProxy) -> {
                        if (isMainFrame && isTrustedOrigin(sourceOrigin)) {
                            final String data = message.getData();
                            runOnUiThread(() -> handleNotifyMessage(data));
                        }
                    });
            hasDocumentStartScript =
                    WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
            if (hasDocumentStartScript) {
                WebViewCompat.addDocumentStartJavaScript(
                        webView, BRIDGE_SCRIPT, Collections.singleton(TRUSTED_ORIGIN));
            }
        } else {
            Toast.makeText(this, "Update Android System WebView to enable widget sync.", Toast.LENGTH_LONG).show();
        }

        // Needed for confirm()/prompt() dialogs and for file upload buttons.
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                boolean acceptsPdf = false;
                for (String type : params.getAcceptTypes()) {
                    acceptsPdf |= type.contains("pdf");
                }
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType(acceptsPdf ? "*/*" : "image/*");
                if (acceptsPdf) {
                    intent.putExtra(Intent.EXTRA_MIME_TYPES,
                            new String[]{"application/pdf", "image/*"});
                }
                try {
                    startActivityForResult(intent, FILE_REQUEST);
                } catch (android.content.ActivityNotFoundException exception) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (!hasDocumentStartScript && isTrustedOrigin(Uri.parse(url))) {
                    view.evaluateJavascript(BRIDGE_SCRIPT, null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (isTrustedOrigin(uri)) {
                    return false;
                }
                if (!request.isForMainFrame()) {
                    // Let embedded HTTPS frames load; the widget bridge rejects them anyway.
                    return !"https".equalsIgnoreCase(uri.getScheme());
                }
                openExternal(uri);
                return true;
            }
        });

        if (savedInstanceState == null) {
            webView.loadUrl(START_URL);
        } else {
            webView.restoreState(savedInstanceState);
            if (webView.getUrl() == null) {
                webView.loadUrl(START_URL);
            }
        }
    }

    private void startGoogleSignIn(String webClientId) {
        if (webClientId == null || !webClientId.endsWith(".apps.googleusercontent.com")) {
            deliverGoogleResult(null, "Google sign-in is not set up yet.", false);
            return;
        }
        runOnUiThread(() -> {
            GetSignInWithGoogleOption option =
                    new GetSignInWithGoogleOption.Builder(webClientId).build();
            GetCredentialRequest request =
                    new GetCredentialRequest.Builder().addCredentialOption(option).build();
            CredentialManager.create(this).getCredentialAsync(
                    this, request, null, ContextCompat.getMainExecutor(this),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(GetCredentialResponse result) {
                            try {
                                if (result.getCredential() instanceof CustomCredential
                                        && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                        .equals(result.getCredential().getType())) {
                                    GoogleIdTokenCredential cred = GoogleIdTokenCredential
                                            .createFrom(result.getCredential().getData());
                                    deliverGoogleResult(cred.getIdToken(), null, false);
                                } else {
                                    deliverGoogleResult(null, "Unexpected Google response.", false);
                                }
                            } catch (Exception e) {
                                deliverGoogleResult(null, "Could not read Google sign-in.", false);
                            }
                        }

                        @Override
                        public void onError(GetCredentialException e) {
                            boolean cancelled = e instanceof GetCredentialCancellationException;
                            deliverGoogleResult(null, cancelled ? "Sign-in was cancelled."
                                    : "Google sign-in failed (" + e.getType() + "). Check the Android OAuth client setup.",
                                    cancelled);
                        }
                    });
        });
    }

    private void deliverGoogleResult(String idToken, String error, boolean cancelled) {
        runOnUiThread(() -> {
            if (webView == null || !isTrustedOrigin(Uri.parse(String.valueOf(webView.getUrl())))) {
                return;
            }
            try {
                JSONObject json = new JSONObject();
                if (idToken != null) json.put("idToken", idToken);
                if (error != null) json.put("error", error);
                json.put("cancelled", cancelled);
                webView.evaluateJavascript(
                        "window.__nativeGoogleResult&&window.__nativeGoogleResult(" + json + ");", null);
            } catch (Exception ignored) {
            }
        });
    }

    // ---- Notifications (permission, local alerts, push token) ----
    private SharedPreferences nativePrefs() {
        return getSharedPreferences("sm_native", MODE_PRIVATE);
    }

    private String currentNotifPerm() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return nativePrefs().getBoolean("notif_asked", false) ? "denied" : "default";
        }
        return NotificationManagerCompat.from(this).areNotificationsEnabled() ? "granted" : "denied";
    }

    private void handleNotifyMessage(String data) {
        if (data == null) return;
        if (data.equals("status")) {
            deliverNotifPerm(currentNotifPerm());
        } else if (data.equals("request")) {
            requestNotifPerm();
        } else if (data.equals("token")) {
            fetchPushToken();
        } else if (data.startsWith("show:")) {
            try {
                JSONObject json = new JSONObject(data.substring(5));
                if (!visible) Notifier.show(this, json.optString("title", "Streakmates"),
                        json.optString("body", ""), json.optString("tag", ""));
            } catch (Exception ignored) {
            }
        }
    }

    private void requestNotifPerm() {
        String state = currentNotifPerm();
        if (state.equals("granted")) {
            deliverNotifPerm(state);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            boolean asked = nativePrefs().getBoolean("notif_asked", false);
            if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                openNotifSettings();
                deliverNotifPerm("denied");
                return;
            }
            nativePrefs().edit().putBoolean("notif_asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            return;
        }
        openNotifSettings();
        deliverNotifPerm("denied");
    }

    private void openNotifSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Open Settings > Apps > Streakmates > Notifications to allow alerts.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            deliverNotifPerm(ok ? "granted" : "denied");
        }
    }

    private void deliverNotifPerm(String state) {
        evalTrusted("window.__setNotifPerm&&window.__setNotifPerm(" + JSONObject.quote(state) + ");");
    }

    private void fetchPushToken() {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
                    .addOnCompleteListener(task -> {
                        String token = (task.isSuccessful() && task.getResult() != null)
                                ? task.getResult() : "";
                        deliverPushToken(token);
                    });
        } catch (Throwable e) {
            deliverPushToken("");
        }
    }

    private void deliverPushToken(String token) {
        evalTrusted("window.__nativePushToken&&window.__nativePushToken(" + JSONObject.quote(token) + ");");
    }

    private void evalTrusted(String js) {
        runOnUiThread(() -> {
            if (webView == null || !isTrustedOrigin(Uri.parse(String.valueOf(webView.getUrl())))) {
                return;
            }
            webView.evaluateJavascript(js, null);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
    }

    @Override
    protected void onPause() {
        visible = false;
        super.onPause();
    }

    private void receiveSnapshot(WebMessageCompat message, Uri sourceOrigin, boolean isMainFrame) {
        if (!isMainFrame || !isTrustedOrigin(sourceOrigin)) {
            return;
        }
        final String payload = message.getData();
        runOnUiThread(() -> {
            if (WidgetSnapshot.store(this, payload)) {
                WidgetSnapshot.updateAll(this);
            }
        });
    }

    private static boolean isTrustedOrigin(Uri uri) {
        return uri != null
                && "https".equalsIgnoreCase(uri.getScheme())
                && "tracker-37e6e.web.app".equalsIgnoreCase(uri.getHost())
                && (uri.getPort() == -1 || uri.getPort() == 443)
                && uri.getUserInfo() == null;
    }

    private void openExternal(Uri uri) {
        String scheme = uri.getScheme();
        if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            return;
        }
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri));
        } catch (android.content.ActivityNotFoundException ignored) {
            Toast.makeText(this, "No browser is available to open this link.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_REQUEST && fileCallback != null) {
            fileCallback.onReceiveValue(
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) {
            webView.saveState(outState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
