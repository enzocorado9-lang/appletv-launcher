package com.example.tvlauncher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val iconLoader: IconLoader,
    private val itemWidthPx: Int,               // ViewGroup.LayoutParams.MATCH_PARENT para grade
    private val onLaunch: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    companion object {
        private const val FOCUS_SCALE = 1.12f
        private const val ANIM_MS = 160L
        private const val CORNER_DP = 16f
    }

    private var items: List<AppInfo> = emptyList()

    fun submit(list: List<AppInfo>) {
        if (items == list) return
        items = list
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        v.layoutParams = RecyclerView.LayoutParams(itemWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = items[position]
        h.boundKey = app.key
        h.label.text = app.label
        h.banner.setImageDrawable(null)
        h.icon.setImageDrawable(null)
        h.banner.visibility = View.GONE
        h.icon.visibility = View.GONE

        iconLoader.load(app) { r ->
            if (h.boundKey != app.key) return@load
            val d = r.drawable.constantState?.newDrawable()?.mutate() ?: r.drawable
            if (r.isBanner) {
                h.banner.setImageDrawable(d)
                h.banner.visibility = View.VISIBLE
                h.icon.visibility = View.GONE
            } else {
                h.icon.setImageDrawable(d)
                h.icon.visibility = View.VISIBLE
                h.banner.visibility = View.GONE
            }
        }
    }

    override fun onViewRecycled(h: VH) {
        h.card.animate().cancel()
        h.card.scaleX = 1f
        h.card.scaleY = 1f
        h.label.animate().cancel()
        h.label.alpha = 0f
        h.itemView.translationZ = 0f
        h.boundKey = null
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val card: View = view.findViewById(R.id.card)
        val banner: ImageView = view.findViewById(R.id.banner)
        val icon: ImageView = view.findViewById(R.id.icon)
        val label: TextView = view.findViewById(R.id.label)
        var boundKey: String? = null

        init {
            val radius = CORNER_DP * view.resources.displayMetrics.density
            card.outlineProvider = RoundedOutline(radius)
            card.clipToOutline = true

            card.setOnFocusChangeListener { _, hasFocus -> animateFocus(hasFocus) }
            card.setOnClickListener {
                items.getOrNull(bindingAdapterPosition)?.let(onLaunch)
            }
        }

        private fun animateFocus(hasFocus: Boolean) {
            val s = if (hasFocus) FOCUS_SCALE else 1f
            card.animate()
                .scaleX(s).scaleY(s)
                .setDuration(ANIM_MS)
                .setInterpolator(DecelerateInterpolator())
                .start()
            label.animate()
                .alpha(if (hasFocus) 1f else 0f)
                .setDuration(ANIM_MS)
                .start()
            // Traz o item focado para frente dos vizinhos
            itemView.translationZ = if (hasFocus) 8f else 0f
        }
    }
}
