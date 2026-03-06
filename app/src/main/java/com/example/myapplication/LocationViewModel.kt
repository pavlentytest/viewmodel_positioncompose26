package com.example.myapplication

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext


class LocationViewModel(
    private val context: Context
) : ViewModel() {

    private val fusedLocationClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    private val settingsClient: SettingsClient by lazy {
        LocationServices.getSettingsClient(context)
    }

    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    private val _uiState = MutableStateFlow<LocationUiState>(LocationUiState.Idle)
    val uiState: StateFlow<LocationUiState> = _uiState.asStateFlow()

    private var locationCallback: LocationCallback? = null

    fun startLocationUpdates() {
        // Останавливаем предыдущие обновления
        stopLocationUpdates()

        if (!hasLocationPermission()) {
            _uiState.value = LocationUiState.PermissionRequired
            return
        }

        viewModelScope.launch {
            try {
                // Проверка настроек локации
                val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000).build()
                val settingsRequest = LocationSettingsRequest.Builder()
                    .addLocationRequest(locationRequest)
                    .build()

                settingsClient.checkLocationSettings(settingsRequest).await()

                // Запускаем обновления через корутину
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                    .setMinUpdateIntervalMillis(2000)
                    .setMaxUpdateDelayMillis(10000)
                    .build()

                // Создаём callback один раз
                locationCallback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        val newLocation = result.lastLocation ?: return
                        Log.d("LocationVM", "Новая локация: $newLocation")
                        _location.value = newLocation
                        _uiState.value = LocationUiState.LocationReceived(newLocation)
                    }

                    override fun onLocationAvailability(availability: LocationAvailability) {
                        if (!availability.isLocationAvailable) {
                            //
                        }
                    }
                }

                withContext(Dispatchers.IO) {
                    fusedLocationClient.requestLocationUpdates(
                        request,
                        locationCallback!!,
                        Looper.getMainLooper()
                    ).await()
                }

                _uiState.value = LocationUiState.Updating

            } catch (e: Exception) {
                _uiState.value = LocationUiState.Error(e.message ?: "Ошибка")
            }
        }
    }

    fun stopLocationUpdates() {
        locationCallback?.let {
            fusedLocationClient.removeLocationUpdates(it)
        }
        locationCallback = null
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCleared() {
        stopLocationUpdates()
        super.onCleared()
    }

    sealed class LocationUiState {
        data object Idle : LocationUiState()
        data object PermissionRequired : LocationUiState()
        data object Updating : LocationUiState()
        data class LocationReceived(val location: Location) : LocationUiState()
        data class ResolvableSettingsError(val exception: ResolvableApiException) : LocationUiState()
        data class Error(val message: String) : LocationUiState()
    }
}
