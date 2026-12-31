package com.muzrc.voltpulse.ui.screens.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.voltpulse.data.local.entity.ChargeSessionEntity
import com.muzrc.voltpulse.data.repository.BatteryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BatteryRepository(application)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.cleanupMicroSessions()
        }
    }

    val sessions: StateFlow<List<ChargeSessionEntity>> = repository
        .observeAllSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun deleteSessionsForDay(year: Int, monthZeroBased: Int, dayOfMonth: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val startCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, monthZeroBased)
                set(Calendar.DAY_OF_MONTH, dayOfMonth)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMs = startCal.timeInMillis
            startCal.add(Calendar.DAY_OF_MONTH, 1)
            val endMs = startCal.timeInMillis
            repository.deleteSessionsForDayRange(startMs, endMs)
        }
    }
}
