package com.example.myapplication

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.HandlerThread
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await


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
    private val backgroundLooper by lazy { HandlerThread("LocationThread").apply { start() }.looper }

    fun startLocationUpdates() {
        stopLocationUpdates()
        if (!hasLocationPermission()) {
            _uiState.value = LocationUiState.PermissionRequired
            return
        }
        viewModelScope.launch {
            try {
                val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000).build()
                val settingsRequest = LocationSettingsRequest.Builder()
                    .addLocationRequest(locationRequest)
                    .build()

                settingsClient.checkLocationSettings(settingsRequest).await()

                val currentRequest = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setMaxUpdateAgeMillis(0)
                    .setDurationMillis(30000)
                    .build()

                val currentLocation = fusedLocationClient.getCurrentLocation(currentRequest, null).await()
                if (currentLocation != null) {
                    _location.value = currentLocation
                    _uiState.value = LocationUiState.LocationReceived(currentLocation)
                }
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                    .setMinUpdateIntervalMillis(2000)
                    .setMaxUpdateDelayMillis(10000)
                    .build()

                locationCallback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        Log.d("LocationVM", "Новая локация: ${result.lastLocation}")
                        _location.value = result.lastLocation
                        _uiState.value = LocationUiState.LocationReceived(result.lastLocation!!)
                    }

                    override fun onLocationAvailability(availability: LocationAvailability) {
                        if (!availability.isLocationAvailable) {
                          //
                        }
                    }
                }

                fusedLocationClient.requestLocationUpdates(
                    request,
                    locationCallback!!,
                    backgroundLooper
                )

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
