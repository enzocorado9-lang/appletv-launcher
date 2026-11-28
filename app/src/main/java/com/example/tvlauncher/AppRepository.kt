package com.example.tvlauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import java.text.Collator

object AppRepository {

    const val DOCK_SIZE = 5

    /** Candidatos por slot do dock (usa o primeiro instalado). */
    private val DOCK_CANDIDATES: List<List<String>> = listOf(
        listOf("com.google.android.youtube.tv", "com.google.android.youtube"),
        listOf("com.netflix.ninja", "com.netflix.mediaclient"),
        listOf("com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"),
        listOf("com.spotify.tv.android", "com.spotify.music"),
        listOf("com.android.tv.settings", "com.android.settings")
    )

    fun loadApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val result = LinkedHashMap<String, AppInfo>()

        // Leanback primeiro (apps de TV), depois launcher comum (apps de celular)
        val categories = arrayOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        for (category in categories) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(intent, 0)) {
                val ai = ri.activityInfo ?: continue
                if (ai.packageName == context.packageName) continue
                if (result.containsKey(ai.packageName)) continue
                val label = ri.loadLabel(pm)?.toString() ?: ai.packageName
                result[ai.packageName] = AppInfo(
                    label, ai.packageName, ComponentName(ai.packageName, ai.name)
                )
            }
        }

        // Garante o app de Configurações mesmo sem atividade LAUNCHER
        val hasSettings = DOCK_CANDIDATES.last().any { result.containsKey(it) }
        if (!hasSettings) {
            val ai = Intent(Settings.ACTION_SETTINGS).resolveActivityInfo(pm, 0)
            if (ai != null && !result.containsKey(ai.packageName)) {
                result[ai.packageName] = AppInfo(
                    ai.loadLabel(pm).toString(), ai.packageName,
                    ComponentName(ai.packageName, ai.name)
                )
            }
        }

        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        return result.values.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun buildDock(all: List<AppInfo>): List<AppInfo> {
        val byPackage = all.associateBy { it.packageName }
        val dock = ArrayList<AppInfo>(DOCK_SIZE)
        for (candidates in DOCK_CANDIDATES) {
            val app = candidates.firstNotNullOfOrNull { byPackage[it] }
            if (app != null && app !in dock) dock.add(app)
        }
        // Se faltar algum, completa com os primeiros apps encontrados
        for (app in all) {
            if (dock.size >= DOCK_SIZE) break
            if (app !in dock) dock.add(app)
        }
        return dock
    }
}
