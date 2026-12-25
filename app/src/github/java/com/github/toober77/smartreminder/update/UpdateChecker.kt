package com.github.toober77.smartreminder.update

import android.content.Context
import com.github.toober77.smartreminder.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** GitHub 最新 release 的資訊。 */
data class ReleaseInfo(
    val tag: String,
    val apkUrl: String?,
    val pageUrl: String?,
    val apkSize: Long = -1L,
) {
    /** 顯示用版本號，例如 v1.0.8。 */
    val display: String get() = "v" + UpdateChecker.stripV(tag)
}

/**
 * v1.0.8：不打擾的 GitHub Releases 檢查更新。
 * 只在主畫面或設定頁背景靜默查詢（每天最多一次），失敗安靜略過；絕不自動跳彈窗。
 */
object UpdateChecker {
    const val LATEST_URL = "https://api.github.com/repos/toober77/SmartReminder/releases/latest"
    val USER_AGENT: String get() = "SmartReminder/" + BuildConfig.VERSION_NAME
    const val DAY_MS = 24L * 60 * 60 * 1000
    private const val TIMEOUT_MS = 9_000

    fun stripV(s: String): String = s.trim().let { if (it.startsWith("v") || it.startsWith("V")) it.substring(1) else it }

    /** 解析成數字段；無法解析回傳 null。忽略 - 或 + 之後的後綴。 */
    fun parseVersion(s: String?): List<Long>? {
        if (s == null) return null
        val core = stripV(s).substringBefore('-').substringBefore('+').trim()
        if (core.isEmpty()) return null
        return core.split('.').map { p ->
            if (p.isEmpty() || !p.all { it.isDigit() }) return null
            p.toLongOrNull() ?: return null
        }
    }

    /** 數字語意比較：1.0.10 > 1.0.9。任一方無法解析視為相等（不誤判有新版）。 */
    fun compare(a: String?, b: String?): Int {
        val pa = parseVersion(a) ?: return 0
        val pb = parseVersion(b) ?: return 0
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0L }
            val y = pb.getOrElse(i) { 0L }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun isNewer(latest: String?, current: String): Boolean =
        parseVersion(latest) != null && parseVersion(current) != null && compare(latest, current) > 0

    /**
     * 解析 GitHub release JSON；格式不對回傳 null。
     * APK：assets 中 browser_download_url 以 .apk 結尾者；多個時優先檔名（或網址檔名）以 SmartReminder- 開頭的。
     */
    fun parseRelease(json: String): ReleaseInfo? {
        val o = MiniJson.obj(MiniJson.parseOrNull(json)) ?: return null
        val tag = (o["tag_name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (parseVersion(tag) == null) return null
        val page = (o["html_url"] as? String)?.takeIf { it.startsWith("https://") }
        data class Cand(val name: String, val url: String, val size: Long)
        val cands = ArrayList<Cand>()
        for (a in MiniJson.arr(o["assets"]).orEmpty()) {
            val ao = MiniJson.obj(a) ?: continue
            val url = ao["browser_download_url"] as? String ?: continue
            if (!url.startsWith("https://")) continue
            if (!url.substringBefore('?').endsWith(".apk", ignoreCase = true)) continue
            val name = (ao["name"] as? String) ?: url.substringAfterLast('/')
            cands.add(Cand(name, url, (ao["size"] as? Double)?.toLong() ?: -1L))
        }
        val pick = cands.firstOrNull { it.name.startsWith("SmartReminder-") || it.url.substringAfterLast('/').startsWith("SmartReminder-") }
            ?: cands.firstOrNull()
        return ReleaseInfo(tag, pick?.url, page, pick?.size ?: -1L)
    }

    /** 24 小時節流：從未自動檢查過、或距離上次 >= 24 小時（時鐘倒退也允許）。 */
    fun shouldAutoCheck(lastAutoCheckMs: Long, nowMs: Long): Boolean {
        if (lastAutoCheckMs <= 0L) return true
        if (nowMs < lastAutoCheckMs) return true
        return nowMs - lastAutoCheckMs >= DAY_MS
    }

    /** 向 GitHub 查最新 release；失敗丟出例外。 */
    fun fetchLatest(): ReleaseInfo {
        val c = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = TIMEOUT_MS
            c.readTimeout = TIMEOUT_MS
            c.instanceFollowRedirects = true
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", USER_AGENT)
            val code = c.responseCode
            if (code != 200) throw IOException("HTTP $code")
            val text = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseRelease(text) ?: throw IOException("bad release json")
        } finally {
            c.disconnect()
        }
    }

    private val lock = Any()

    /**
     * 背景自動檢查（主畫面／設定頁呼叫）。未滿 24 小時直接返回；失敗安靜略過。
     * 不論成功失敗都記錄嘗試時間，避免斷網時每次開畫面都重試。
     */
    fun autoCheck(ctx: Context) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            if (!shouldAutoCheck(UpdatePrefs.lastAutoCheck(ctx), now)) return
            UpdatePrefs.setLastAutoCheck(ctx, now)
            try {
                UpdatePrefs.cache(ctx, fetchLatest(), now)
            } catch (e: Exception) {
                // 安靜略過
            }
        }
    }

    /** 手動檢查（不受每天一次限制）。失敗丟出例外，由設定頁顯示錯誤。 */
    fun manualCheck(ctx: Context): ReleaseInfo {
        val r = fetchLatest()
        UpdatePrefs.cache(ctx, r, System.currentTimeMillis())
        return r
    }

    fun cached(ctx: Context): ReleaseInfo? = UpdatePrefs.cached(ctx)

    fun hasUpdate(ctx: Context): Boolean = isNewer(cached(ctx)?.tag, BuildConfig.VERSION_NAME)

    // ---------------- APK 下載 ----------------

    fun updatesDir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    fun apkFileName(tag: String) = "SmartReminder-v" + stripV(tag).replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk"

    /** 已下載好、且版本仍是目前已知最新版的 APK。 */
    fun downloadedApk(ctx: Context, tag: String): File? =
        File(updatesDir(ctx), apkFileName(tag)).takeIf { it.isFile && it.length() > 0 }

    /**
     * 下載 APK 到 cacheDir/updates/。先清掉舊暫存，寫入 .part，成功後改名成 .apk。
     * onProgress(已下載, 總大小)；總大小未知時為 -1。
     */
    fun downloadApk(ctx: Context, url: String, tag: String, onProgress: (Long, Long) -> Unit): File {
        val dir = updatesDir(ctx)
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, apkFileName(tag))
        val part = File(dir, target.name + ".part")
        var conn: HttpURLConnection? = null
        try {
            var u = url
            var hops = 0
            var c: HttpURLConnection
            while (true) {
                c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", USER_AGENT)
                val code = c.responseCode
                if (code in 300..399 && hops < 5) {
                    val loc = c.getHeaderField("Location") ?: throw IOException("redirect without location")
                    c.disconnect()
                    u = URL(URL(u), loc).toString()
                    hops++
                    continue
                }
                if (code != 200) throw IOException("HTTP $code")
                break
            }
            conn = c
            val total = c.contentLengthLong
            var read = 0L
            c.inputStream.use { inp ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        onProgress(read, total)
                    }
                }
            }
            if (total > 0 && read != total) throw IOException("incomplete download")
            if (read <= 0) throw IOException("empty download")
            if (!part.renameTo(target)) throw IOException("rename failed")
            return target
        } catch (e: Throwable) {
            part.delete()
            throw e
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }
}

/** 更新資訊快取（沿用 settings 檔與 v1.0.8 的鍵名，升級後保留已查到的資訊）。只存在於 github 發行版。 */
internal object UpdatePrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun lastAutoCheck(ctx: Context): Long = p(ctx).getLong("update_last_auto_check", 0L)
    fun setLastAutoCheck(ctx: Context, t: Long) = p(ctx).edit().putLong("update_last_auto_check", t).apply()

    fun cached(ctx: Context): ReleaseInfo? {
        val tag = p(ctx).getString("update_latest_tag", null) ?: return null
        return ReleaseInfo(tag, p(ctx).getString("update_apk_url", null), p(ctx).getString("update_page_url", null))
    }

    fun cache(ctx: Context, r: ReleaseInfo, checkedAt: Long) {
        p(ctx).edit()
            .putString("update_latest_tag", r.tag)
            .putString("update_apk_url", r.apkUrl)
            .putString("update_page_url", r.pageUrl)
            .putLong("update_cached_at", checkedAt)
            .apply()
    }
}
