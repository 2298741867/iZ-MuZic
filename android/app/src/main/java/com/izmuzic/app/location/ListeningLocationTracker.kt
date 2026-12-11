package com.izmuzic.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

private const val TAG = "ListeningLocation"
private const val FUSED_LAST_TIMEOUT_MS = 1_200L
private const val FUSED_CURRENT_TIMEOUT_MS = 4_500L
private const val FRAMEWORK_CURRENT_TIMEOUT_MS = 3_500L
private const val GEOCODE_TIMEOUT_MS = 2_500L

data class ListeningLocationState(
    val hasPermission: Boolean = false,
    val isLocationEnabled: Boolean = true,
    val isFetching: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val placeLabel: String = "Location off · Tap Locate Me",
    val accuracyMeters: Float? = null,
    val providerName: String? = null,
    val updatedAtMs: Long? = null,
    val errorMessage: String? = null
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null
}

class ListeningLocationTracker(private val context: Context) {

    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    private val locationManager by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    private val _state = MutableStateFlow(
        ListeningLocationState(
            hasPermission = checkLocationPermission(),
            isLocationEnabled = isDeviceLocationEnabled()
        )
    )
    val state: StateFlow<ListeningLocationState> = _state.asStateFlow()

    private var activeCallback: LocationCallback? = null
    private var geocodeJob: Job? = null

    fun checkLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isDeviceLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
    }

    fun onPermissionResult(granted: Boolean) {
        val permitted = granted || checkLocationPermission()
        val enabled = isDeviceLocationEnabled()
        _state.update {
            it.copy(
                hasPermission = permitted,
                isLocationEnabled = enabled,
                errorMessage = if (permitted) null else "Location permission denied"
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun refreshLocation() {
        val permitted = checkLocationPermission()
        val gpsEnabled = isDeviceLocationEnabled()

        if (!permitted) {
            _state.update {
                it.copy(
                    hasPermission = false,
                    isLocationEnabled = gpsEnabled,
                    isFetching = false,
                    placeLabel = "Location permission needed"
                )
            }
            return
        }

        _state.update {
            it.copy(
                hasPermission = true,
                isLocationEnabled = gpsEnabled,
                isFetching = true,
                errorMessage = null
            )
        }

        try {
            // 1. Immediately grab any cached/last-known coordinates so UI never hangs blank
            val cached = getBestCachedLocation()
            if (cached != null) {
                val quickCoords = formatCoordinates(cached.latitude, cached.longitude)
                _state.update { current ->
                    current.copy(
                        latitude = cached.latitude,
                        longitude = cached.longitude,
                        placeLabel = if (current.hasCoordinates) current.placeLabel else quickCoords,
                        accuracyMeters = if (cached.hasAccuracy()) cached.accuracy else null,
                        providerName = cached.provider,
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
            }

            // 2. Race FusedLocation HIGH_ACCURACY and framework LocationManager for a fresh fix
            val fresh = if (gpsEnabled) {
                fetchFreshLocation()
            } else {
                null
            }

            val bestLocation = pickBetterLocation(fresh, cached)
            if (bestLocation == null) {
                val hint = if (!gpsEnabled) {
                    "Device Location Services are turned off. Enable Location in Settings and tap Locate Me."
                } else {
                    "No GPS signal yet. Ensure Location is enabled in emulator/device settings and retry."
                }
                _state.update {
                    it.copy(
                        isLocationEnabled = gpsEnabled,
                        errorMessage = hint,
                        placeLabel = if (it.hasCoordinates) it.placeLabel else "GPS unavailable · Tap Locate Me"
                    )
                }
                return
            }

            // 3. Reverse geocode with a strict timeout so Geocoder can never freeze the spinner
            val fallbackCoords = formatCoordinates(bestLocation.latitude, bestLocation.longitude)
            val resolvedPlace = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                reverseGeocodePlace(bestLocation.latitude, bestLocation.longitude)
            } ?: fallbackCoords

            _state.update {
                it.copy(
                    hasPermission = true,
                    isLocationEnabled = gpsEnabled,
                    latitude = bestLocation.latitude,
                    longitude = bestLocation.longitude,
                    placeLabel = resolvedPlace,
                    accuracyMeters = if (bestLocation.hasAccuracy()) bestLocation.accuracy else null,
                    providerName = bestLocation.provider,
                    updatedAtMs = System.currentTimeMillis(),
                    errorMessage = if (!gpsEnabled && fresh == null) {
                        "Showing last known fix · Enable device Location for live updates"
                    } else {
                        null
                    }
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch listening location", e)
            _state.update {
                it.copy(
                    errorMessage = e.localizedMessage ?: "Location lookup failed"
                )
            }
        } finally {
            // Guarantee spinner/button NEVER stays stuck in isFetching = true
            _state.update { it.copy(isFetching = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun startObservingUpdates(scope: CoroutineScope) {
        if (!checkLocationPermission() || !isDeviceLocationEnabled()) return
        if (activeCallback != null) return

        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 15_000L)
            .setMinUpdateIntervalMillis(8_000L)
            .setMinUpdateDistanceMeters(25f)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val fallbackCoords = formatCoordinates(location.latitude, location.longitude)
                _state.update { current ->
                    current.copy(
                        hasPermission = true,
                        isLocationEnabled = isDeviceLocationEnabled(),
                        isFetching = false,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        placeLabel = if (current.hasCoordinates) current.placeLabel else fallbackCoords,
                        accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                        providerName = location.provider,
                        updatedAtMs = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
                geocodeJob?.cancel()
                geocodeJob = scope.launch {
                    val resolved = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                        reverseGeocodePlace(location.latitude, location.longitude)
                    }
                    if (!resolved.isNullOrBlank()) {
                        _state.update { it.copy(placeLabel = resolved) }
                    }
                }
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            activeCallback = callback
        } catch (e: Exception) {
            Log.w(TAG, "Could not start continuous location updates", e)
        }
    }

    fun stopObservingUpdates() {
        val cb = activeCallback ?: return
        activeCallback = null
        geocodeJob?.cancel()
        geocodeJob = null
        try {
            fusedClient.removeLocationUpdates(cb)
        } catch (e: Exception) {
            Log.w(TAG, "Error removing location updates", e)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getBestCachedLocation(): Location? {
        val fusedLast = withTimeoutOrNull(FUSED_LAST_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }
        val frameworkLast = getFrameworkLastKnownLocation()
        return pickBetterLocation(fusedLast, frameworkLast)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFreshLocation(): Location? = coroutineScope {
        val fusedDeferred = async {
            withTimeoutOrNull(FUSED_CURRENT_TIMEOUT_MS) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cts = CancellationTokenSource()
                    cont.invokeOnCancellation { cts.cancel() }
                    fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
        }
        val frameworkDeferred = async {
            withTimeoutOrNull(FRAMEWORK_CURRENT_TIMEOUT_MS) {
                fetchFrameworkCurrentLocation()
            }
        }

        val fusedLoc = fusedDeferred.await()
        if (fusedLoc != null) {
            frameworkDeferred.cancel()
            return@coroutineScope fusedLoc
        }
        frameworkDeferred.await()
    }

    @SuppressLint("MissingPermission")
    private fun getFrameworkLastKnownLocation(): Location? {
        val lm = locationManager ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            best = pickBetterLocation(best, loc)
        }
        return best
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFrameworkCurrentLocation(): Location? {
        val lm = locationManager ?: return null
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
                LocationManager.FUSED_PROVIDER
            else -> return null
        }

        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    lm,
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Framework LocationManagerCompat.getCurrentLocation failed", e)
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private fun pickBetterLocation(first: Location?, second: Location?): Location? {
        if (first == null) return second
        if (second == null) return first
        val timeDelta = first.time - second.time
        if (timeDelta > 60_000L) return first
        if (timeDelta < -60_000L) return second
        return if (first.accuracy <= second.accuracy) first else second
    }

    private fun formatCoordinates(lat: Double, lng: Double): String {
        return String.format(Locale.US, "%.4f, %.4f", lat, lng)
    }

    private suspend fun reverseGeocodePlace(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { addresses ->
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
            }
            address?.let { addr ->
                val locality = addr.locality ?: addr.subAdminArea ?: addr.subLocality
                val admin = addr.adminArea ?: addr.countryCode
                listOfNotNull(locality, admin).distinct().joinToString(", ").takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Reverse geocoding unavailable", e)
            null
        }
    }
}
