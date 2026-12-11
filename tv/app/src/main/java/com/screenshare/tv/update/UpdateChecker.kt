package com.screenshare.tv.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONObject

/**
 * Self-hosted auto-update driven by a static manifest next to the release assets.
 *
 * Why a static manifest instead of the GitHub REST API:
 *   api.github.com/repos/.../releases/latest is rate limited to 60 requests/hour per IP
 *   for unauthenticated clients — a handful of TVs waking up together can trip it, and the
 *   old regex-based parsing silently broke whenever an asset was renamed.
 *
 * URL: https://github.com/<owner>/<repo>/releases/latest/download/latest.json
 *   (302 -> objects.githubusercontent.com; no API quota, no token)
 *
 * Manifest schema (shared with other projects of this account):
 * {
 *   "version": "1.2.0", "versionCode": 10200, "channel": "stable", "notes": "",
 *   "assets": [ { "name": "ScreenShareTV-v1.2.0.apk", "url": "…", "size": 5424957, "sha256": "…" } ],
 *   "sig": ""
 * }
 *
 * The downloaded APK is verified against the manifest sha256 before it is handed to the
 * PackageInstaller; a mismatch is treated as a failed update, never as a "retry with the
 * same bytes".
 */
object UpdateChecker {
    private const val TAG = "UpdateChecker"
    private const val MANIFEST_URL =
        "https://github.com/weiw0923/ScreenShare/releases/latest/download/latest.json"
    private const val TV_ASSET_PREFIX = "ScreenShareTV"

    data class Manifest(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val sha256: String,
    )

    fun check(service: Service, currentVersionCode: Int, onNew: (Manifest) -> Unit) {
        Thread {
            try {
                val manifest = fetchManifest() ?: return@Thread
                if (manifest.versionCode <= currentVersionCode) return@Thread
                Log.i(TAG, "update available: ${manifest.versionName} (${manifest.versionCode})")
                val apk = download(service, manifest) ?: return@Thread
                installApk(service, apk, manifest.versionName)
                onNew(manifest)
            } catch (e: Exception) {
                Log.w(TAG, "check failed: ${e.message}")
            }
        }.start()
    }

    private fun fetchManifest(): Manifest? {
        val conn = URL(MANIFEST_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 10000
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code != 200) {
                Log.w(TAG, "manifest HTTP $code")
                return null
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(text)
            val versionCode = root.optInt("versionCode", 0)
            val versionName = root.optString("version", root.optString("versionName", ""))
            val assets = root.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (!name.startsWith(TV_ASSET_PREFIX) || !name.endsWith(".apk")) continue
                val url = asset.optString("url", "")
                if (url.isBlank() || versionCode <= 0) return null
                return Manifest(versionCode, versionName, url, asset.optString("sha256", ""))
            }
            Log.w(TAG, "no $TV_ASSET_PREFIX asset in manifest")
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun download(service: Service, manifest: Manifest): File? {
        val conn = URL(manifest.apkUrl).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 5000
        conn.readTimeout = 30000
        val tmp = File.createTempFile("update", ".apk", service.cacheDir)
        try {
            val code = conn.responseCode
            if (code != 200) {
                Log.w(TAG, "apk HTTP $code")
                return null
            }
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            val expected = manifest.sha256
            if (expected.isNotBlank() && !actual.equals(expected, ignoreCase = true)) {
                Log.w(TAG, "sha256 mismatch: actual=$actual expected=$expected")
                tmp.delete()
                return null
            }
            if (expected.isBlank()) Log.w(TAG, "manifest has no sha256 — accepting over TLS only")
            Log.i(TAG, "downloaded ${tmp.length()} bytes (sha256 ok)")
            return tmp
        } catch (e: Exception) {
            Log.w(TAG, "download failed: ${e.message}")
            tmp.delete()
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun installApk(service: Service, apk: File, versionName: String) {
        try {
            val pm = service.packageManager
            if (Build.VERSION.SDK_INT >= 24) {
                val session = pm.packageInstaller.openSession(
                    pm.packageInstaller.createSession(
                        android.content.pm.PackageInstaller.SessionParams(
                            android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL
                        )
                    )
                )
                session.openWrite("screenshare", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(service, service.javaClass)
                val pi = PendingIntent.getService(
                    service, 0, intent,
                    if (Build.VERSION.SDK_INT >= 31)
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    else PendingIntent.FLAG_UPDATE_CURRENT
                )
                session.commit(pi.intentSender)
                session.close()
                notifyUser(service, "ScreenShare $versionName 更新已就绪，确认后安装")
            } else {
                @Suppress("DEPRECATION")
                val i = Intent(android.content.Intent.ACTION_INSTALL_PACKAGE).apply {
                    setDataAndType(android.net.Uri.fromFile(apk), "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                service.startActivity(i)
            }
        } catch (e: Exception) {
            Log.w(TAG, "install failed: ${e.message}")
        }
    }

    private fun notifyUser(service: Service, text: String) {
        val nm = service.getSystemService(NotificationManager::class.java)
        val n = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("update", "更新", NotificationManager.IMPORTANCE_DEFAULT)
            )
            Notification.Builder(service, "update").setContentTitle("ScreenShare")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_popup_sync).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(service).setContentTitle("ScreenShare").setContentText(text)
                .setSmallIcon(android.R.drawable.ic_popup_sync).build()
        }
        nm.notify(3001, n)
    }
}
