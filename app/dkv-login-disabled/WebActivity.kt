package app.rondo.drive

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast

/** Kundenportal von DKV im eigenen Fenster: Anmeldung bleibt gespeichert, Rechnungen lassen sich ansehen und als PDF laden. Das Passwort sieht nur DKV. */
class WebActivity : Activity() {
    private lateinit var w: WebView
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val url = intent.getStringExtra("url") ?: return finish(); val host = Uri.parse(url).host ?: ""
        val root = FrameLayout(this).apply { fitsSystemWindows = true }; w = WebView(this); w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { val u = r.url; if (u.scheme == "http" || u.scheme == "https") return false
                try { startActivity(if (u.scheme == "intent") Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) { }; return true }
            override fun onPageFinished(v: WebView, u: String?) { CookieManager.getInstance().flush(); if (Uri.parse(u ?: "").host == host) Store.setFlag("dkv.seen", true) } }
        w.setDownloadListener { u, agent, disp, mime, _ -> if (!u.startsWith("http")) { Toast.makeText(this, "Diese Datei lässt sich hier nicht laden, bitte in der DKV App öffnen", Toast.LENGTH_LONG).show(); return@setDownloadListener }
            val name = URLUtil.guessFileName(u, disp, mime ?: "application/pdf")
            try { getSystemService(DownloadManager::class.java).enqueue(DownloadManager.Request(Uri.parse(u)).addRequestHeader("Cookie", CookieManager.getInstance().getCookie(u) ?: "").addRequestHeader("User-Agent", agent).setMimeType(mime).setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)); Toast.makeText(this, "$name wird unter Downloads gespeichert", Toast.LENGTH_LONG).show() } catch (_: Exception) { Toast.makeText(this, "Laden hat nicht geklappt", Toast.LENGTH_LONG).show() } }
        root.addView(w); setContentView(root); if (b != null) w.restoreState(b) else w.loadUrl(url)
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); if (::w.isInitialized) w.saveState(o) }
    @Deprecated("alt") override fun onBackPressed() { if (::w.isInitialized && w.canGoBack()) w.goBack() else @Suppress("DEPRECATION") super.onBackPressed() }
    override fun onDestroy() { if (::w.isInitialized) w.destroy(); super.onDestroy() }
}
