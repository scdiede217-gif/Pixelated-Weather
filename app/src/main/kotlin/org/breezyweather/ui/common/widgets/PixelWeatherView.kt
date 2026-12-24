/*
 * This file is part of Breezy Weather.
 *
 * Breezy Weather is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, version 3 of the License.
 *
 * Breezy Weather is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Breezy Weather. If not, see <https://www.gnu.org/licenses/>.
 */

package org.breezyweather.ui.common.widgets

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * A pixel-art hourly forecast inspired by Chatcn's Pixel Weather component.
 *
 * The view intentionally accepts already formatted values so that the host can
 * use Breezy Weather's location-aware time and unit formatting.
 */
data class PixelWeatherHour(
    val time: String,
    val temperature: String,
    val condition: String,
)

class PixelWeatherView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val paint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    private var hours: List<PixelWeatherHour> = emptyList()
    private var selectedHour = 0
    private var onHourSelected: ((Int) -> Unit)? = null
    private val cornerRadius = 16f * density

    init {
        setWillNotDraw(false)
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "Hourly pixel weather forecast"
    }

    fun setForecast(forecast: List<PixelWeatherHour>, onSelected: ((Int) -> Unit)? = null) {
        hours = forecast.take(25)
        onHourSelected = onSelected
        selectedHour = selectedHour.coerceIn(0, max(0, hours.lastIndex))
        updateDescription()
        invalidate()
    }

    fun selectHour(index: Int) {
        if (hours.isEmpty()) return
        selectedHour = index.coerceIn(0, hours.lastIndex)
        updateDescription()
        invalidate()
        onHourSelected?.invoke(selectedHour)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (hours.isEmpty()) {
            drawEmpty(canvas)
            return
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val pad = 12f * density
        val topHeight = h * 0.66f
        val selected = hours[selectedHour]
        val kind = conditionKind(selected.condition)

        // Deep blue, rounded pixel-weather stage.
        paint.color = 0xFF172B49.toInt()
        canvas.drawRoundRect(0f, 0f, w, h, cornerRadius, cornerRadius, paint)

        // Pixel sky gradient represented by broad stepped color bands.
        val sky = when (kind) {
            Kind.CLEAR -> intArrayOf(0xFF397AB4.toInt(), 0xFF63A9D2.toInt(), 0xFFB8DCE6.toInt())
            Kind.CLOUD -> intArrayOf(0xFF536F8D.toInt(), 0xFF7894A8.toInt(), 0xFFB2C2C8.toInt())
            Kind.RAIN -> intArrayOf(0xFF263F64.toInt(), 0xFF456887.toInt(), 0xFF829FAF.toInt())
            Kind.SNOW -> intArrayOf(0xFF597C9B.toInt(), 0xFF9DBBCB.toInt(), 0xFFD8E7E8.toInt())
            Kind.STORM -> intArrayOf(0xFF242D4C.toInt(), 0xFF424F70.toInt(), 0xFF687E98.toInt())
            Kind.FOG -> intArrayOf(0xFF788C9A.toInt(), 0xFF9EAFB4.toInt(), 0xFFC6D1CC.toInt())
        }
        val bandHeight = topHeight / sky.size
        sky.forEachIndexed { index, color ->
            paint.color = color
            canvas.drawRect(pad, index * bandHeight, w - pad, (index + 1) * bandHeight + 1, paint)
        }

        // Decorative pixel stars / sun / moon and clouds.
        drawScene(canvas, w, topHeight, kind)
        paint.color = 0xAA10243D.toInt()
        canvas.drawRect(pad, topHeight - 4f * density, w - pad, topHeight, paint)

        // Current selection readout.
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = 13f * density
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        canvas.drawText(selected.time, pad + 8f * density, 22f * density, paint)
        paint.textSize = 27f * density
        canvas.drawText(selected.temperature, pad + 8f * density, topHeight - 15f * density, paint)
        paint.textSize = 11f * density
        paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        canvas.drawText(selected.condition.ifBlank { "Weather" }, pad + 9f * density, topHeight - 2f * density, paint)

        // Scrubbable 24-hour timeline.
        val stripTop = topHeight + 7f * density
        val stripBottom = h - 7f * density
        val itemWidth = (w - 2f * pad) / hours.size
        hours.forEachIndexed { index, hour ->
            val left = pad + index * itemWidth
            val right = left + itemWidth
            if (index == selectedHour) {
                paint.color = 0xFFB8E4F4.toInt()
                canvas.drawRoundRect(
                    RectF(left + 1f, stripTop, right - 1f, stripBottom),
                    5f * density,
                    5f * density,
                    paint
                )
            }
            val center = (left + right) / 2f
            val iconY = stripTop + 10f * density
            drawMiniIcon(
                canvas,
                center,
                iconY,
                conditionKind(hour.condition),
                if (index == selectedHour) {
                    0xFF183C58.toInt()
                } else {
                    0xFFE6F5FA.toInt()
                }
            )
            paint.color = if (index == selectedHour) 0xFF183C58.toInt() else 0xFFE6F5FA.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 8f * density
            val label = hour.time.takeLast(2).takeIf { it.all(Char::isDigit) } ?: hour.time.take(3)
            canvas.drawText(label, center, stripBottom - 4f * density, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawScene(canvas: Canvas, w: Float, skyBottom: Float, kind: Kind) {
        val block = max(3f * density, min(w / 42f, 7f * density))
        val cx = w * 0.72f
        val cy = skyBottom * 0.40f
        if (kind == Kind.CLEAR || kind == Kind.CLOUD || kind == Kind.RAIN || kind == Kind.SNOW || kind == Kind.FOG) {
            paint.color = if (kind == Kind.CLEAR) 0xFFFFD66B.toInt() else 0xFFE4EEF0.toInt()
            if (kind == Kind.CLEAR) {
                for (x in -2..2) {
                    for (y in -2..2) {
                        if (ceil(kotlin.math.abs(x.toFloat()) + kotlin.math.abs(y.toFloat())) <= 3) {
                            canvas.drawRect(
                                cx + x * block,
                                cy + y * block,
                                cx + (x + 1) * block,
                                cy + (y + 1) * block,
                                paint
                            )
                        }
                    }
                }
            } else {
                // Chunky cloud silhouette.
                canvas.drawRect(cx - 4 * block, cy, cx + 4 * block, cy + 2 * block, paint)
                canvas.drawRect(cx - 2 * block, cy - 2 * block, cx + 3 * block, cy + block, paint)
                canvas.drawRect(cx - block, cy - 3 * block, cx + 2 * block, cy - block, paint)
                if (kind == Kind.RAIN || kind == Kind.SNOW) {
                    paint.color = if (kind == Kind.RAIN) 0xFF91D9F3.toInt() else 0xFFFFFFFF.toInt()
                    for (i in -2..2) {
                        val x = cx + i * 2.2f * block
                        if (kind == Kind.RAIN) {
                            canvas.drawRect(x, cy + 3 * block, x + block / 2, cy + 5 * block, paint)
                        } else {
                            canvas.drawRect(x, cy + 3 * block, x + block, cy + 4 * block, paint)
                        }
                    }
                }
            }
        } else if (kind == Kind.STORM) {
            paint.color = 0xFFD8D9E8.toInt()
            canvas.drawRect(cx - 4 * block, cy, cx + 4 * block, cy + 2 * block, paint)
            canvas.drawRect(cx - 2 * block, cy - 2 * block, cx + 3 * block, cy + block, paint)
            paint.color = 0xFFFFD45C.toInt()
            val bolt = android.graphics.Path().apply {
                moveTo(cx, cy + 2 * block)
                lineTo(cx - block, cy + 4 * block)
                lineTo(cx, cy + 4 * block)
                lineTo(cx - block / 2, cy + 6 * block)
                lineTo(cx + 2 * block, cy + 3 * block)
                lineTo(cx + block / 2, cy + 3 * block)
                close()
            }
            canvas.drawPath(bolt, paint)
        } else {
            paint.color = 0xFFE8F0E9.toInt()
            for (i in 0..3) {
                canvas.drawRect(
                    12f * density,
                    cy + i * 9f * density,
                    w - 24f * density,
                    cy + (i * 9f + 3f) * density,
                    paint
                )
            }
        }
    }

    private fun drawMiniIcon(canvas: Canvas, cx: Float, cy: Float, kind: Kind, color: Int) {
        val b = 2f * density
        paint.color = color
        when (kind) {
            Kind.CLEAR -> canvas.drawRect(cx - b, cy - b, cx + b, cy + b, paint)
            Kind.CLOUD, Kind.FOG -> {
                canvas.drawRect(cx - 4 * b, cy - b, cx + 4 * b, cy + 2 * b, paint)
                canvas.drawRect(cx - 2 * b, cy - 3 * b, cx + 2 * b, cy + b, paint)
            }
            Kind.RAIN, Kind.SNOW, Kind.STORM -> {
                canvas.drawRect(cx - 4 * b, cy - 2 * b, cx + 4 * b, cy + b, paint)
                canvas.drawRect(cx - 2 * b, cy - 4 * b, cx + 2 * b, cy, paint)
                if (kind == Kind.SNOW) {
                    canvas.drawRect(cx - b, cy + 2 * b, cx + b, cy + 4 * b, paint)
                } else {
                    canvas.drawRect(cx + b, cy + 2 * b, cx + 2 * b, cy + 5 * b, paint)
                }
            }
        }
    }

    private fun drawEmpty(canvas: Canvas) {
        paint.color = 0xFF263D5B.toInt()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), cornerRadius, cornerRadius, paint)
        paint.color = 0xFFEAF4F8.toInt()
        paint.textSize = 14f * density
        canvas.drawText("Hourly forecast unavailable", 16f * density, height / 2f, paint)
    }

    private fun conditionKind(condition: String): Kind {
        val value = condition.lowercase()
        return when {
            "thunder" in value || "storm" in value || "lightning" in value -> Kind.STORM
            "snow" in value || "sleet" in value || "ice" in value -> Kind.SNOW
            "rain" in value || "shower" in value || "drizzle" in value -> Kind.RAIN
            "fog" in value || "mist" in value || "haze" in value -> Kind.FOG
            "cloud" in value || "overcast" in value -> Kind.CLOUD
            else -> Kind.CLEAR
        }
    }

    private fun updateDescription() {
        contentDescription = if (hours.isEmpty()) {
            "Hourly pixel weather forecast unavailable"
        } else {
            val hour = hours[selectedHour]
            "Selected forecast: ${hour.time}, ${hour.temperature}, ${hour.condition}. Swipe or tap to change hour."
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (hours.isEmpty()) return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val pad = 12f * density
                val itemWidth = (width - 2f * pad) / hours.size
                selectHour(((event.x - pad) / itemWidth).toInt().coerceIn(0, hours.lastIndex))
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private enum class Kind { CLEAR, CLOUD, RAIN, STORM, SNOW, FOG }
}
