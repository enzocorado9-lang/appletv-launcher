package com.example.tvlauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        private const val COLUMNS = AppRepository.DOCK_SIZE   // grade alinhada ao dock
        private const val SIDE_MARGIN_DP = 40                 // margem segura de overscan
        private const val DOCK_PADDING_DP = 8
        private const val REQ_WALLPAPER = 1001
    }

    private lateinit var wallpaperView: ImageView
    private lateinit var scrim: View
    private lateinit var wifiIcon: ImageView
    private lateinit var wifiText: TextView
    private lateinit var dockList: RecyclerView
    private lateinit var gridList: RecyclerView

    private lateinit var iconLoader: IconLoader
    private lateinit var dockAdapter: AppAdapter
    private lateinit var gridAdapter: AppAdapter

    private val io = Executors.newSingleThreadExecutor()
    private val wallpaperFile by lazy { File(filesDir, "wallpaper.jpg") }
    private val connectivity by lazy { getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager }
    private var initialFocusDone = false

    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { runOnUiThread { updateNetwork() } }
        override fun onLost(network: Network) { runOnUiThread { updateNetwork() } }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            runOnUiThread { updateNetwork() }
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { reloadApps() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wallpaperView = findViewById(R.id.wallpaper)
        scrim = findViewById(R.id.scrim)
        wifiIcon = findViewById(R.id.wifiIcon)
        wifiText = findViewById(R.id.wifiText)
        dockList = findViewById(R.id.dockList)
        gridList = findViewById(R.id.gridList)

        val dm = resources.displayMetrics
        val dockItemWidth =
            ((dm.widthPixels - 2 * (SIDE_MARGIN_DP + DOCK_PADDING_DP) * dm.density) / COLUMNS).toInt()

        iconLoader = IconLoader(packageManager)
        dockAdapter = AppAdapter(iconLoader, dockItemWidth, ::launchApp)
        gridAdapter = AppAdapter(iconLoader, ViewGroup.LayoutParams.MATCH_PARENT, ::launchApp)

        dockList.apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = dockAdapter
            itemAnimator = null
            setHasFixedSize(true)
        }
        gridList.apply {
            layoutManager = GridLayoutManager(this@MainActivity, COLUMNS)
            adapter = gridAdapter
            itemAnimator = null
            setHasFixedSize(true)
        }

        loadWallpaper()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
        try {
            connectivity.registerDefaultNetworkCallback(netCallback)
        } catch (e: Exception) {
            // sem permissão/serviço: mantém o estado atual
        }
        updateNetwork()
        reloadApps()
    }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(packageReceiver) } catch (e: IllegalArgumentException) { }
        try { connectivity.unregisterNetworkCallback(netCallback) } catch (e: Exception) { }
    }

    override fun onDestroy() {
        super.onDestroy()
        iconLoader.shutdown()
        io.shutdownNow()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }

    // ---------- Apps ----------

    private fun reloadApps() {
        io.execute {
            val all = AppRepository.loadApps(this)
            val dock = AppRepository.buildDock(all)
            runOnUiThread { if (!isDestroyed) applyApps(all, dock) }
        }
    }

    private fun applyApps(all: List<AppInfo>, dock: List<AppInfo>) {
        gridAdapter.submit(all)
        dockAdapter.submit(dock)
        if (!initialFocusDone && dock.isNotEmpty()) {
            initialFocusDone = true
            dockList.doOnPreDraw { focusDockNow() }
        }
    }

    private fun focusDockNow() {
        dockList.findViewHolderForAdapterPosition(0)
            ?.itemView?.findViewById<View>(R.id.card)?.requestFocus()
    }

    private fun launchApp(app: AppInfo) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.launch_error, Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Rede ----------

    private fun updateNetwork() {
        val net = connectivity.activeNetwork
        val caps = if (net != null) connectivity.getNetworkCapabilities(net) else null
        val text: Int
        val online: Boolean
        when {
            caps == null -> { text = R.string.net_offline; online = false }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> { text = R.string.net_wifi; online = true }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> { text = R.string.net_ethernet; online = true }
            else -> { text = R.string.net_connected; online = true }
        }
        wifiText.setText(text)
        wifiIcon.alpha = if (online) 1f else 0.35f
    }

    // ---------- Papel de parede ----------
    // MENU (toque): escolher imagem | MENU (segurar): voltar ao gradiente

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            event?.startTracking()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            wallpaperFile.delete()
            loadWallpaper()
            Toast.makeText(this, R.string.wallpaper_reset, Toast.LENGTH_SHORT).show()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU && event != null && event.isTracking && !event.isCanceled) {
            pickWallpaper()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    @Suppress("DEPRECATION")
    private fun pickWallpaper() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
        try {
            startActivityForResult(intent, REQ_WALLPAPER)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.wallpaper_no_picker, Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_WALLPAPER || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        io.execute {
            try {
                val dm = resources.displayMetrics
                val bmp = decodeSampled({ contentResolver.openInputStream(uri) }, dm.widthPixels, dm.heightPixels)
                if (bmp != null) {
                    FileOutputStream(wallpaperFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    bmp.recycle()
                    runOnUiThread { loadWallpaper() }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, R.string.wallpaper_error, Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun loadWallpaper() {
        if (!wallpaperFile.exists()) {
            wallpaperView.setImageDrawable(null)
            wallpaperView.visibility = View.GONE
            scrim.visibility = View.GONE
            return
        }
        io.execute {
            val dm = resources.displayMetrics
            val bmp = try {
                decodeSampled({ wallpaperFile.inputStream() }, dm.widthPixels, dm.heightPixels)
            } catch (e: Exception) { null }
            runOnUiThread {
                if (bmp != null && !isDestroyed) {
                    wallpaperView.setImageBitmap(bmp)
                    wallpaperView.visibility = View.VISIBLE
                    scrim.visibility = View.VISIBLE
                }
            }
        }
    }

    /** Decodifica reduzindo ao tamanho da tela e em RGB_565 (metade da memória). */
    private fun decodeSampled(open: () -> InputStream?, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return open()?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    // ---------- Navegação ----------

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // HOME pressionado com o launcher já aberto: volta ao topo
        gridList.scrollToPosition(0)
        focusDockNow()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // Launcher não fecha; apenas volta ao topo
        gridList.scrollToPosition(0)
        focusDockNow()
    }
}
