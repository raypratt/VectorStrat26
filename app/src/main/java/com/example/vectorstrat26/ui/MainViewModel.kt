package com.example.vectorstrat26.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vectorstrat26.data.model.TeamData
import com.example.vectorstrat26.data.repository.ScoutingRepository
import com.example.vectorstrat26.utils.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MainState(
    val sheetId: String = Constants.SHEET_ID,
    val isLoading: Boolean = false,
    val isDataLoaded: Boolean = false,
    val error: String? = null,
    val events: List<String> = emptyList(),
    val selectedEvent: String? = null,
    val teams: List<Int> = emptyList(),
    val lastRefresh: Long = 0
)

class MainViewModel : ViewModel() {
    private val repository = ScoutingRepository()

    private val _state = MutableStateFlow(MainState())
    val state: StateFlow<MainState> = _state.asStateFlow()

    fun updateSheetId(sheetId: String) {
        _state.value = _state.value.copy(sheetId = sheetId)
    }

    fun loadData() {
        val sheetId = _state.value.sheetId
        if (sheetId.isBlank()) {
            _state.value = _state.value.copy(error = "Please enter a Sheet ID")
            return
        }

        _state.value = _state.value.copy(isLoading = true, error = null)

        viewModelScope.launch {
            val failed = repository.fetchAllData(sheetId)
            if (failed.isEmpty()) {
                val events = repository.getEvents()
                val selectedEvent = _state.value.selectedEvent ?: events.firstOrNull()
                val teams = repository.getTeams(selectedEvent)

                _state.value = _state.value.copy(
                    isLoading = false,
                    isDataLoaded = true,
                    events = events,
                    selectedEvent = selectedEvent,
                    teams = teams,
                    lastRefresh = System.currentTimeMillis()
                )
            } else {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = "Sheet tab(s) failed: ${failed.joinToString(", ")} — verify Sheet ID and that sheet is shared publicly."
                )
            }
        }
    }

    fun selectEvent(event: String) {
        val teams = repository.getTeams(event)
        _state.value = _state.value.copy(
            selectedEvent = event,
            teams = teams
        )
    }

    fun getTeamData(team: Int): TeamData {
        return repository.getTeamData(team, _state.value.selectedEvent)
    }

    fun refreshData() {
        loadData()
    }
}
