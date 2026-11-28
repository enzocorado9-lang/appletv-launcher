package com.example.tvlauncher

import android.content.ComponentName

data class AppInfo(
    val label: String,
    val packageName: String,
    val component: ComponentName
) {
    val key: String get() = component.flattenToShortString()
}
