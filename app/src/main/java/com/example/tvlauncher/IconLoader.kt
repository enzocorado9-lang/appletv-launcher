package com.example.tvlauncher

import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.util.concurrent.Executors

/** Carrega banner/ícone em uma thread única, com cache pequeno (pouca RAM). */
class IconLoader(private val pm: PackageManager) {

    class Result(val drawable: Drawable, val isBanner: Boolean)

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val cache = LruCache<String, Result>(48)

    fun load(app: AppInfo, onReady: (Result) -> Unit) {
        val cached = cache.get(app.key)
        if (cached != null) {
            onReady(cached)
            return
        }
        executor.execute {
            val r = resolve(app)
            cache.put(app.key, r)
            main.post { onReady(r) }
        }
    }

    private fun resolve(app: AppInfo): Result {
        try {
            val banner = pm.getActivityBanner(app.component)
            if (banner != null) return Result(banner, true)
        } catch (e: Exception) {
            // ignora e cai para o ícone
        }
        val icon = try {
            pm.getActivityIcon(app.component)
        } catch (e: Exception) {
            pm.defaultActivityIcon
        }
        return Result(icon, false)
    }

    fun shutdown() {
        executor.shutdownNow()
    }
}
