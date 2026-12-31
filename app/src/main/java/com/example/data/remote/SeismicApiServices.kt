package com.example.data.remote

import com.example.data.config.EndpointConfig
import com.example.data.model.BmkgAutoGempaResponse
import com.example.data.model.BmkgListResponse
import com.example.data.model.UsgsGeoJsonResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface BmkgApiService {
    @GET(EndpointConfig.BMKG_AUTOGEMPA_PATH)
    suspend fun getAutoGempa(): BmkgAutoGempaResponse

    @GET(EndpointConfig.BMKG_TERKINI_PATH)
    suspend fun getGempaTerkini(): BmkgListResponse

    @GET(EndpointConfig.BMKG_DIRASAKAN_PATH)
    suspend fun getGempaDirasakan(): BmkgListResponse
}

interface UsgsApiService {
    @GET(EndpointConfig.USGS_QUERY_PATH)
    suspend fun queryIndonesiaEvents(
        @Query("format") format: String = "geojson",
        @Query("starttime") startTimeIso: String,
        @Query("minmagnitude") minMagnitude: Double = 4.0,
        @Query("minlatitude") minLat: Double = EndpointConfig.ID_MIN_LAT,
        @Query("maxlatitude") maxLat: Double = EndpointConfig.ID_MAX_LAT,
        @Query("minlongitude") minLon: Double = EndpointConfig.ID_MIN_LON,
        @Query("maxlongitude") maxLon: Double = EndpointConfig.ID_MAX_LON,
        @Query("orderby") orderBy: String = "time",
        @Query("limit") limit: Int = 50
    ): UsgsGeoJsonResponse
}

object SeismicNetworkClient {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(EndpointConfig.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(EndpointConfig.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(EndpointConfig.NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .header("User-Agent", "QuakeAlertIndonesia-Android/1.0")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    val bmkgService: BmkgApiService by lazy {
        Retrofit.Builder()
            .baseUrl(EndpointConfig.BMKG_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(BmkgApiService::class.java)
    }

    val usgsService: UsgsApiService by lazy {
        Retrofit.Builder()
            .baseUrl(EndpointConfig.USGS_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(UsgsApiService::class.java)
    }
}
