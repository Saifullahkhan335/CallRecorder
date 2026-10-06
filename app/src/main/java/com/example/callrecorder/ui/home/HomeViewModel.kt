package com.example.callrecorder.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callrecorder.CallRecorderApp
import com.example.callrecorder.data.Recording
import com.example.callrecorder.data.SourceType
import com.example.callrecorder.recorder.CallRecorderService
import com.example.callrecorder.recorder.RecorderState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ListFilter(val label: String, val type: SourceType?) {
    ALL("All", null),
    PHONE("Phone", SourceType.PHONE),
    WHATSAPP("WhatsApp", SourceType.WHATSAPP),
    VOIP("VoIP", SourceType.VOIP),
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CallRecorderApp
    private val repository = app.repository

    private val _filter = MutableStateFlow(ListFilter.ALL)
    val filter: StateFlow<ListFilter> = _filter.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Null until the first database emission, so the empty state doesn't flash. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val recordings: StateFlow<List<Recording>?> =
        combine(_filter.flatMapLatest { repository.observe(it.type) }, _query) { list, q ->
            list.filter { it.matches(q) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val recorder = RecorderState.state

    val player = AudioPlayer(viewModelScope)

    init {
        // 30-day retention on app open.
        viewModelScope.launch { repository.purgeExpired() }
    }

    fun setFilter(filter: ListFilter) {
        _filter.value = filter
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    fun delete(recording: Recording) {
        if (player.state.value.loadedId == recording.id) player.release()
        viewModelScope.launch { repository.delete(recording) }
    }

    fun startRecording() = CallRecorderService.startManual(app)

    fun stopRecording() = CallRecorderService.stopManual(app)

    override fun onCleared() {
        player.release()
    }
}

/** Matches number/contact/label/package; digits-only queries also match formatted numbers. */
internal fun Recording.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (listOfNotNull(contactOrNumber, sourceLabel, sourcePackage).any { it.contains(q, ignoreCase = true) }) return true
    val digits = q.filter(Char::isDigit)
    return digits.isNotEmpty() && contactOrNumber?.filter(Char::isDigit)?.contains(digits) == true
}
