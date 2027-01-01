package io.github.jimbasilio.bikestudio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import kotlin.math.max

internal enum class HomeWallpaper(val id: String, val title: Int, val image: Int?) {
    CLASSIC("classic", R.string.home_classic, null),
    CANYON("canyon", R.string.home_canyon, R.drawable.canyon_highway),
    ALPINE("alpine", R.string.home_alpine, R.drawable.alpine_pass),
    COAST("coast", R.string.home_coast, R.drawable.coast_road),
    AURORA("aurora", R.string.home_aurora, R.drawable.northern_lights);

    companion object {
        val DEFAULT = AURORA

        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Scenic wallpapers use Glass and Classic uses Solid until the rider picks a finish. */
internal data class HomeAppearance(
    val wallpaper: HomeWallpaper = HomeWallpaper.DEFAULT,
    val glassOverride: Boolean? = null,
    val flywheel: Boolean = true,
) {
    val glass: Boolean get() = glassOverride ?: (wallpaper != HomeWallpaper.CLASSIC)
}

/** The Classic gradient can show through glass, too. No bitmap is needed in that case. */
internal class HomeGlass(private val photo: HomePhoto?) {
    fun card(view: View, radius: Int, clear: Boolean = false): Drawable =
        photo?.card(view, radius, clear)
            ?: StudioTheme.surface(
                view.context,
                StudioTheme.GLASS_FALLBACK_TOP,
                StudioTheme.GLASS_FALLBACK_BOT,
                StudioTheme.GLASS_FALLBACK_STROKE,
                radius,
            )
}

/** One photo for Home and one small filtered copy shared by every frosted surface. */
internal class HomePhoto private constructor(
    private val page: View,
    private val full: Bitmap,
    private val soft: Bitmap,
) {
    private data class CachedBitmaps(val resId: Int, val full: Bitmap, val soft: Bitmap)

    companion object {
        private const val TAG = "HomePhoto"

        // Single-slot process cache (bitmaps only, never holding View refs) avoids a Classic
        // flash on Activity recreation without keeping multiple full-size wallpapers in RAM.
        private val cacheLock = Any()
        private var cacheGeneration = 0L
        private var cached: CachedBitmaps? = null

        fun clearCache() {
            synchronized(cacheLock) {
                cacheGeneration++
                cached = null
            }
        }

        fun fromCache(page: View, image: Int): HomePhoto? {
            val hit = synchronized(cacheLock) { cached } ?: return null
            if (hit.resId != image || hit.full.isRecycled || hit.soft.isRecycled) return null
            return HomePhoto(page, hit.full, hit.soft)
        }

        fun load(page: View, image: Int): HomePhoto? {
            fromCache(page, image)?.let { return it }
            val generation = synchronized(cacheLock) { cacheGeneration }
            return try {
                val full = BitmapFactory.decodeResource(page.resources, image) ?: return null
                // Repeated filtered halves average adjacent pixels before enlargement. This also
                // works on Android 7, without capturing the display or blurring text and icons.
                var soft = full
                while (soft.width > 256) {
                    val prev = soft
                    val next = Bitmap.createScaledBitmap(prev, prev.width / 2, prev.height / 2, true)
                    if (prev !== full && prev !== next) prev.recycle()
                    soft = next
                }
                // Keep terrain detail visible through the tint, about one sample per 12 source pixels.
                val prev = soft
                val finalSoft = Bitmap.createScaledBitmap(
                    prev,
                    (prev.width * 2 / 3).coerceAtLeast(1),
                    (prev.height * 2 / 3).coerceAtLeast(1),
                    true,
                )
                if (prev !== full && prev !== finalSoft) prev.recycle()
                synchronized(cacheLock) {
                    if (cacheGeneration == generation) {
                        cached = CachedBitmaps(image, full, finalSoft)
                    }
                }
                HomePhoto(page, full, finalSoft)
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "Out of memory decoding wallpaper $image", e)
                null
            } catch (e: Exception) {
                Log.w(TAG, "Failed to decode wallpaper $image", e)
                null
            }
        }
    }

    fun wallpaper(): Drawable = PhotoLayer(page, full, 0, Kind.PAGE)
    fun card(view: View, radius: Int, clear: Boolean = false): Drawable =
        if (clear) PhotoLayer(view, full, radius, Kind.WINDOW)
        else PhotoLayer(view, soft, radius, Kind.FROST)

    private enum class Kind { PAGE, WINDOW, FROST }

    /** Anchor every layer to the same center crop, including the separate All Apps overlay. */
    private inner class PhotoLayer(
        private val owner: View,
        private val bitmap: Bitmap,
        radiusDp: Int,
        private val kind: Kind,
    ) : Drawable() {
        private val radius = StudioTheme.dp(owner.context, radiusDp).toFloat()
        private val position = IntArray(2)
        private val transform = Matrix()
        private val rect = RectF()
        private val photo = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = owner.resources.displayMetrics.density
        }

        override fun onBoundsChange(bounds: Rect) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            rect.set(bounds)
            if (bounds.isEmpty) return
            tint.shader = when (kind) {
                Kind.PAGE -> LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(0xb00d0a12.toInt(), 0x100d0a12, 0x080d0a12, 0x990d0a12.toInt(), 0x330d0a12),
                    floatArrayOf(0f, .28f, .56f, .77f, 1f), Shader.TileMode.CLAMP,
                )
                Kind.WINDOW -> LinearGradient(
                    0f, h, w * .8f, 0f,
                    intArrayOf(0xd50c0912.toInt(), 0x830c0912.toInt(), 0x030c0912),
                    null, Shader.TileMode.CLAMP,
                )
                Kind.FROST -> LinearGradient(
                    0f, 0f, 0f, h, 0x8025212a.toInt(), 0xa2100c15.toInt(), Shader.TileMode.CLAMP,
                )
            }
            edge.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(0xe6ffffff.toInt(), 0x65ffffff, 0x24ffffff, 0x98ffffff.toInt()),
                null, Shader.TileMode.CLAMP,
            )
        }

        override fun draw(canvas: Canvas) {
            if (page.width <= 0 || page.height <= 0 || full.isRecycled || bitmap.isRecycled) return
            val scale = max(page.width.toFloat() / full.width, page.height.toFloat() / full.height)
            val w = full.width * scale
            val h = full.height * scale
            page.getLocationInWindow(position)
            val left = position[0] + (page.width - w) / 2
            val top = position[1] + (page.height - h) / 2
            // Use the resting position. A layer recorded during the All Apps entrance
            // animation would otherwise retain the offset from its initial 0.97 scale.
            val parent = owner.parent as? View
            if (parent != null) {
                parent.getLocationInWindow(position)
                position[0] += owner.left - parent.scrollX
                position[1] += owner.top - parent.scrollY
            } else {
                owner.getLocationInWindow(position)
            }
            transform.setScale(w / bitmap.width, h / bitmap.height)
            transform.postTranslate(left - position[0], top - position[1])
            photo.shader.setLocalMatrix(transform)
            canvas.drawRoundRect(rect, radius, radius, photo)
            canvas.drawRoundRect(rect, radius, radius, tint)
            if (kind != Kind.PAGE) {
                val inset = edge.strokeWidth / 2
                rect.inset(inset, inset)
                canvas.drawRoundRect(rect, radius - inset, radius - inset, edge)
                rect.set(bounds)
            }
        }

        override fun getOutline(outline: Outline) = outline.setRoundRect(bounds, radius)
        override fun setAlpha(alpha: Int) {
            photo.alpha = alpha
            tint.alpha = alpha
            edge.alpha = alpha
            invalidateSelf()
        }
        override fun setColorFilter(filter: ColorFilter?) {
            photo.colorFilter = filter
            invalidateSelf()
        }
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
