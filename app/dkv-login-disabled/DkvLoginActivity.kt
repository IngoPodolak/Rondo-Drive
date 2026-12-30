package app.rondo.drive

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/** Nur die Anmeldeseite von DKV; die Rückleitung mit dem Code wird abgefangen, das Passwort sieht nur DKV. */
class DkvLoginActivity : Activity() {
    private lateinit var l: DkvApi.Login
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); l = DkvApi.login()
        val root = FrameLayout(this).apply { fitsSystemWindows = true }; val w = WebView(this); w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true
        w.webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = check(r.url); override fun onPageStarted(v: WebView, u: String?, i: android.graphics.Bitmap?) { u?.let { check(Uri.parse(it)) } } }
        root.addView(w); setContentView(root); w.loadUrl(l.url)
    }
    private fun check(u: Uri): Boolean { if (!u.toString().startsWith(DkvApi.BACK)) return false
        if (!isFinishing) { val c = u.getQueryParameter("code"); val ok = c != null && u.getQueryParameter("state") == l.state; setResult(if (ok) RESULT_OK else RESULT_CANCELED, Intent().putExtra("code", c).putExtra("verifier", l.verifier)); finish() }; return true }
}
