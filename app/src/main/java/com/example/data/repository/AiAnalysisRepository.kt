package com.example.data.repository

import android.util.Log
import com.example.data.model.EarthquakeRecord
import com.example.data.model.GroundedSummary
import com.example.data.model.GroundingSource
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.util.Locale

private const val AI_TAG = "AiAnalysisRepo"

/**
 * Firebase AI Logic repository implementing the two explicitly requested AI capabilities:
 * 1. Deep Seismic Hazard & Preparedness Reasoning using gemini-4-carbon with ThinkingLevel.HIGH
 *    (no maxOutputTokens set, per explicit user feature request).
 * 2. Live Google Search Grounding using gemini-helium with Tool.googleSearch()
 *    for verified official news, BNPB/BPBD advisories, and impact updates.
 */
class AiAnalysisRepository {

    // High-thinking model (gemini-4-carbon, ThinkingLevel.HIGH, NO maxOutputTokens)
    private val deepThinkingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = content {
                text(
                    "Anda adalah analis seismologi dan mitigasi bencana untuk aplikasi Quake Alert Indonesia. " +
                        "Berikan analisis teknis yang akurat, tenang, terstruktur, dan mudah dibaca dalam Bahasa Indonesia. " +
                        "ATURAN KETAT: Jangan pernah mengklaim dapat memprediksi gempa masa depan. " +
                        "Selalu tegaskan bahwa data resmi BMKG dan peringatan tsunami pemerintah adalah rujukan utama. " +
                        "Jangan pernah membuat kesimpulan potensi tsunami sendiri jika status resmi belum tersedia."
                )
            }
        )
    }

    // Google Search Grounding model (gemini-helium with googleSearch tool)
    private val groundedSearchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-helium",
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content {
                text(
                    "Anda membantu pengguna Quake Alert Indonesia mencari pembaruan resmi terkini dari BMKG, BNPB, BPBD, dan media terpercaya melalui Google Search. " +
                        "Ringkas fakta terverifikasi secara singkat, jelas, dan obyektif dalam Bahasa Indonesia. " +
                        "Jangan pernah memprediksi gempa atau mengarang angka/dampak yang tidak muncul di sumber."
                )
            }
        )
    }

    fun streamDeepSeismicAnalysis(
        record: EarthquakeRecord,
        distanceKm: Double?,
        userCityLabel: String?
    ): Flow<String> = flow {
        val distText = distanceKm?.let {
            String.format(Locale.US, "%.0f km dari %s", it, userCityLabel ?: "lokasi pengguna")
        } ?: "Tidak tersedia (akses lokasi dinonaktifkan)"

        val prompt = buildString {
            appendLine("Lakukan analisis risiko seismik mendalam dan panduan keselamatan untuk kejadian gempa TERDETEKSI berikut:")
            appendLine("- Magnitudo: M${String.format(Locale.US, "%.1f", record.magnitude)}")
            appendLine("- Lokasi episentrum: ${record.locationName}")
            appendLine("- Koordinat: ${String.format(Locale.US, "%.3f, %.3f", record.latitude, record.longitude)}")
            appendLine("- Kedalaman: ${String.format(Locale.US, "%.0f km", record.depthKm)}")
            appendLine("- Jarak ke pengguna: $distText")
            appendLine("- Di wilayah Indonesia: ${if (record.inIndonesia) "Ya" else "Di luar batas utama"}")
            appendLine("- Sumber resmi: ${record.sources.joinToString(" + ")}")
            appendLine("- Status tsunami resmi: ${record.tsunamiMessage ?: record.tsunamiStatus}")
            record.feltReport?.let { appendLine("- Laporan dirasakan: $it") }
            appendLine()
            appendLine("Susun jawaban dalam 4 bagian singkat:")
            appendLine("1. Konteks Tektonik & Karakteristik Gempa (kedalaman dangkal/menengah/dalam & zona sesar/subduksi Indonesia yang relevan)")
            appendLine("2. Estimasi Dampak Relatif terhadap Jarak Pengguna (bedakan dampak episentrum vs lokasi pengguna)")
            appendLine("3. Evaluasi Status Resmi & Kewaspadaan Gempa Susulan (tanpa memprediksi waktu/magnitudo)")
            appendLine("4. Langkah Keselamatan Praktis Saat Ini (poin aksi singkat dan tegas)")
        }

        val accumulated = StringBuilder()
        deepThinkingModel.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                emit(accumulated.toString())
            }
        }
    }

    suspend fun searchVerifiedUpdates(
        record: EarthquakeRecord?
    ): GroundedSummary {
        val prompt = if (record != null) {
            "Cari informasi resmi dan berita terbaru terkait gempa M${String.format(Locale.US, "%.1f", record.magnitude)} " +
                "di ${record.locationName} (BMKG, BNPB, BPBD, laporan dampak, dan pembaruan status tsunami jika ada). " +
                "Sajikan ringkasan terverifikasi yang singkat dalam Bahasa Indonesia."
        } else {
            "Cari ringkasan berita dan informasi resmi BMKG terbaru tentang aktivitas gempa bumi signifikan di Indonesia minggu ini " +
                "serta status peringatan tsunami terkini jika ada."
        }

        return try {
            withTimeout(45_000L) {
                val response = groundedSearchModel.generateContent(prompt)
                val text = response.text?.takeIf { it.isNotBlank() }
                    ?: "Tidak ditemukan ringkasan terbaru dari sumber pencarian."
                val metadata = response.candidates.firstOrNull()?.groundingMetadata
                val queries = metadata?.webSearchQueries.orEmpty()
                val sources = metadata?.groundingChunks.orEmpty()
                    .mapNotNull { chunk ->
                        val web = chunk.web ?: return@mapNotNull null
                        val uri = web.uri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val title = web.title?.takeIf { it.isNotBlank() } ?: uri
                        GroundingSource(title = title, url = uri)
                    }
                    .distinctBy { it.url }

                GroundedSummary(
                    text = text,
                    queries = queries,
                    sources = sources
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "Grounded search timed out", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Grounded search failed", e)
            throw e
        }
    }
}
