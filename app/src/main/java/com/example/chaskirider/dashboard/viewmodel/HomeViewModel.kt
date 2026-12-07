package com.example.chaskirider.dashboard.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chaskirider.feature.rider.domain.RiderPolicy
import com.example.chaskirider.feature.rider.domain.RiderOnboardingService
import com.example.chaskirider.feature.orders.domain.DemandZone
import com.example.chaskirider.feature.orders.domain.OfferAction
import com.example.chaskirider.feature.orders.domain.OfferRepository
import com.example.chaskirider.core.platform.location.LocationRepository
import com.example.chaskirider.feature.rider.domain.RiderRepository
import com.example.chaskirider.feature.rider.domain.RiderSession
import com.example.chaskirider.core.text.TextKey
import com.example.chaskirider.core.text.TextProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val profiles: RiderRepository,
    private val locations: LocationRepository,
    private val texts: TextProvider,
    private val offers: OfferRepository,
    private val session: RiderSession,
    private val forecast: (Long) -> List<DemandZone> = { emptyList() },
    private val pendingDemoZones: ((Long) -> List<DemandZone>)? = null
) : ViewModel() {
    private val state = MutableStateFlow(HomeUiState())
    val uiState = state.asStateFlow()
    private var updateJob: Job? = null
    private var locationJob: Job? = null
    private var zonesJob: Job? = null
    private var zonesRequestedFor: String? = null
    init {
        viewModelScope.launch {
            session.user.collect { user ->
                if (state.value.user?.id != user?.id) {
                    updateJob?.cancel(); locationJob?.cancel(); zonesJob?.cancel()
                    zonesRequestedFor = null
                    state.value = HomeUiState(user = user, hasLocationPermission = state.value.hasLocationPermission)
                } else state.update { it.copy(user = user) }
                // HU05: primera carga de zonas de demanda al iniciar sesión.
                if (user != null && zonesRequestedFor != user.id) {
                    zonesRequestedFor = user.id
                    refreshZones()
                }
            }
        }
    }
    suspend fun observeForecast() {
        while (true) {
            val now = System.currentTimeMillis()
            val hour = now / 3_600_000L + 1
            val zones = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { forecast(hour) }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            val demo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { pendingDemoZones?.invoke(now) }
            state.update { it.updateZones(current = demo ?: it.currentZones, forecast = zones)
                .copy(forecastLoaded = true, demoDemandEnabled = demo != null) }
            val interval = if (demo == null) 3_600_000L else 300_000L
            kotlinx.coroutines.delay(((now / interval + 1) * interval - System.currentTimeMillis()).coerceAtLeast(1))
        }
    }
    fun clearError() { state.update { it.copy(errorMessage = null, locationUnavailable = false) } }
    fun reportError(message: String) { state.update { it.copy(errorMessage = message) } }
    fun setLocationPermission(granted: Boolean) {
        if (!granted) locationJob?.cancel()
        state.update { it.copy(hasLocationPermission = granted,
            location = if (granted) it.location else null,
            isLocating = if (granted) it.isLocating else false) }
    }
    fun locate() {
        if (state.value.user?.isAvailable != true) return
        if (!state.value.hasLocationPermission || state.value.isLocating) return
        state.update { it.copy(isLocating = true, locationUnavailable = false) }
        val owner = state.value.user?.id
        locationJob = viewModelScope.launch {
            val point = locations.currentLocation().getOrNull()
            if (session.user.value?.id == owner && state.value.hasLocationPermission) state.update {
                it.copy(isLocating = false, location = point, locationUnavailable = point == null, cameraRequest = it.cameraRequest + 1)
            }
        }
    }
    // HU05: carga o recarga las zonas de demanda; el servidor marca la actualización.
    fun refreshZones() {
        if (pendingDemoZones != null || state.value.isRefreshingZones) return
        val owner = session.user.value?.id ?: return
        state.update { it.copy(isRefreshingZones = true) }
        zonesJob = viewModelScope.launch {
            try {
                val snapshot = offers.execute(OfferAction.STATE)
                if (session.user.value?.id == owner) state.update { s ->
                    s.updateZones(current = snapshot.demandZones).copy(zonesLoaded = true,
                        zonesUpdatedAt = snapshot.demandZones.maxOfOrNull { it.updatedAt } ?: snapshot.serverTime)
                }
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (_: Exception) { }
            finally { if (session.user.value?.id == owner) state.update { it.copy(isRefreshingZones = false) } }
        }
    }

    fun selectZone(zone: DemandZone) {
        state.update { it.copy(selectedZone = if (it.selectedZone?.id == zone.id) null else zone) }
    }
    fun clearZone() { state.update { it.copy(selectedZone = null) } }
    fun setAvailability(available: Boolean) {
        if (state.value.isUpdatingAvailability) return
        val user = state.value.user ?: return
        RiderPolicy.availabilityError(user, available)?.let { reportError(texts.get(it)); return }
        if (available && !state.value.hasLocationPermission) {
            reportError(texts.get(TextKey.HOME_LOCATION_PERMISSION_REQUIRED)); return
        }
        state.update { it.copy(isUpdatingAvailability = true, errorMessage = null) }
        updateJob = viewModelScope.launch {
            profiles.setAvailability(available).onSuccess { updated ->
                if (session.user.value?.id != user.id) return@onSuccess
                state.update { it.copy(user = updated, isUpdatingAvailability = false) }
                if (available) locate()
            }.onFailure { error ->
                if (session.user.value?.id != user.id) return@onFailure
                state.update { it.copy(isUpdatingAvailability = false,
                    errorMessage = texts.resolveError(error.message, TextKey.TEXT_NO_SE_PUDO_COMPLETAR_LA_OPERACION)) }
            }
        }
    }
}
