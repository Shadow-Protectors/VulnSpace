package com.vulnspace.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vulnspace.app.data.ai.*
import com.vulnspace.app.data.repository.LinkSubmission
import com.vulnspace.app.data.repository.LinkSubmissionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class SubmitStep {
    IDLE, URL_RECEIVED, CHECKING_FORMAT, ANALYZING_PAGE,
    EXTRACTING_DETAILS, CHECKING_SAFETY, PREPARING_CARD,
    READY, FAILED, BLOCKED, NEEDS_REVIEW
}

typealias ExtractedMetadata = com.vulnspace.app.domain.model.ContentDraft

data class SubmitUrlUiState(
    val url: String = "",
    val communityId: String = "",
    val manual: Boolean = false,
    val editing: Boolean = false,
    val isUrlValid: Boolean = false,
    val step: SubmitStep = SubmitStep.IDLE,
    val contentId: String = "",
    val isPublishing: Boolean = false,
    val metadata: ExtractedMetadata? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val inferenceSource: ExtractionSource? = null,
    val extractionQuality: ExtractionQuality? = null
)

class SubmitUrlViewModel(
    private val submission: LinkSubmission = LinkSubmissionRepository,
    private val inference: ContentInference = FirebaseContentInference()
) : ViewModel() {
    private var extractionJob: Job? = null
    private val _uiState = MutableStateFlow(SubmitUrlUiState())
    val uiState: StateFlow<SubmitUrlUiState> = _uiState.asStateFlow()

    fun startManual(communityId: String) {
        val current = _uiState.value
        if (current.isPublishing || current.step == SubmitStep.BLOCKED) return
        extractionJob?.cancel()
        _uiState.value = SubmitUrlUiState(
            url = current.url, communityId = communityId, manual = true, step = SubmitStep.READY,
            contentId = current.contentId.takeIf { current.communityId == communityId }.orEmpty(),
            metadata = current.metadata?.takeIf { current.communityId == communityId } ?: ExtractedMetadata()
        )
    }
    fun edit(content: com.vulnspace.app.domain.model.Content) {
        extractionJob?.cancel()
        _uiState.value = SubmitUrlUiState(
            communityId = content.communityId, contentId = content.id, url = content.sourceUrl,
            manual = true, editing = true, step = SubmitStep.READY,
            metadata = ExtractedMetadata(title = content.title, description = content.description.orEmpty(), category = content.category,
                organizer = content.organizer.orEmpty(), registrationDeadline = content.registrationDeadline.orEmpty(),
                startDate = content.startDate.orEmpty(), endDate = content.endDate.orEmpty(),
                eligibility = content.eligibility.orEmpty(), eventPlatform = content.eventPlatform.orEmpty(),
                registrationUrl = content.registrationLink.orEmpty(), mode = content.mode.orEmpty(), location = content.location.orEmpty(), tags = content.tags.joinToString(", "), safetyStatus = content.safetyStatus.orEmpty())
        )
    }

    fun onUrlChange(url: String) {
        if (_uiState.value.isPublishing) return
        extractionJob?.cancel()
        val valid = runCatching { PublicPagePolicy.url(url.trim()) }.isSuccess
        _uiState.update {
            if (it.manual) it.copy(url = url, isUrlValid = valid, errorMessage = null, infoMessage = null)
            else it.copy(url = url, isUrlValid = valid, errorMessage = null, infoMessage = null,
                step = SubmitStep.IDLE, contentId = "", metadata = null, inferenceSource = null, extractionQuality = null)
        }
    }

    fun onMetadataChange(metadata: ExtractedMetadata) {
        if (!_uiState.value.isPublishing) _uiState.update { it.copy(metadata = metadata) }
    }

    fun pauseAnalysis() {
        if (_uiState.value.step == SubmitStep.ANALYZING_PAGE) {
            extractionJob?.cancel()
            _uiState.update { it.copy(step = SubmitStep.IDLE, errorMessage = null) }
        }
    }

    fun submit(communityId: String) {
        if (_uiState.value.step !in listOf(SubmitStep.IDLE, SubmitStep.FAILED) || _uiState.value.isPublishing) return
        val url = _uiState.value.url.trim()
        if (!_uiState.value.isUrlValid) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid URL starting with https://") }
            return
        }
        if (communityId.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Community is still loading. Try again in a moment.") }
            return
        }

        _uiState.update { it.copy(communityId = communityId, step = SubmitStep.ANALYZING_PAGE, errorMessage = null, infoMessage = null) }
        extractionJob = viewModelScope.launch {
            try {
                val draft = submission.prepare(communityId, url)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                _uiState.update { it.copy(contentId = draft.id, url = draft.sourceUrl, metadata = draft.metadata) }
                if (draft.html.isBlank()) throw PageFetchException()
                val extractor = HybridContentExtractor(PageFetcher {
                    PublicPageFetcher().parseScreenedPage(draft.html, draft.finalUrl)
                }, inference)
                val extractionResult = extractor.extract(draft.sourceUrl)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                extractionResult.onSuccess { result ->
                    val extracted = result.details
                    if (_uiState.value.contentId != draft.id) return@onSuccess
                    val metadata = ExtractedMetadata(
                        title = extracted.title,
                        description = extracted.description,
                        category = extracted.category.name,
                        organizer = extracted.organizer,
                        registrationDeadline = extracted.registrationDeadline.orEmpty(),
                        startDate = extracted.startDate.orEmpty(),
                        endDate = extracted.endDate.orEmpty(),
                        mode = extracted.isOnline?.let { if (it) "ONLINE" else "OFFLINE" }.orEmpty(),
                        location = extracted.location,
                        tags = extracted.tags.joinToString(", "),
                        safetyStatus = draft.metadata.safetyStatus,
                        eligibility = extracted.eligibility,
                        eventPlatform = extracted.eventPlatform,
                        registrationUrl = extracted.registrationUrl,
                        evidence = extracted.evidence,
                        extractionQuality = result.extractionQuality.name,
                        supplementarySourceUrl = result.supplementarySourceUrl.orEmpty()
                    )
                    val isEvent = metadata.isEvent
                    val hasAnyEventDate = !extracted.startDate.isNullOrBlank() || !extracted.endDate.isNullOrBlank()
                    val needsReview = result.hasConflictingDates || result.extractionQuality == ExtractionQuality.METADATA_ONLY ||
                        (isEvent && !hasAnyEventDate && result.extractionQuality != ExtractionQuality.FULL_CONTENT)
                    val finalStep = if (needsReview) SubmitStep.NEEDS_REVIEW else SubmitStep.READY
                    val infoMsg = when {
                        result.hasConflictingDates ->
                            "Conflicting event dates were found across public sources. Please verify dates before publishing."
                        needsReview ->
                            "Only partial details were available. Check them before publishing."
                        isEvent && hasAnyEventDate && extracted.registrationDeadline.isNullOrBlank() ->
                            "Event details recovered, but the registration deadline could not be verified."
                        else -> null
                    }
                    _uiState.update {
                        it.copy(
                            step = finalStep,
                            url = draft.sourceUrl,
                            metadata = metadata,
                            inferenceSource = result.inferenceSource,
                            extractionQuality = result.extractionQuality,
                            errorMessage = null,
                            infoMessage = infoMsg
                        )
                    }
                }.onFailure { failure ->
                    val rootCause = failure.cause ?: failure
                    ExtractionLogger.logError("VIEWMODEL_STATE_FAILED", rootCause)
                    _uiState.update {
                        it.copy(
                            step = SubmitStep.FAILED,
                            errorMessage = when (failure) {
                                is InferenceFailedException -> userFacingInferenceError(failure)
                                is PageFetchException -> failure.message ?: "Could not read this page. Retry or add details manually."
                                else -> "Could not read this page. Retry or add details manually."
                            }
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: PageFetchException) {
                _uiState.update { it.copy(
                    step = if (e.blocked) SubmitStep.BLOCKED else SubmitStep.FAILED,
                    errorMessage = if (e.blocked) null else e.message
                ) }
            } catch (e: Exception) {
                ExtractionLogger.logError("VIEWMODEL_STATE_FAILED", e)
                _uiState.update {
                    it.copy(
                        step = SubmitStep.FAILED,
                        errorMessage = "Could not read this page. Retry or add details manually."
                    )
                }
            }
        }
    }

    fun confirmPublish(onSuccess: () -> Unit) {
        val current = _uiState.value
        val metadata = current.metadata ?: return
        if (current.isPublishing || current.step !in listOf(SubmitStep.READY, SubmitStep.NEEDS_REVIEW)) return
        _uiState.update { it.copy(isPublishing = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                com.vulnspace.app.data.repository.ContentRepository().save(current.communityId, current.contentId, current.url, metadata)
                _uiState.value = SubmitUrlUiState()
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: IllegalArgumentException) {
                _uiState.update { it.copy(isPublishing = false, errorMessage = e.message) }
            } catch (_: Exception) {
                _uiState.update { it.copy(isPublishing = false, errorMessage = "Could not save. Check dates, category and duplicate links, then retry.") }
            }
        }
    }

    fun reset() {
        if (_uiState.value.isPublishing) return
        extractionJob?.cancel()
        _uiState.value = SubmitUrlUiState()
    }

    internal fun userFacingInferenceError(failure: InferenceFailedException): String {
        val cause = failure.cause ?: return "AI extraction failed. Retry or add details manually."
        if (isAppCheckFailure(cause)) {
            return "App verification failed. Retry or add details manually."
        }
        val className = cause.javaClass.simpleName
        return when {
            className.contains("APINotConfigured") || className.contains("ServiceDisabled") ->
                "AI analysis is unavailable. Add details manually."
            className.contains("QuotaExceeded") ->
                "AI extraction quota exceeded. Retry shortly or add details manually."
            className.contains("RequestTimeout") || className.contains("Timeout") ->
                "AI extraction timed out. Retry extraction or add details manually."
            className.contains("UnsupportedUserLocation") ->
                "AI extraction is unavailable in this region. Add details manually."
            else -> "AI extraction failed. Retry or add details manually."
        }
    }
}
