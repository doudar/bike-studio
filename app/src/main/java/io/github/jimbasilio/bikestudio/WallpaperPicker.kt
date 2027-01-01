package io.github.jimbasilio.bikestudio

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Customize previews stay in memory until the existing Save action commits them. */
internal class WallpaperPicker(
    private val page: View,
    private val onChanged: (HomeAppearance, HomePhoto?) -> Unit,
) {
    private val worker = Executors.newSingleThreadExecutor()
    private val previews = mutableMapOf<HomeWallpaper, Bitmap>()
    private var pending: Future<*>? = null
    private var closed = false
    private var currentPhoto: HomePhoto? = null
    // The page starts with the Classic gradient. The first select() must load even the default photo.
    var selected = HomeAppearance(wallpaper = HomeWallpaper.CLASSIC)
        private set

    fun select(choice: HomeAppearance) {
        if (choice == selected) return
        val changeImage = choice.wallpaper != selected.wallpaper
        selected = choice
        if (!changeImage) {
            onChanged(selected, currentPhoto)
            return
        }
        pending?.cancel(false)
        val image = choice.wallpaper.image
        if (image == null) {
            currentPhoto = null
            onChanged(selected, null)
            return
        }
        pending = worker.submit {
            val photo = HomePhoto.load(page, image)
            page.post {
                if (closed || selected.wallpaper != choice.wallpaper) return@post
                if (photo == null) selected = selected.copy(wallpaper = HomeWallpaper.CLASSIC)
                currentPhoto = photo
                onChanged(selected, currentPhoto)
            }
        }
    }

    fun close() {
        closed = true
        worker.shutdownNow()
    }

    private fun dp(value: Int) = StudioTheme.dp(page.context, value)

    fun addTo(bar: LinearLayout) {
        val context = page.context
        val heading = StudioTheme.column(context).apply {
            addView(StudioTheme.label(context, context.getString(R.string.home_wallpaper), 16f, StudioTheme.WHITE, bold = true))
            addView(StudioTheme.label(context, context.getString(selected.wallpaper.title), 14f, StudioTheme.SUBTITLE, singleLine = true))
        }
        bar.addView(heading, LinearLayout.LayoutParams(dp(140), LinearLayout.LayoutParams.WRAP_CONTENT))

        val thumbnails = StudioTheme.row(context)
        val strip = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(thumbnails)
        }
        bar.addView(strip, LinearLayout.LayoutParams(0, dp(50), 1f).apply { rightMargin = dp(12) })
        for (choice in HomeWallpaper.entries) {
            val active = choice == selected.wallpaper
            val thumb = ImageView(context).apply {
                background = StudioTheme.surface(context, StudioTheme.HERO_TOP, StudioTheme.HERO_BOT, 0, 10)
                clipToOutline = true
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            val image = choice.image
            if (image == null) {
                thumb.scaleType = ImageView.ScaleType.FIT_CENTER
                thumb.setImageResource(R.drawable.ic_launcher_bike)
            } else {
                val cached = previews[choice]
                if (cached != null) thumb.setImageBitmap(cached)
                else worker.execute {
                    val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                    val bitmap = BitmapFactory.decodeResource(page.resources, image, options) ?: return@execute
                    page.post {
                        if (closed) return@post
                        previews[choice] = bitmap
                        thumb.setImageBitmap(bitmap)
                    }
                }
            }
            val button = FrameLayout(context).apply {
                contentDescription = context.getString(R.string.home_wallpaper_description, context.getString(choice.title))
                isSelected = active
                background = StudioTheme.surface(
                    context, StudioTheme.BG_BOT, StudioTheme.BG_BOT,
                    if (active) StudioTheme.YELLOW else 0x70ffffff, 13, if (active) 2 else 1,
                )
                setPadding(dp(3), dp(3), dp(3), dp(3))
                addView(thumb, FrameLayout.LayoutParams(-1, -1))
                if (active) {
                    val tick = StudioTheme.icon(context, R.drawable.ic_check, StudioTheme.INK).apply {
                        background = StudioTheme.surface(context, StudioTheme.YELLOW, StudioTheme.YELLOW, 0, 10)
                    }
                    addView(tick, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))
                }
            }
            StudioTheme.bindTouch(context, button, 13) { select(selected.copy(wallpaper = choice)) }
            thumbnails.addView(button, LinearLayout.LayoutParams(dp(84), dp(50)).apply { rightMargin = dp(10) })
            if (active) strip.post { strip.scrollTo((button.left + button.right - strip.width) / 2, 0) }
        }
        addTileStyle(bar)
        val wheel = Switch(context).apply {
            setText(R.string.home_flywheel)
            textSize = 15f
            setTextColor(StudioTheme.WHITE)
            isChecked = selected.flywheel
            switchPadding = dp(10)
            thumbTintList = ColorStateList.valueOf(if (isChecked) StudioTheme.YELLOW else StudioTheme.MUTED)
            trackTintList = ColorStateList.valueOf(if (isChecked) 0x94f5c144.toInt() else 0x55ffffff)
            background = StudioTheme.surface(context, StudioTheme.TOOL_TOP, StudioTheme.TOOL_BOT, StudioTheme.TOOL_STROKE, 14)
            setPadding(dp(14), 0, dp(14), 0)
            setOnCheckedChangeListener { _, enabled -> select(selected.copy(flywheel = enabled)) }
        }
        bar.addView(wheel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            rightMargin = dp(16)
        })
    }

    private fun addTileStyle(bar: LinearLayout) {
        val context = page.context
        val style = StudioTheme.row(context).apply {
            background = StudioTheme.surface(context, StudioTheme.TOOL_TOP, StudioTheme.TOOL_BOT, StudioTheme.TOOL_STROKE, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        for ((labelId, glass) in listOf(R.string.home_solid to false, R.string.home_glass to true)) {
            val label = context.getString(labelId)
            val active = selected.glass == glass
            val color = if (active) StudioTheme.INK else StudioTheme.SUBTITLE
            val button = StudioTheme.label(context, label, 15f, color, bold = true).apply {
                gravity = Gravity.CENTER
                contentDescription = context.getString(R.string.home_tiles_description, label)
                isSelected = active
                if (active) background = StudioTheme.surface(context, StudioTheme.LAVENDER, StudioTheme.LAVENDER, 0, 10)
            }
            StudioTheme.bindTouch(context, button, 10) { select(selected.copy(glassOverride = glass)) }
            style.addView(button, LinearLayout.LayoutParams(dp(76), dp(40)))
        }
        bar.addView(style, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            rightMargin = dp(16)
        })
    }
}
