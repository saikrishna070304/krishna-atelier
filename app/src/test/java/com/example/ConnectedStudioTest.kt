package com.example

import android.content.Context
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.context.ContextSyncService
import com.example.ai.GeminiClient
import com.example.ai.GeminiSettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class ConnectedStudioTest {
    private val c get()=ApplicationProvider.getApplicationContext<Context>()

    @Test fun connectedServicesAndOfflineFitting(){
        val pm=c.packageManager
        val requested=pm.getPackageInfo(c.packageName,PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        for(permission in listOf("INTERNET","ACCESS_NETWORK_STATE","ACCESS_COARSE_LOCATION"))
            assertTrue("android.permission.$permission" in requested)
        assertTrue(pm.getServiceInfo(ComponentName(c,RelayJob::class.java),0).enabled)
        val client=GeminiClient(GeminiSettingsStore(c))
        val failure=runCatching{runBlocking{client.generateTryOnImage("offline test",emptyList())}}.exceptionOrNull()
        assertEquals("Use the offline fitting room for virtual try-on.",failure?.message)
    }

    @Test fun cityWeatherReturnsLiveConditions(){
        val requests=mutableListOf<String>()
        val service=ContextSyncService(c){url->
            requests+=url
            when{
                url.startsWith("https://geocoding-api.open-meteo.com/v1/search?name=New+York&")->
                    """{"results":[{"latitude":40.71,"longitude":-74.01,"name":"New York","country_code":"US"}]}"""
                url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=40.7100&longitude=-74.0100")->
                    """{"current":{"temperature_2m":19,"apparent_temperature":18,"relative_humidity_2m":68,"weather_code":61,"wind_speed_10m":12},"hourly":{"precipitation_probability":[10,20,80,70,15,5]}}"""
                else->error("Unexpected request")
            }
        }
        val weather=runBlocking{service.fetchWeatherForCity(" New York ").getOrThrow()}
        assertEquals(2,requests.size)
        assertTrue(weather.isLive)
        assertEquals("New York, US",weather.locationName)
        assertEquals(19,weather.temperatureCelsius)
        assertEquals(80,weather.precipitationChance)
        assertTrue(runBlocking{service.fetchWeatherForCity(" ").isFailure})
        assertEquals(2,requests.size)
    }
}
