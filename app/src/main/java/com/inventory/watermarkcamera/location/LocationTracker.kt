package com.inventory.watermarkcamera.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * 基于 Android 原生 LocationManager 的定位器。
 * 不依赖 Google Play 服务，适配荣耀 MagicOS / 鸿蒙 / 国行 Android 手机。
 */
class LocationTracker(private val context: Context) {
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var activeListener: LocationListener? = null
    private var activeCancellation: CancellationSignal? = null

    fun hasLocationPermission(): Boolean {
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

    @SuppressLint("MissingPermission")
    fun getBestLastKnownLocation(): Location? {
        if (!hasLocationPermission()) return null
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
            val loc = try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.getLastKnownLocation(provider)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
            if (loc != null && isBetterLocation(loc, best)) {
                best = loc
            }
        }
        return best
    }

    @SuppressLint("MissingPermission")
    fun requestSingleRefresh(
        onLocation: (Location) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!hasLocationPermission()) {
            onError("未授予位置权限")
            return
        }

        val enabledProviders = listOfNotNull(
            LocationManager.NETWORK_PROVIDER.takeIf { isProviderEnabledSafe(it) },
            LocationManager.GPS_PROVIDER.takeIf { isProviderEnabledSafe(it) },
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                LocationManager.FUSED_PROVIDER.takeIf { isProviderEnabledSafe(it) }
            } else {
                null
            }
        )

        if (enabledProviders.isEmpty()) {
            onError("手机定位开关未打开，请开启系统位置服务")
            return
        }

        // 先快速回调一次缓存位置，避免室内等待太久
        getBestLastKnownLocation()?.let { cached ->
            onLocation(cached)
        }

        activeCancellation?.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val preferredProvider = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    isProviderEnabledSafe(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
                isProviderEnabledSafe(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> LocationManager.GPS_PROVIDER
            }
            val signal = CancellationSignal()
            activeCancellation = signal
            try {
                locationManager.getCurrentLocation(
                    preferredProvider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (location != null) {
                        onLocation(location)
                    } else if (getBestLastKnownLocation() == null) {
                        onError("暂未获取到信号，可到窗边重试或手动输入地址")
                    }
                }
            } catch (e: Exception) {
                onError("定位请求失败：${e.localizedMessage ?: "未知错误"}")
            }
        } else {
            startUpdates(onLocation)
        }
    }

    @SuppressLint("MissingPermission")
    fun startUpdates(onLocation: (Location) -> Unit) {
        if (!hasLocationPermission()) return
        stopUpdates()

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocation(location)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        activeListener = listener

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in providers) {
            if (isProviderEnabledSafe(provider)) {
                try {
                    locationManager.requestLocationUpdates(
                        provider,
                        15_000L,
                        10f,
                        listener,
                        Looper.getMainLooper()
                    )
                } catch (_: Exception) {
                    // Ignore provider-specific failures
                }
            }
        }
    }

    fun stopUpdates() {
        activeCancellation?.cancel()
        activeCancellation = null
        activeListener?.let { listener ->
            try {
                locationManager.removeUpdates(listener)
            } catch (_: Exception) {
                // Ignore
            }
        }
        activeListener = null
    }

    private fun isProviderEnabledSafe(provider: String): Boolean {
        return try {
            locationManager.isProviderEnabled(provider)
        } catch (_: Exception) {
            false
        }
    }

    private fun isBetterLocation(candidate: Location, currentBest: Location?): Boolean {
        if (currentBest == null) return true
        val timeDelta = candidate.time - currentBest.time
        if (timeDelta > 120_000L) return true
        if (timeDelta < -120_000L) return false
        val accuracyDelta = candidate.accuracy - currentBest.accuracy
        return accuracyDelta < 0 || (timeDelta > 0 && accuracyDelta <= 100f)
    }
}
