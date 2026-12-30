package app.rondo.drive

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.MediaStore
import android.service.notification.NotificationListenerService
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Zugang zu dem, was gerade spielt. Android verlangt dafür die Freigabe „Benachrichtigungszugriff“; Benachrichtigungen selbst liest die App nicht. */
class Remote : NotificationListenerService() {
    companion object {
        const val YT = "com.google.android.apps.youtube.music"
        private fun me(c: Context) = ComponentName(c, Remote::class.java)
        fun allowed(c: Context) = android.provider.Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.contains(me(c).flattenToString()) == true
        fun ask(c: Context) = c.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        /** Der aktive Player, YouTube Music zuerst. */
        fun player(c: Context): MediaController? = if (!allowed(c)) null else try { c.getSystemService(MediaSessionManager::class.java).getActiveSessions(me(c)).filter { it.packageName != c.packageName }.sortedWith(compareBy({ it.playbackState?.state != PlaybackState.STATE_PLAYING }, { it.packageName != YT })).firstOrNull() } catch (_: SecurityException) { null }
        fun title(m: MediaController) = m.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
        fun artist(m: MediaController) = m.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        fun art(m: MediaController) = m.metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        fun playing(m: MediaController) = m.playbackState?.state == PlaybackState.STATE_PLAYING

        private fun open(c: Context, i: Intent) = try { c.startActivity(i.setPackage(YT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
        fun start(c: Context) = c.packageManager.getLaunchIntentForPackage(YT)?.let { c.startActivity(it); true } ?: false
        fun playlist(c: Context, id: String) = open(c, Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?list=$id")))
        fun search(c: Context, q: String) = open(c, Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, q))
    }
}

/** Gemerkte YouTube-Music-Playlists: in YouTube Music auf „Teilen“ und Rondo Drive wählen. */
object Lists {
    class Item(val id: String, val name: String)
    fun id(s: String) = Regex("(?:youtube\\.com|youtu\\.be)/\\S*[?&]list=([A-Za-z0-9_-]+)").find(s)?.groupValues?.get(1)
    fun all() = try { JSONArray(Store.get("yt", "[]")).objs().map { Item(it.optString("id"), it.optString("n")) } } catch (_: Exception) { emptyList() }
    fun put(l: List<Item>) = Store.set("yt", JSONArray(l.map { JSONObject().put("id", it.id).put("n", it.name) }).toString())
    fun name(id: String) = try { JSONObject(Net.text(Request.Builder().url("https://www.youtube.com/oembed".toHttpUrl().newBuilder().addQueryParameter("url", "https://www.youtube.com/playlist?list=$id").addQueryParameter("format", "json").build()).build())).optString("title") } catch (_: Exception) { "" }
}
