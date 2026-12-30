package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EminiApplication
import com.example.data.apinex.ApinexModelSpec
import com.example.data.apinex.AttachmentPayload
import com.example.data.apinex.MissingApinexKeyException
import com.example.data.apinex.ModelHealthSnapshot
import com.example.data.db.ActionLogEntity
import com.example.data.db.ApkEntryEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.LocalModelEntity
import com.example.data.db.WakePhraseEntity
import com.example.data.github.GitHubReleaseFetcher
import com.example.data.hf.HfModelSummary
import com.example.data.hf.HfRepoFile
import com.example.data.hf.ModelFormatFilter
import com.example.data.prefs.EminiSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.example.engine.ActionSchema
import com.example.engine.AssistantAction
import com.example.engine.AttachmentProcessor
import com.example.engine.ExecutionCallbacks
import com.example.engine.OnDeviceWakeEngine
import com.example.engine.VoiceController
import com.example.engine.WakeEngineStatus
import com.example.engine.WakePhraseMatcher
import com.example.services.EminiOverlayService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class OrbState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    EXECUTING("Executing"),
    ERROR("Needs Attention")
}

class EminiViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as EminiApplication).container
    private val db = container.database
    private val prefs = container.preferences
    private val repo = container.apinexRepository
    private val hfRepo = container.huggingFaceRepository
    private val router = container.router
    private val actionEngine = container.actionQueueEngine
    private val activeDownloadJobs = mutableMapOf<Long, Job>()

    val settings: StateFlow<EminiSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, EminiSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = db.chatMessageDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val wakePhrases: StateFlow<List<WakePhraseEntity>> = db.wakePhraseDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val apkEntries: StateFlow<List<ApkEntryEntity>> = db.apkEntryDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actionLogs: StateFlow<List<ActionLogEntity>> = db.actionLogDao().observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localModels: StateFlow<List<LocalModelEntity>> = db.localModelDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Open-Weight Model Hub state (zero login required)
    private val _hfQuery = MutableStateFlow("")
    val hfQuery: StateFlow<String> = _hfQuery.asStateFlow()

    private val _hfFilter = MutableStateFlow(ModelFormatFilter.GGUF)
    val hfFilter: StateFlow<ModelFormatFilter> = _hfFilter.asStateFlow()

    private val _hfResults = MutableStateFlow<List<HfModelSummary>>(emptyList())
    val hfResults: StateFlow<List<HfModelSummary>> = _hfResults.asStateFlow()

    private val _hfSearching = MutableStateFlow(false)
    val hfSearching: StateFlow<Boolean> = _hfSearching.asStateFlow()

    private val _hfError = MutableStateFlow<String?>(null)
    val hfError: StateFlow<String?> = _hfError.asStateFlow()

    private val _inspectedRepo = MutableStateFlow<HfModelSummary?>(null)
    val inspectedRepo: StateFlow<HfModelSummary?> = _inspectedRepo.asStateFlow()

    private val _inspectedFiles = MutableStateFlow<List<HfRepoFile>>(emptyList())
    val inspectedFiles: StateFlow<List<HfRepoFile>> = _inspectedFiles.asStateFlow()

    private val _inspectedLoading = MutableStateFlow(false)
    val inspectedLoading: StateFlow<Boolean> = _inspectedLoading.asStateFlow()

    private val _inspectedError = MutableStateFlow<String?>(null)
    val inspectedError: StateFlow<String?> = _inspectedError.asStateFlow()

    private val _ghFetching = MutableStateFlow(false)
    val ghFetching: StateFlow<Boolean> = _ghFetching.asStateFlow()

    private val _ghStatus = MutableStateFlow<String?>(null)
    val ghStatus: StateFlow<String?> = _ghStatus.asStateFlow()

    val models: StateFlow<List<ApinexModelSpec>> = router.models
    val healthSnapshots: StateFlow<Map<String, ModelHealthSnapshot>> = router.healthSnapshots
    val lastSwitchBanner: StateFlow<String?> = router.lastSwitchBanner
    val actionQueue: StateFlow<List<AssistantAction>> = actionEngine.queue

    val apiKeyConfigured: Boolean get() = repo.isApiKeyConfigured()
    val hasImageGenCapability: Boolean get() = router.hasImageGenerationCapability()
    val hasVideoGenCapability: Boolean get() = router.hasVideoGenerationCapability()

    private val _orbState = MutableStateFlow(OrbState.IDLE)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<AttachmentPayload?>(null)
    val pendingAttachment: StateFlow<AttachmentPayload?> = _pendingAttachment.asStateFlow()

    private val _isSyncingModels = MutableStateFlow(false)
    val isSyncingModels: StateFlow<Boolean> = _isSyncingModels.asStateFlow()

    private val _openPhotoEditorSignal = MutableStateFlow(false)
    val openPhotoEditorSignal: StateFlow<Boolean> = _openPhotoEditorSignal.asStateFlow()

    private val _openApkHubSignal = MutableStateFlow(false)
    val openApkHubSignal: StateFlow<Boolean> = _openApkHubSignal.asStateFlow()

    private val _openPermissionsSignal = MutableStateFlow(false)
    val openPermissionsSignal: StateFlow<Boolean> = _openPermissionsSignal.asStateFlow()

    private val _activeCropBitmap = MutableStateFlow<Bitmap?>(null)
    val activeCropBitmap: StateFlow<Bitmap?> = _activeCropBitmap.asStateFlow()

    private val _activeCropUri = MutableStateFlow<Uri?>(null)
    val activeCropUri: StateFlow<Uri?> = _activeCropUri.asStateFlow()

    val wakeEngine: OnDeviceWakeEngine = OnDeviceWakeEngine(
        context = application,
        phrasesProvider = { wakePhrases.value },
        allowWithoutEminiProvider = { settings.value.allowWithoutEminiWord },
        onWakeTriggered = { phrase, trailing ->
            _statusMessage.value = "On-device wake: \"$phrase\""
            if (trailing.isNotBlank()) {
                submitCommand(trailing)
            } else {
                voiceController.speak("Yes?")
                startVoiceListening()
            }
        }
    )

    val wakeEngineStatus: StateFlow<WakeEngineStatus> = wakeEngine.status

    val voiceController = VoiceController(
        context = application,
        onTranscriptFinal = { transcript ->
            handleVoiceTranscript(transcript)
            wakeEngine.resumeIfArmed()
        },
        onError = { err ->
            _orbState.value = OrbState.ERROR
            _statusMessage.value = err
            wakeEngine.resumeIfArmed()
        }
    )

    val audioLevel: StateFlow<Float> = voiceController.audioLevel
    val partialTranscript: StateFlow<String> = voiceController.partialText

    init {
        viewModelScope.launch {
            if (db.wakePhraseDao().count() == 0) {
                WakePhraseMatcher.defaultEntities().forEach { db.wakePhraseDao().insert(it) }
            }
            if (repo.isApiKeyConfigured()) {
                syncModels()
            }
        }
    }

    fun startVoiceListening() {
        wakeEngine.suspendForForegroundVoice()
        _statusMessage.value = null
        _orbState.value = OrbState.LISTENING
        voiceController.startListening()
    }

    fun stopVoiceListening() {
        voiceController.stopListening()
        if (_orbState.value == OrbState.LISTENING) {
            _orbState.value = OrbState.IDLE
        }
        wakeEngine.resumeIfArmed()
    }

    private fun handleVoiceTranscript(transcript: String) {
        viewModelScope.launch {
            val currentSettings = prefs.settingsFlow.first()
            val phrases = wakePhrases.value
            val match = WakePhraseMatcher.match(
                transcript = transcript,
                customPhrases = phrases,
                allowWithoutEminiWord = currentSettings.allowWithoutEminiWord
            )
            val effectiveCommand = if (match.matched && match.strippedCommand.isNotBlank()) {
                _statusMessage.value = "Wake matched: \"${match.matchedPhrase}\""
                match.strippedCommand
            } else if (match.matched && match.strippedCommand.isBlank()) {
                _statusMessage.value = "Yes? Listening for your command…"
                voiceController.speak("I'm listening.")
                startVoiceListening()
                return@launch
            } else {
                transcript
            }
            submitCommand(effectiveCommand)
        }
    }

    fun submitCommand(rawInput: String) {
        val text = rawInput.trim()
        val attachment = _pendingAttachment.value
        if (text.isBlank() && attachment == null) return

        val displayText = text.ifBlank { "Analyze attached file: ${attachment?.displayName}" }
        _pendingAttachment.value = null
        _statusMessage.value = null

        viewModelScope.launch {
            db.chatMessageDao().insert(
                ChatMessageEntity(
                    role = "user",
                    content = displayText,
                    attachmentName = attachment?.displayName,
                    attachmentMime = attachment?.mimeType
                )
            )
            _orbState.value = OrbState.THINKING

            val currentSettings = prefs.settingsFlow.first()
            val localFastActions = ActionSchema.parseLocalFastActions(displayText)

            if (!repo.isApiKeyConfigured()) {
                if (localFastActions.isNotEmpty()) {
                    _orbState.value = OrbState.EXECUTING
                    db.chatMessageDao().insert(
                        ChatMessageEntity(
                            role = "assistant",
                            content = "Executed offline fast-path (${localFastActions.joinToString { it.label }}). Add APINEX_API_KEY in AI Studio Secrets for full AI reasoning.",
                            modelUsed = "local/fast-path"
                        )
                    )
                    executeQueue(displayText, "local/fast-path", localFastActions)
                    _orbState.value = OrbState.IDLE
                } else {
                    _orbState.value = OrbState.ERROR
                    val msg = "APINEX_API_KEY is missing. Set it in the AI Studio Secrets panel to chat with APinex models. Offline commands like \"set alarm 7 am\", \"scroll down\", or \"airplane mode\" still work right now."
                    _statusMessage.value = msg
                    db.chatMessageDao().insert(
                        ChatMessageEntity(role = "assistant", content = msg, modelUsed = "system")
                    )
                }
                return@launch
            }

            val history = messages.value.takeLast(8).map { it.role to it.content }
            val result = repo.sendCommand(
                userPrompt = displayText,
                systemPrompt = ActionSchema.SYSTEM_PROMPT,
                history = history,
                attachment = attachment,
                autoSwitch = currentSettings.autoSwitchEnabled,
                preferredModelId = currentSettings.selectedModelId,
                failoverTimeoutMs = currentSettings.failoverTimeoutMs,
                enableWebSearch = currentSettings.webSearchAutoEnabled
            )

            result.onSuccess { routed ->
                val parsed = ActionSchema.parseModelResponse(routed.text)
                val finalActions = if (parsed.actions.isNotEmpty()) parsed.actions else localFastActions

                val enrichedReply = buildString {
                    append(parsed.replyText)
                    if (routed.webResults.isNotEmpty()) {
                        append("\n\nSources:")
                        routed.webResults.take(3).forEach { r ->
                            append("\n• ${r.title}: ${r.url}")
                        }
                    }
                }

                db.chatMessageDao().insert(
                    ChatMessageEntity(
                        role = "assistant",
                        content = enrichedReply,
                        modelUsed = routed.modelUsed,
                        latencyMs = routed.latencyMs,
                        switchedFromModel = routed.switchedFromModel,
                        actionsJson = parsed.rawActionsJson
                    )
                )

                if (currentSettings.speakRepliesEnabled) {
                    voiceController.speak(parsed.replyText)
                }

                if (finalActions.isNotEmpty()) {
                    _orbState.value = OrbState.EXECUTING
                    executeQueue(displayText, routed.modelUsed, finalActions)
                }
                _orbState.value = OrbState.IDLE
            }.onFailure { err ->
                if (err is MissingApinexKeyException) {
                    _orbState.value = OrbState.ERROR
                    _statusMessage.value = err.message
                } else if (localFastActions.isNotEmpty()) {
                    _orbState.value = OrbState.EXECUTING
                    db.chatMessageDao().insert(
                        ChatMessageEntity(
                            role = "assistant",
                            content = "APinex timed out (${err.message}). Ran offline device action instead.",
                            modelUsed = "local/fallback"
                        )
                    )
                    executeQueue(displayText, "local/fallback", localFastActions)
                    _orbState.value = OrbState.IDLE
                } else {
                    _orbState.value = OrbState.ERROR
                    val msg = "APinex error: ${err.message ?: "Unable to reach gateway"}"
                    _statusMessage.value = msg
                    db.chatMessageDao().insert(
                        ChatMessageEntity(role = "assistant", content = msg, modelUsed = "error")
                    )
                }
            }
        }
    }

    private suspend fun executeQueue(
        command: String,
        modelUsed: String?,
        actions: List<AssistantAction>
    ) {
        actionEngine.enqueueAndExecute(
            commandText = command,
            modelUsed = modelUsed,
            actions = actions,
            callbacks = ExecutionCallbacks(
                onOpenPhotoEditor = { _openPhotoEditorSignal.value = true },
                onOpenApkHub = { _openApkHubSignal.value = true },
                onSpeak = { voiceController.speak(it) },
                onOpenPermissions = { _openPermissionsSignal.value = true }
            )
        )
    }

    fun attachFile(uri: Uri) {
        viewModelScope.launch {
            val payload = AttachmentProcessor.readUri(getApplication(), uri)
            if (payload != null) {
                _pendingAttachment.value = payload
                _statusMessage.value = "Attached ${payload.displayName}"
            } else {
                _statusMessage.value = "Could not read selected file."
            }
        }
    }

    fun attachEditedBitmap(bitmap: Bitmap, label: String = "edited_photo.jpg") {
        viewModelScope.launch {
            val dataUrl = AttachmentProcessor.bitmapToDataUrl(bitmap)
            _pendingAttachment.value = AttachmentPayload(
                displayName = label,
                mimeType = "image/jpeg",
                sizeBytes = dataUrl.length.toLong(),
                imageDataUrl = dataUrl
            )
            _statusMessage.value = "Edited photo attached — ask Emini anything about it."
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun setCropSourceUri(uri: Uri?) {
        _activeCropUri.value = uri
    }

    fun consumePhotoEditorSignal() { _openPhotoEditorSignal.value = false }
    fun consumeApkHubSignal() { _openApkHubSignal.value = false }
    fun consumePermissionsSignal() { _openPermissionsSignal.value = false }
    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearActionQueue() { actionEngine.clearQueue() }
    fun clearChatHistory() { viewModelScope.launch { db.chatMessageDao().clearAll() } }

    fun syncModels() {
        viewModelScope.launch {
            _isSyncingModels.value = true
            val res = repo.syncLiveModels()
            _isSyncingModels.value = false
            res.onSuccess { count ->
                _statusMessage.value = "Synced $count live model(s) from APinex."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Model sync failed."
            }
        }
    }

    fun resetModelHealth() = router.resetHealth()
    fun dismissSwitchBanner() = router.clearBanner()

    // Settings updates
    fun setAutoSwitch(enabled: Boolean) = viewModelScope.launch { prefs.setAutoSwitch(enabled) }
    fun selectModel(modelId: String) = viewModelScope.launch {
        prefs.setSelectedModel(modelId)
        _statusMessage.value = "Preferred model set to ${modelId.removePrefix("free/")}"
    }
    fun setFailoverTimeoutMs(ms: Int) = viewModelScope.launch { prefs.setFailoverTimeoutMs(ms) }
    fun setSpeakReplies(enabled: Boolean) = viewModelScope.launch { prefs.setSpeakReplies(enabled) }
    fun setAllowWithoutEmini(enabled: Boolean) = viewModelScope.launch { prefs.setAllowWithoutEmini(enabled) }
    fun setWebSearchAuto(enabled: Boolean) = viewModelScope.launch { prefs.setWebSearchAuto(enabled) }
    fun setPauseWakeOnScreenOff(enabled: Boolean) = viewModelScope.launch {
        prefs.setPauseWakeOnScreenOff(enabled)
        if (settings.value.continuousWakeEnabled) {
            wakeEngine.start(enabled, settings.value.pauseWakeOnBatterySaver)
        }
    }
    fun setPauseWakeOnBatterySaver(enabled: Boolean) = viewModelScope.launch {
        prefs.setPauseWakeOnBatterySaver(enabled)
        if (settings.value.continuousWakeEnabled) {
            wakeEngine.start(settings.value.pauseWakeOnScreenOff, enabled)
        }
    }
    fun toggleOnDeviceWakeEngine(enabled: Boolean) = viewModelScope.launch {
        prefs.setContinuousWake(enabled)
        if (enabled) {
            wakeEngine.start(settings.value.pauseWakeOnScreenOff, settings.value.pauseWakeOnBatterySaver)
        } else {
            wakeEngine.stop()
        }
    }
    fun acceptAccessibilityDisclosure() = viewModelScope.launch { prefs.setAccessibilityDisclosureAccepted(true) }
    fun acceptNotificationDisclosure() = viewModelScope.launch { prefs.setNotificationDisclosureAccepted(true) }

    fun toggleOverlayService(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setOverlayWake(enabled)
            if (enabled) EminiOverlayService.start(getApplication())
            else EminiOverlayService.stop(getApplication())
        }
    }

    // Wake phrases CRUD
    fun addWakePhrase(phrase: String) {
        val clean = phrase.trim().lowercase()
        if (clean.length < 2) return
        viewModelScope.launch {
            db.wakePhraseDao().insert(
                WakePhraseEntity(phrase = clean, enabled = true, isBuiltIn = false)
            )
            _statusMessage.value = "Added wake phrase \"$clean\""
        }
    }

    fun toggleWakePhrase(entry: WakePhraseEntity) {
        viewModelScope.launch { db.wakePhraseDao().update(entry.copy(enabled = !entry.enabled)) }
    }

    fun deleteWakePhrase(entry: WakePhraseEntity) {
        viewModelScope.launch { db.wakePhraseDao().delete(entry) }
    }

    // APK Hub CRUD
    fun addApkEntry(appName: String, version: String, downloadUrl: String, notes: String) {
        val cleanUrl = downloadUrl.trim()
        if (appName.isBlank() || cleanUrl.isBlank()) return
        val normalized = if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            "https://$cleanUrl"
        } else cleanUrl
        viewModelScope.launch {
            db.apkEntryDao().insert(
                ApkEntryEntity(
                    appName = appName.trim(),
                    version = version.trim().ifBlank { "latest" },
                    downloadUrl = normalized,
                    notes = notes.trim()
                )
            )
            _statusMessage.value = "Saved APK link for ${appName.trim()}"
        }
    }

    fun togglePinApk(entry: ApkEntryEntity) {
        viewModelScope.launch { db.apkEntryDao().update(entry.copy(isPinned = !entry.isPinned)) }
    }

    fun fetchGitHubReleaseApk(repoInput: String) {
        viewModelScope.launch {
            _ghFetching.value = true
            _ghStatus.value = null
            val res = GitHubReleaseFetcher.fetchLatestApk(repoInput)
            _ghFetching.value = false
            res.onSuccess { rel ->
                val sizeMb = if (rel.sizeBytes > 0) "%.1f MB".format(rel.sizeBytes / (1024.0 * 1024.0)) else ""
                db.apkEntryDao().insert(
                    ApkEntryEntity(
                        appName = rel.assetName.removeSuffix(".apk"),
                        version = rel.tagName,
                        downloadUrl = rel.downloadUrl,
                        notes = listOf(rel.repo, sizeMb).filter { it.isNotBlank() }.joinToString(" • "),
                        isPinned = true
                    )
                )
                _ghStatus.value = "Found ${rel.assetName} (${rel.tagName}) — ready to download & scan QR!"
            }.onFailure { err ->
                _ghStatus.value = err.message ?: "Could not fetch GitHub Release APK."
            }
        }
    }

    fun deleteApkEntry(entry: ApkEntryEntity) {
        viewModelScope.launch { db.apkEntryDao().delete(entry) }
    }

    fun clearLogs() {
        viewModelScope.launch { db.actionLogDao().clearAll() }
    }

    // Open-Weight Model Hub actions
    fun updateHfQuery(q: String) { _hfQuery.value = q }
    fun selectHfFilter(f: ModelFormatFilter) {
        _hfFilter.value = f
        searchOpenModels()
    }

    fun searchOpenModels() {
        viewModelScope.launch {
            _hfSearching.value = true
            _hfError.value = null
            val res = hfRepo.searchModels(_hfQuery.value, _hfFilter.value)
            _hfSearching.value = false
            res.onSuccess { list ->
                _hfResults.value = list
            }.onFailure { err ->
                _hfError.value = err.message ?: "Could not reach Hugging Face Hub."
            }
        }
    }

    fun inspectHfRepo(repo: HfModelSummary) {
        _inspectedRepo.value = repo
        _inspectedFiles.value = emptyList()
        _inspectedError.value = null
        _inspectedLoading.value = true
        viewModelScope.launch {
            val res = hfRepo.listDownloadableFiles(repo.id)
            _inspectedLoading.value = false
            res.onSuccess { _inspectedFiles.value = it }
                .onFailure { _inspectedError.value = it.message ?: "Could not list files." }
        }
    }

    fun closeInspectedRepo() {
        _inspectedRepo.value = null
    }

    fun startHfDownload(repoId: String, file: HfRepoFile) {
        closeInspectedRepo()
        viewModelScope.launch {
            val rowId = db.localModelDao().insert(
                LocalModelEntity(
                    repoId = repoId,
                    fileName = file.fileName,
                    format = file.format,
                    downloadUrl = file.downloadUrl,
                    totalBytes = file.sizeBytes,
                    downloadedBytes = 0L,
                    status = "DOWNLOADING"
                )
            )
            val job = launch {
                val res = hfRepo.downloadFile(repoId, file.fileName, file.downloadUrl) { dl, total ->
                    db.localModelDao().updateProgress(rowId, dl, total, "DOWNLOADING", null, null)
                }
                res.onSuccess { saved ->
                    db.localModelDao().updateProgress(rowId, saved.length(), saved.length(), "COMPLETED", saved.absolutePath, null)
                    _statusMessage.value = "Downloaded ${file.fileName.substringAfterLast('/')}"
                }.onFailure { err ->
                    if (err is CancellationException) {
                        db.localModelDao().updateProgress(rowId, 0L, file.sizeBytes, "CANCELLED", null, "Cancelled")
                    } else {
                        db.localModelDao().updateProgress(rowId, 0L, file.sizeBytes, "FAILED", null, err.message ?: "Download failed")
                    }
                }
                activeDownloadJobs.remove(rowId)
            }
            activeDownloadJobs[rowId] = job
        }
    }

    fun cancelHfDownload(entry: LocalModelEntity) {
        activeDownloadJobs.remove(entry.id)?.cancel()
        viewModelScope.launch {
            db.localModelDao().updateProgress(entry.id, entry.downloadedBytes, entry.totalBytes, "CANCELLED", null, "Cancelled")
        }
    }

    fun deleteLocalModel(entry: LocalModelEntity) {
        activeDownloadJobs.remove(entry.id)?.cancel()
        hfRepo.deleteLocalFile(entry.localPath)
        viewModelScope.launch { db.localModelDao().delete(entry) }
    }

    fun getInstalledAppsCount(): Int = runCatching { actionEngine.getInstalledApps().size }.getOrDefault(0)

    override fun onCleared() {
        activeDownloadJobs.values.forEach { it.cancel() }
        wakeEngine.release()
        voiceController.release()
        super.onCleared()
    }
}
