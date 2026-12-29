package com.inventory.watermarkcamera.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

data class ReverseGeocodeResult(
    val address: String,
    val poiName: String = "",
    val source: String = "",
    val errorHint: String? = null
)

class AmapRegeoClient(private val context: Context) {

    suspend fun reverseGeocode(
        gcjLat: Double,
        gcjLng: Double,
        wgsLat: Double,
        wgsLng: Double,
        amapWebKey: String
    ): ReverseGeocodeResult = withContext(Dispatchers.IO) {
        val trimmedKey = amapWebKey.trim()
        var amapError: String? = null

        if (trimmedKey.isNotEmpty()) {
            val amapResult = queryAmap(gcjLat, gcjLng, trimmedKey)
            if (amapResult.address.isNotBlank()) {
                return@withContext amapResult
            }
            amapError = amapResult.errorHint
        }

        // 未配置高德 Key 或高德请求失败时，尝试系统 Geocoder 兜底
        val systemAddress = querySystemGeocoder(wgsLat, wgsLng)
        if (!systemAddress.isNullOrBlank()) {
            return@withContext ReverseGeocodeResult(
                address = systemAddress,
                source = "系统定位服务",
                errorHint = amapError
            )
        }

        val fallbackHint = when {
            amapError != null -> amapError
            trimmedKey.isEmpty() -> "未配置高德 Web服务 Key，可在设置中填入以获取精准中文地址"
            else -> "地址解析失败，请检查网络或手动编辑地址"
        }

        ReverseGeocodeResult(
            address = "",
            source = "",
            errorHint = fallbackHint
        )
    }

    private fun queryAmap(gcjLat: Double, gcjLng: Double, key: String): ReverseGeocodeResult {
        var connection: HttpURLConnection? = null
        return try {
            val locationParam = String.format(Locale.US, "%.6f,%.6f", gcjLng, gcjLat)
            val encodedKey = URLEncoder.encode(key, "UTF-8")
            val urlStr =
                "https://restapi.amap.com/v3/geocode/regeo?key=$encodedKey&location=$locationParam&extensions=all&radius=200&roadlevel=0"
            connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/json")
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299 || body.isBlank()) {
                return ReverseGeocodeResult("", errorHint = "高德接口网络异常 (HTTP $code)")
            }

            val root = JSONObject(body)
            val status = root.optString("status")
            if (status != "1") {
                val infoCode = root.optString("infocode")
                val info = root.optString("info")
                val friendly = when (infoCode) {
                    "10001" -> "高德 Key 无效，请检查是否复制完整"
                    "10009" -> "高德 Key 类型不对，请在高德控制台选择「Web服务」类型"
                    "10003" -> "高德当日免费额度已用完"
                    else -> "高德解析失败: $info ($infoCode)"
                }
                return ReverseGeocodeResult("", errorHint = friendly)
            }

            val regeocode = root.optJSONObject("regeocode")
                ?: return ReverseGeocodeResult("", errorHint = "高德未返回地址数据")

            val formattedAddress = regeocode.optString("formatted_address").trim()
            var bestPoi = ""
            val pois = regeocode.optJSONArray("pois")
            if (pois != null && pois.length() > 0) {
                val firstPoi = pois.optJSONObject(0)
                val poiName = firstPoi?.optString("name")?.trim().orEmpty()
                val distance = firstPoi?.optString("distance")?.toDoubleOrNull() ?: 999.0
                if (poiName.isNotEmpty() && distance <= 150.0) {
                    bestPoi = poiName
                }
            }

            val finalAddress = when {
                formattedAddress.isNotEmpty() && bestPoi.isNotEmpty() &&
                    !formattedAddress.contains(bestPoi) -> "$formattedAddress（$bestPoi）"
                formattedAddress.isNotEmpty() -> formattedAddress
                bestPoi.isNotEmpty() -> bestPoi
                else -> ""
            }

            ReverseGeocodeResult(
                address = finalAddress,
                poiName = bestPoi,
                source = "高德地图"
            )
        } catch (e: Exception) {
            ReverseGeocodeResult(
                address = "",
                errorHint = "高德请求超时或无网络：${e.localizedMessage ?: "连接失败"}"
            )
        } finally {
            connection?.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun querySystemGeocoder(lat: Double, lng: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.CHINA)
        return try {
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(results: MutableList<Address>) {
                            if (cont.isActive) cont.resume(results)
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    })
                }
            } else {
                geocoder.getFromLocation(lat, lng, 1).orEmpty()
            }
            val first = addresses.firstOrNull() ?: return null
            val line = first.getAddressLine(0)?.trim()
            if (!line.isNullOrEmpty()) {
                line
            } else {
                listOfNotNull(
                    first.adminArea,
                    first.locality,
                    first.subLocality,
                    first.thoroughfare,
                    first.featureName
                ).distinct().joinToString("")
            }
        } catch (_: Exception) {
            null
        }
    }
}
