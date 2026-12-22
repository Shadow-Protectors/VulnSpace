package com.vulnspace.app

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.vulnspace.app.data.ai.ExtractionCategory
import com.vulnspace.app.data.ai.HybridContentExtractor
import com.vulnspace.app.data.ai.PageFetcher
import com.vulnspace.app.data.ai.PageText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class LiveExtractionTest {
    @Test fun extractsEventFromSuppliedEvidence() = runBlocking {
        val expectedSource = InstrumentationRegistry.getArguments().getString("expectedInferenceSource")
        assumeTrue(expectedSource in setOf("ON_DEVICE", "CLOUD"))
        val evidence = "Campus Capture The Flag is an online CTF competition. Registration closes on 2026-11-28 at 12:00 UTC."
        val extractor = HybridContentExtractor(fetcher = PageFetcher { PageText("", "", "", evidence) })
        ActivityScenario.launch(MainActivity::class.java).use {
            val result = extractor.extract("https://example.com/event").getOrThrow()
            assertEquals(expectedSource, result.inferenceSource.name)
            org.junit.Assert.assertTrue(result.details.title.isNotBlank())
            assertEquals(ExtractionCategory.CTF, result.details.category)
            assertEquals("2026-11-28T12:00:00Z", result.details.registrationDeadline)
        }
    }
}
