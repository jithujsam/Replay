package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.WrappedEngine
import com.example.data.demo.DemoDatasetGenerator
import com.example.services.ExportService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appResourcesAndDemoWrappedExportWorkEndToEnd() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Replay", context.getString(R.string.app_name))

        val refDate = LocalDate.of(2026, 12, 12)
        val zone = ZoneId.of("UTC")
        val demoEvents = DemoDatasetGenerator.generate(refDate, zone)
        assertTrue("Demo dataset should have rich multi-month data", demoEvents.size > 400)

        val deck = WrappedEngine.buildMonthlyWrapped(demoEvents, YearMonth.of(2026, 12), 30_000L, zone)
        assertEquals(12, deck.slides.size)
        assertEquals(9, deck.awards.size)

        val bitmap = ExportService.renderWrappedSlideBitmap(deck.slides.first(), deck.periodLabel)
        assertEquals(1080, bitmap.width)
        assertEquals(1920, bitmap.height)
        bitmap.recycle()

        val json = ExportService.buildHistoryJson(demoEvents.take(10))
        assertTrue(json.contains("\"app\": \"REPLAY\""))

        val csv = ExportService.buildAnalyticsCsv(demoEvents.take(50), 30_000L, zone)
        assertTrue(csv.contains("month,play_events,qualified_plays"))
    }
}
