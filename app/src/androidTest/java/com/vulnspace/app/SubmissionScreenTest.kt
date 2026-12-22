package com.vulnspace.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.vulnspace.app.data.repository.LinkSubmission
import com.vulnspace.app.data.repository.ScreenedDraft
import com.vulnspace.app.data.ai.ContentInference
import com.vulnspace.app.data.ai.ExtractionSource
import com.vulnspace.app.data.ai.InferenceResult
import com.vulnspace.app.data.ai.PageFetchException
import com.vulnspace.app.presentation.viewmodel.SubmitUrlViewModel
import com.vulnspace.app.domain.model.ContentDraft
import com.vulnspace.app.presentation.viewmodel.SubmitStep
import com.vulnspace.app.presentation.viewmodel.SubmitUrlUiState
import com.vulnspace.app.ui.screens.SubmitUrlScreen
import com.vulnspace.app.ui.theme.VulnSpaceTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SubmissionScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun previewKeepsLogisticsEditableAndPublishesOnlyOnConfirmation() {
        var published: ContentDraft? = null
        compose.setContent {
            var state by remember { mutableStateOf(SubmitUrlUiState(
                step = SubmitStep.READY, url = "https://example.com/event", inferenceSource = ExtractionSource.CLOUD,
                metadata = ContentDraft(title = "Community CTF", category = "CTF", location = "Kovilpatti", mode = "ONLINE")
            )) }
            VulnSpaceTheme {
                SubmitUrlScreen(state, {}, {}, {}, { published = state.metadata }, {},
                    { state = state.copy(metadata = it) }, onBack = {})
            }
        }
        compose.onNodeWithText("Analyzed in cloud").assertExists().assertHasNoClickAction()
        compose.onNodeWithText("Kovilpatti").performScrollTo().performTextReplacement("Chennai")
        compose.onNodeWithText("ONLINE").performScrollTo().performClick()
        compose.onNodeWithText("In person").performClick()
        compose.runOnIdle { assertNull(published) }
        compose.onNodeWithText("Publish to community").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("Chennai", published?.location)
            assertEquals("OFFLINE", published?.mode)
        }
    }

    @Test fun failedAnalysisOffersRetryAndPreservesLinkForManualEntry() {
        val url = "https://example.com/event"
        var attempts = 0
        val vm = SubmitUrlViewModel(LinkSubmission { _, link ->
            attempts++
            ScreenedDraft("draft", link, link, ContentDraft(), "")
        })
        vm.onUrlChange(url)
        compose.setContent {
            val state by vm.uiState.collectAsState()
            VulnSpaceTheme {
                SubmitUrlScreen(state, vm::onUrlChange, { vm.submit("community") },
                    { vm.startManual("community") }, {}, vm::reset, vm::onMetadataChange, onBack = {})
            }
        }
        compose.onNodeWithText("Analyze Link").performClick()
        compose.onNodeWithText("Publish to community").assertDoesNotExist()
        compose.onNodeWithText("Retry extraction").performClick()
        compose.runOnIdle { assertEquals(2, attempts) }
        compose.onNodeWithText("Add manually").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(url, vm.uiState.value.url)
            assertEquals("draft", vm.uiState.value.contentId)
            assertTrue(vm.uiState.value.metadata!!.title.isBlank())
            assertNull(vm.uiState.value.inferenceSource)
        }
    }

    @Test fun idleAndManualFormsDoNotClaimAiAnalysis() {
        compose.setContent {
            VulnSpaceTheme {
                SubmitUrlScreen(SubmitUrlUiState(), {}, {}, {}, {}, {}, {}, onBack = {})
            }
        }
        compose.onNodeWithText("Analyzed on device").assertDoesNotExist()
        compose.onNodeWithText("Analyzed in cloud").assertDoesNotExist()
        compose.onNodeWithText("Analyze Link").assertIsNotEnabled()
        compose.onNodeWithText("Add manually").assertIsEnabled()
    }

    @Test fun analyzedDraftKeepsScreenedIdentityAndIgnoresInventedRegistrationLinks() {
        val url = "https://example.org/ctf"
        val vm = SubmitUrlViewModel(
            LinkSubmission { _, link ->
                ScreenedDraft("claim", link, link, ContentDraft(safetyStatus = "LOW_RISK"),
                    "<title>Campus CTF</title>")
            },
            ContentInference {
                InferenceResult(
                    """{"title":"Campus CTF","category":"CTF","registrationUrl":"https://example.org/invented"}""",
                    ExtractionSource.ON_DEVICE
                )
            }
        )
        compose.runOnIdle {
            vm.onUrlChange(url)
            vm.submit("community")
        }
        compose.waitUntil(10_000) { vm.uiState.value.step != SubmitStep.ANALYZING_PAGE }
        val state = vm.uiState.value
        assertEquals(SubmitStep.NEEDS_REVIEW, state.step)
        assertEquals(ExtractionSource.ON_DEVICE, state.inferenceSource)
        assertEquals("claim", state.contentId)
        assertEquals("LOW_RISK", state.metadata?.safetyStatus)
        assertEquals("", state.metadata?.registrationUrl)
        compose.runOnIdle { vm.onUrlChange("https://example.org/another") }
        assertEquals("", vm.uiState.value.contentId)
        assertNull(vm.uiState.value.metadata)
    }

    @Test fun blockedPageNeverReachesInferenceOrPublication() {
        val vm = SubmitUrlViewModel(
            LinkSubmission { _, _ -> throw PageFetchException(blocked = true) },
            ContentInference { error("Blocked page reached inference") }
        )
        compose.runOnIdle {
            vm.onUrlChange("https://example.org/event")
            vm.submit("community")
            vm.startManual("community")
            vm.confirmPublish { fail("Unexpected publication") }
        }
        assertEquals(SubmitStep.BLOCKED, vm.uiState.value.step)
        assertNull(vm.uiState.value.metadata)
    }
}
