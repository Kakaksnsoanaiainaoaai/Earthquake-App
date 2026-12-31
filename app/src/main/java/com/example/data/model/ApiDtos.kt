package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// ----- BMKG TEWS Official Open Data JSON DTOs -----

@JsonClass(generateAdapter = true)
data class BmkgAutoGempaResponse(
    @Json(name = "Infogempa") val infoGempa: BmkgSingleInfo? = null
)

@JsonClass(generateAdapter = true)
data class BmkgSingleInfo(
    @Json(name = "gempa") val gempa: BmkgGempaDto? = null
)

@JsonClass(generateAdapter = true)
data class BmkgListResponse(
    @Json(name = "Infogempa") val infoGempa: BmkgListInfo? = null
)

@JsonClass(generateAdapter = true)
data class BmkgListInfo(
    @Json(name = "gempa") val gempa: List<BmkgGempaDto>? = null
)

@JsonClass(generateAdapter = true)
data class BmkgGempaDto(
    @Json(name = "Tanggal") val tanggal: String? = null,
    @Json(name = "Jam") val jam: String? = null,
    @Json(name = "DateTime") val dateTime: String? = null,
    @Json(name = "Coordinates") val coordinates: String? = null,
    @Json(name = "Lintang") val lintang: String? = null,
    @Json(name = "Bujur") val bujur: String? = null,
    @Json(name = "Magnitude") val magnitude: String? = null,
    @Json(name = "Kedalaman") val kedalaman: String? = null,
    @Json(name = "Wilayah") val wilayah: String? = null,
    @Json(name = "Potensi") val potensi: String? = null,
    @Json(name = "Dirasakan") val dirasakan: String? = null,
    @Json(name = "Shakemap") val shakemap: String? = null
)

// ----- USGS FDSNWS Official GeoJSON DTOs -----

@JsonClass(generateAdapter = true)
data class UsgsGeoJsonResponse(
    @Json(name = "type") val type: String? = null,
    @Json(name = "features") val features: List<UsgsFeatureDto>? = null
)

@JsonClass(generateAdapter = true)
data class UsgsFeatureDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "properties") val properties: UsgsPropertiesDto? = null,
    @Json(name = "geometry") val geometry: UsgsGeometryDto? = null
)

@JsonClass(generateAdapter = true)
data class UsgsPropertiesDto(
    @Json(name = "mag") val mag: Double? = null,
    @Json(name = "place") val place: String? = null,
    @Json(name = "time") val time: Long? = null,
    @Json(name = "updated") val updated: Long? = null,
    @Json(name = "tsunami") val tsunami: Int? = null,
    @Json(name = "mmi") val mmi: Double? = null,
    @Json(name = "felt") val felt: Int? = null,
    @Json(name = "alert") val alert: String? = null,
    @Json(name = "url") val url: String? = null
)

@JsonClass(generateAdapter = true)
data class UsgsGeometryDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "coordinates") val coordinates: List<Double>? = null
)
