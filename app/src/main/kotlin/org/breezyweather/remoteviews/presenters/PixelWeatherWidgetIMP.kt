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
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.WorkerThread
import breezyweather.domain.location.model.Location
import org.breezyweather.R
import org.breezyweather.ui.common.widgets.PixelWeatherHour
import org.breezyweather.ui.common.widgets.PixelWeatherView
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.common.extensions.formatMeasure
import org.breezyweather.common.extensions.getHour
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.unit.formatting.UnitWidth
import kotlin.math.max

/**
 * Draws the pixel-weather forecast into a bitmap because Android home-screen
 * widgets use RemoteViews and cannot host arbitrary custom View subclasses.
 */
object PixelWeatherWidgetIMP {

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
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).coerceAtLeast(100)
        val width = (widthDp * density).toInt().coerceAtLeast(1)
        val height = (heightDp * density).toInt().coerceAtLeast(1)

        val pixelView = PixelWeatherView(context)
        val hourly = location?.weather?.nextHourlyForecast.orEmpty()
        val temperatureUnit = SettingsManager.getInstance(context).getTemperatureUnit(context)
        val forecast = hourly.take(25).map { item ->
            PixelWeatherHour(
                time = item.date.getHour(location, context),
                temperature = item.temperature?.temperature?.formatMeasure(
                    context,
                    temperatureUnit,
                    valueWidth = UnitWidth.NARROW,
                    unitWidth = UnitWidth.NARROW
                )?.toString() ?: "—",
                condition = item.weatherCode?.toString()?.substringAfterLast('.')
                    ?.replace('_', ' ')?.lowercase().orEmpty().ifBlank { "Weather" }
            )
        }
        pixelView.setForecast(forecast)
        pixelView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        pixelView.layout(0, 0, width, height)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        pixelView.draw(Canvas(bitmap))

        val views = RemoteViews(context.packageName, R.layout.widget_remote)
        views.setImageViewBitmap(R.id.widget_remote_drawable, bitmap)
        views.setViewVisibility(R.id.widget_remote_card, View.GONE)
        views.setViewVisibility(R.id.widget_remote_progress, View.GONE)

        val launchIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_remote_drawable, pendingIntent)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}
