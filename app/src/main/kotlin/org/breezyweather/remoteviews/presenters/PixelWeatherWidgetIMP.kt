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

package org.breezyweather.remoteviews.presenters

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.WorkerThread
import breezyweather.domain.location.model.Location
import org.breezyweather.R
import org.breezyweather.common.extensions.formatMeasure
import org.breezyweather.common.extensions.getFormattedDate
import org.breezyweather.common.extensions.getHourIn24Format
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.remoteviews.presenters.PixelWeatherWidgetIMP.numericTemperature
import org.breezyweather.remoteviews.services.PixelWeatherAnimationService
import org.breezyweather.ui.common.widgets.pixelweather.PixelWeatherRenderer
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.unit.formatting.UnitWidth
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * Adapts Breezy Weather's existing forecast to the Chatcn-derived native pixel scene.
 * Weather is read only from Breezy Weather; this renderer has no separate forecast source.
 */
object PixelWeatherWidgetIMP {

    private const val PIXEL_WEATHER_PACKAGE = "com.google.android.apps.weather"

    @WorkerThread
    fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        location: Location?,
    ) {
        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val density = context.resources.displayMetrics.density
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceAtLeast(180)
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150).coerceAtLeast(110)
        val width = (widthDp * density).toInt().coerceAtLeast(1)
        val height = (heightDp * density).toInt().coerceAtLeast(1)

        val weather = location?.weather
        val hourly = weather?.nextHourlyForecast.orEmpty()
        val temperatureUnit = SettingsManager.getInstance(context).getTemperatureUnit(context)
        val formattedTemperatures = hourly.map { item ->
            item.temperature?.temperature?.formatMeasure(
                context,
                temperatureUnit,
                valueWidth = UnitWidth.NARROW,
                unitWidth = UnitWidth.NARROW
            )?.toString() ?: "—"
        }
        val now = Calendar.getInstance(location?.timeZone ?: java.util.TimeZone.getDefault())
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        val currentMinute = now.get(Calendar.MINUTE)
        val hourTemperatures = DoubleArray(25)
        val hourConditions = Array(25) { "fog" }
        val populated = BooleanArray(25)

        val todayKey = Date().getFormattedDate("yyyyMMdd", location, context)
        hourly.forEachIndexed { index, item ->
            val localHour = item.date.getHourIn24Format(location ?: return@forEachIndexed)
                .toIntOrNull() ?: return@forEachIndexed
            val itemDay = item.date.getFormattedDate("yyyyMMdd", location, context)
            val dayOffset = when {
                itemDay == todayKey -> 0
                itemDay > todayKey -> 1
                else -> -1
            }
            val slot = dayOffset * 24 + localHour
            if (slot in 0..24) {
                hourTemperatures[slot] = numericTemperature(formattedTemperatures.getOrNull(index))
                hourConditions[slot] = item.weatherCode?.id ?: "fog"
                populated[slot] = true
            }
        }

        // Fill unavailable past/future hours with the nearest known forecast rather than
        // introducing artificial zero-degree values into the scene.
        val fallbackTemp = numericTemperature(formattedTemperatures.firstOrNull())
        val fallbackCondition = hourly.firstOrNull()?.weatherCode?.id ?: "fog"
        var lastTemp = fallbackTemp
        var lastCondition = fallbackCondition
        for (i in hourTemperatures.indices) {
            if (populated[i]) {
                lastTemp = hourTemperatures[i]
                lastCondition = hourConditions[i]
            } else {
                hourTemperatures[i] = lastTemp
                hourConditions[i] = lastCondition
            }
        }

        val current = weather?.current
        val currentTempText = current?.temperature?.temperature?.formatMeasure(
            context,
            temperatureUnit,
            valueWidth = UnitWidth.NARROW,
            unitWidth = UnitWidth.NARROW
        )?.toString() ?: formattedTemperatures.firstOrNull() ?: "—"
        val conditionText = current?.weatherText
            ?: hourly.firstOrNull()?.weatherText
            ?: current?.weatherCode?.id?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }
            ?: "Weather"
        val dateText = Date().getFormattedDate("EEE d MMM", location, context)
        val city = location?.city?.takeIf { it.isNotBlank() }
            ?: location?.customName?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.app_name)
        val locationLabel = listOfNotNull(
            location?.city?.takeIf { it.isNotBlank() },
            location?.admin1?.takeIf { it.isNotBlank() }
        ).distinct().joinToString(", ")
        val selectedHour = currentHour + currentMinute / 60.0
        val fahrenheit = temperatureUnit.toString().contains("FAHRENHEIT", ignoreCase = true)

        val squareSize = min(width, height)
        val views = RemoteViews(context.packageName, R.layout.widget_remote)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(PIXEL_WEATHER_PACKAGE)
            ?: Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_remote_drawable, pendingIntent)

        // Render and publish a still image first. The widget must become usable even if
        // animation generation or foreground-service startup is rejected by Android.
        val still = PixelWeatherRenderer.render(
            context,
            hourTemperatures,
            hourConditions,
            selectedHour,
            currentHour,
            currentMinute,
            android.text.format.DateFormat.is24HourFormat(context),
            fahrenheit,
            currentTempText,
            conditionText,
            city,
            locationLabel,
            "",
            "",
            dateText,
            squareSize,
            squareSize
        )
        views.setImageViewBitmap(R.id.widget_remote_drawable, still)
        views.setViewVisibility(R.id.widget_remote_card, View.GONE)
        views.setViewVisibility(R.id.widget_remote_progress, View.GONE)
        appWidgetManager.updateAppWidget(appWidgetId, views)

        // Animation is an enhancement, never a prerequisite for rendering the widget.
        var animationFrames: Array<Bitmap>? = null
        try {
            animationFrames = PixelWeatherRenderer.renderAnimationFrames(
                context,
                hourTemperatures,
                hourConditions,
                selectedHour,
                currentHour,
                currentMinute,
                android.text.format.DateFormat.is24HourFormat(context),
                fahrenheit,
                currentTempText,
                conditionText,
                city,
                locationLabel,
                "",
                "",
                dateText,
                squareSize,
                squareSize
            )
            PixelWeatherAnimationService.start(context, animationFrames)
        } catch (error: Exception) {
            animationFrames?.forEach { if (!it.isRecycled) it.recycle() }
            android.util.Log.e("PixelWeatherWidget", "Animation startup failed; keeping still widget", error)
        }
    }

    private fun numericTemperature(value: String?): Double {
        val number = Regex("-?\\d+(?:[.,]\\d+)?").find(value.orEmpty())?.value
            ?.replace(',', '.')
            ?.toDoubleOrNull()
        return number ?: 0.0
    }
}
