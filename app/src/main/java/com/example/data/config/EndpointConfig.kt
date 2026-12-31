package com.example.data.config

/**
 * Centralized configuration for official seismic data sources and configurable
 * risk-level thresholds. Updating endpoints here requires no changes across the UI.
 */
object EndpointConfig {
    // Official BMKG Open Data endpoints (TEWS JSON feeds — no scraping)
    const val BMKG_BASE_URL = "https://data.bmkg.go.id/"
    const val BMKG_AUTOGEMPA_PATH = "DataMKG/TEWS/autogempa.json"
    const val BMKG_TERKINI_PATH = "DataMKG/TEWS/gempaterkini.json"
    const val BMKG_DIRASAKAN_PATH = "DataMKG/TEWS/gempadirasakan.json"
    const val BMKG_SHAKEMAP_BASE = "https://data.bmkg.go.id/DataMKG/TEWS/"

    // Official USGS Earthquake Hazards Program FDSNWS GeoJSON endpoint
    const val USGS_BASE_URL = "https://earthquake.usgs.gov/"
    const val USGS_QUERY_PATH = "fdsnws/event/1/query"

    // Indonesia & surrounding tectonic bounding box for USGS fallback query
    const val ID_MIN_LAT = -14.5
    const val ID_MAX_LAT = 9.5
    const val ID_MIN_LON = 91.0
    const val ID_MAX_LON = 144.5

    // Strict Indonesia sovereign/archipelago region check for risk scoring
    fun isInsideIndonesiaRegion(lat: Double, lon: Double): Boolean {
        return lat in -11.5..6.8 && lon in 94.5..141.5
    }

    // Configurable network/retry guardrails
    const val NETWORK_TIMEOUT_SECONDS = 15L
    const val MAX_RETRY_ATTEMPTS = 2
    const val INITIAL_BACKOFF_MS = 1_200L

    // Configurable duplicate detection tolerances (cross-source BMKG <-> USGS)
    const val DUP_TIME_WINDOW_MS = 120_000L       // 2 minutes
    const val DUP_DISTANCE_KM = 110.0             // 110 km
    const val DUP_MAG_TOLERANCE = 0.5
    const val DUP_DEPTH_TOLERANCE_KM = 50.0

    // Configurable risk level thresholds (multi-factor: magnitude, depth, distance, tsunami, felt, region)
    object RiskThresholds {
        const val SHALLOW_DEPTH_KM = 70.0
        const val INTERMEDIATE_DEPTH_KM = 300.0

        const val LEVEL_3_MAG_MAJOR = 7.0
        const val LEVEL_3_MAG_NEAR = 6.2
        const val LEVEL_3_DIST_KM = 250.0
        const val LEVEL_3_EXTREME_CLOSE_KM = 100.0
        const val LEVEL_3_EXTREME_CLOSE_MAG = 5.5

        const val LEVEL_2_MAG_SIGNIFICANT = 6.0
        const val LEVEL_2_MAG_NEAR = 5.0
        const val LEVEL_2_DIST_KM = 350.0

        const val LEVEL_1_MAG = 4.5
        const val LEVEL_1_DIST_KM = 550.0
    }

    // Default polling interval for active foreground monitoring (seconds)
    const val DEFAULT_POLLING_INTERVAL_SEC = 60
    const val MIN_POLLING_INTERVAL_SEC = 30
    const val MAX_POLLING_INTERVAL_SEC = 300
}
