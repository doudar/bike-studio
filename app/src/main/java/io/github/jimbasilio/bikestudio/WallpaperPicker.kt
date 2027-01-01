package io.github.jimbasilio.bikestudio

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Customize previews stay in memory until the existing Save action commits them. */
internal class WallpaperPicker(
    private val page: View,
    private val onChanged: (HomeAppearance, HomePhoto?) -> Unit,
) {
    private val worker = Executors.newSingleThreadExecutor()
    private val previews = mutableMapOf<HomeWallpaper, Bitmap>()
    private val loadingPreviews = mutableSetOf<HomeWallpaper>()
    private var pending: Future<*>? = null
    private var closed = false
    private var currentPhoto: HomePhoto? = null
    private var attachedBar: LinearLayout? = null
    private var titleLabel: TextView? = null
    private var thumbnailStrip: HorizontalScrollView? = null
    private val thumbButtons = mutableMapOf<HomeWallpaper, FrameLayout>()
    private val thumbImages = mutableMapOf<HomeWallpaper, ImageView>()
    private val thumbTicks = mutableMapOf<HomeWallpaper, View>()
    private val styleButtons = mutableListOf<Pair<Boolean, TextView>>()
    private var flywheelSwitch: Switch? = null
    private var bindingControls = false

    // The page starts with the Classic gradient. The first select() must load even the default photo.
    var selected = HomeAppearance(wallpaper = HomeWallpaper.CLASSIC)
        private set

    fun select(choice: HomeAppearance) {
        if (choice == selected) return
        val changeImage = choice.wallpaper != selected.wallpaper
        selected = choice
        syncControls(scrollToSelected = changeImage)
        if (!changeImage) {
            onChanged(selected, currentPhoto)
            return
        }
        pending?.cancel(false)
        val image = choice.wallpaper.image
        if (image == null) {
            currentPhoto = null
            HomePhoto.clearCache()
            onChanged(selected, null)
            return
        }
        // Reuse the process-cached wallpaper synchronously on Activity recreation to avoid flashing.
        HomePhoto.fromCache(page, image)?.let { hit ->
            currentPhoto = hit
            onChanged(selected, hit)
            return
        }
        pending = worker.submit {
            val photo = HomePhoto.load(page, image)
            page.post {
                if (closed || selected.wallpaper != choice.wallpaper) return@post
                if (photo == null) {
                    selected = selected.copy(wallpaper = HomeWallpaper.CLASSIC)
                    syncControls(scrollToSelected = true)
                }
                currentPhoto = photo
                onChanged(selected, currentPhoto)
            }
        }
    }

    fun close() {
        closed = true
        worker.shutdownNow()
    }

    fun isAttachedTo(bar: LinearLayout): Boolean = attachedBar === bar && bar.childCount > 0

    private fun dp(value: Int) = StudioTheme.dp(page.context, value)

    fun addTo(bar: LinearLayout) {
        val context = page.context
        attachedBar = bar
        thumbButtons.clear()
        thumbImages.clear()
        thumbTicks.clear()
        styleButtons.clear()

        val subtitle = StudioTheme.label(context, context.getString(selected.wallpaper.title), 14f, StudioTheme.SUBTITLE, singleLine = true)
        titleLabel = subtitle
        val heading = StudioTheme.column(context).apply {
            addView(StudioTheme.label(context, context.getString(R.string.home_wallpaper), 16f, StudioTheme.WHITE, bold = true))
            addView(subtitle)
        }
        bar.addView(heading, LinearLayout.LayoutParams(dp(140), LinearLayout.LayoutParams.WRAP_CONTENT))

        val thumbnails = StudioTheme.row(context)
        val strip = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(thumbnails)
        }
        thumbnailStrip = strip
        bar.addView(strip, LinearLayout.LayoutParams(0, dp(50), 1f).apply { rightMargin = dp(12) })
        for (choice in HomeWallpaper.entries) {
            val thumb = ImageView(context).apply {
                background = StudioTheme.surface(context, StudioTheme.HERO_TOP, StudioTheme.HERO_BOT, 0, 10)
                clipToOutline = true
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            thumbImages[choice] = thumb
            val image = choice.image
            if (image == null) {
                thumb.scaleType = ImageView.ScaleType.FIT_CENTER
                thumb.setImageResource(R.drawable.ic_launcher_bike)
            } else {
                val cached = previews[choice]
                if (cached != null) {
                    thumb.setImageBitmap(cached)
                } else if (loadingPreviews.add(choice)) {
                    worker.execute {
                        val bitmap = try {
                            val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                            BitmapFactory.decodeResource(page.resources, image, options)
                        } catch (e: OutOfMemoryError) {
                            Log.w(TAG, "Out of memory decoding thumbnail ${choice.id}", e)
                            null
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to decode thumbnail ${choice.id}", e)
                            null
                        }
                        page.post {
                            loadingPreviews.remove(choice)
                            if (closed || bitmap == null) return@post
                            previews[choice] = bitmap
                            thumbImages[choice]?.setImageBitmap(bitmap)
                        }
                    }
                }
            }
            val tick = StudioTheme.icon(context, R.drawable.ic_check, StudioTheme.INK).apply {
                background = StudioTheme.surface(context, StudioTheme.YELLOW, StudioTheme.YELLOW, 0, 10)
            }
            thumbTicks[choice] = tick
            val button = FrameLayout(context).apply {
                contentDescription = context.getString(R.string.home_wallpaper_description, context.getString(choice.title))
                setPadding(dp(3), dp(3), dp(3), dp(3))
                addView(thumb, FrameLayout.LayoutParams(-1, -1))
                addView(tick, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))
            }
            thumbButtons[choice] = button
            StudioTheme.bindTouch(context, button, 13) { select(selected.copy(wallpaper = choice)) }
            thumbnails.addView(button, LinearLayout.LayoutParams(dp(84), dp(50)).apply { rightMargin = dp(10) })
        }
        addTileStyle(bar)
        val wheel = Switch(context).apply {
            setText(R.string.home_flywheel)
            textSize = 15f
            setTextColor(StudioTheme.WHITE)
            switchPadding = dp(10)
            background = StudioTheme.surface(context, StudioTheme.TOOL_TOP, StudioTheme.TOOL_BOT, StudioTheme.TOOL_STROKE, 14)
            setPadding(dp(14), 0, dp(14), 0)
            setOnCheckedChangeListener { _, enabled ->
                if (!bindingControls) select(selected.copy(flywheel = enabled))
            }
        }
        flywheelSwitch = wheel
        bar.addView(wheel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            rightMargin = dp(16)
        })
        syncControls(scrollToSelected = true)
    }

    fun syncControls(scrollToSelected: Boolean = false) {
        val context = page.context
        bindingControls = true
        try {
            titleLabel?.text = context.getString(selected.wallpaper.title)
            for (choice in HomeWallpaper.entries) {
                val active = choice == selected.wallpaper
                val button = thumbButtons[choice] ?: continue
                button.isSelected = active
                button.background = StudioTheme.surface(
                    context,
                    StudioTheme.BG_BOT,
                    StudioTheme.BG_BOT,
                    if (active) StudioTheme.YELLOW else StudioTheme.GLASS_TILE_STROKE,
                    13,
                    if (active) 2 else 1,
                )
                thumbTicks[choice]?.visibility = if (active) View.VISIBLE else View.GONE
                if (active && scrollToSelected) {
                    thumbnailStrip?.let { strip ->
                        strip.post { strip.scrollTo((button.left + button.right - strip.width) / 2, 0) }
                    }
                }
            }
            for ((glassMode, button) in styleButtons) {
                val active = selected.glass == glassMode
                button.isSelected = active
                button.setTextColor(if (active) StudioTheme.INK else StudioTheme.SUBTITLE)
                button.background = if (active) {
                    StudioTheme.surface(context, StudioTheme.LAVENDER, StudioTheme.LAVENDER, 0, 10)
                } else {
                    null
                }
            }
            flywheelSwitch?.let { sw ->
                if (sw.isChecked != selected.flywheel) sw.isChecked = selected.flywheel
                sw.thumbTintList = ColorStateList.valueOf(if (selected.flywheel) StudioTheme.YELLOW else StudioTheme.MUTED)
                sw.trackTintList = ColorStateList.valueOf(if (selected.flywheel) 0x94f5c144.toInt() else 0x55ffffff)
            }
        } finally {
            bindingControls = false
        }
    }

    private fun addTileStyle(bar: LinearLayout) {
        val context = page.context
        val style = StudioTheme.row(context).apply {
            background = StudioTheme.surface(context, StudioTheme.TOOL_TOP, StudioTheme.TOOL_BOT, StudioTheme.TOOL_STROKE, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        for ((labelId, glass) in listOf(R.string.home_solid to false, R.string.home_glass to true)) {
            val label = context.getString(labelId)
            val button = StudioTheme.label(context, label, 15f, StudioTheme.SUBTITLE, bold = true).apply {
                gravity = Gravity.CENTER
                contentDescription = context.getString(R.string.home_tiles_description, label)
            }
            StudioTheme.bindTouch(context, button, 10) { select(selected.copy(glassOverride = glass)) }
            styleButtons.add(glass to button)
            style.addView(button, LinearLayout.LayoutParams(dp(76), dp(40)))
        }
        bar.addView(style, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            rightMargin = dp(16)
        })
    }

    companion object {
        private const val TAG = "WallpaperPicker"
    }
}
