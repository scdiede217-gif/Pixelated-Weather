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

package org.breezyweather.background.receiver.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import breezyweather.data.location.LocationRepository
import breezyweather.data.weather.WeatherRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.breezyweather.remoteviews.presenters.PixelWeatherWidgetIMP
import org.breezyweather.remoteviews.services.PixelWeatherAnimationService
import javax.inject.Inject

/**
 * Native home-screen widget inspired by Chatcn Pixel Weather.
 */
@AndroidEntryPoint
class WidgetPixelWeatherProvider : AppWidgetProvider() {

    @Inject
    lateinit var locationRepository: LocationRepository

    @Inject
    lateinit var weatherRepository: WeatherRepository

    @OptIn(DelicateCoroutinesApi::class)
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // Start the foreground service while the widget broadcast is still active.
        // Starting it later from the IO coroutine can be rejected by Android's
        // background foreground-service launch restrictions.
        try {
            PixelWeatherAnimationService.prepare(context)
        } catch (error: Exception) {
            android.util.Log.e("PixelWeatherWidget", "Could not prepare animation service", error)
        }
        GlobalScope.launch(Dispatchers.IO) {
            try {
                val location = locationRepository.getFirstLocation(withParameters = false)
                val weatherLocation = location?.copy(
                    weather = weatherRepository.getWeatherByLocationId(
                        location.formattedId,
                        withDaily = true,
                        withHourly = true,
                        withMinutely = false,
                        withAlerts = false,
                        withNormals = false
                    )
                )
                appWidgetIds.forEach { appWidgetId ->
                    PixelWeatherWidgetIMP.updateWidget(context, appWidgetManager, appWidgetId, weatherLocation)
                }
            } catch (error: Exception) {
                PixelWeatherAnimationService.stop(context)
                android.util.Log.e("PixelWeatherWidget", "Widget update failed", error)
                val fallback = android.widget.RemoteViews(context.packageName, org.breezyweather.R.layout.widget_remote)
                fallback.setViewVisibility(org.breezyweather.R.id.widget_remote_card, android.view.View.VISIBLE)
                fallback.setViewVisibility(org.breezyweather.R.id.widget_remote_progress, android.view.View.GONE)
                appWidgetIds.forEach { appWidgetId ->
                    appWidgetManager.updateAppWidget(appWidgetId, fallback)
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        PixelWeatherAnimationService.stop(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }
}
