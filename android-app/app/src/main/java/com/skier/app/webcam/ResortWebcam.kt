package com.skier.app.webcam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class ResortWebcam(
    val id: String,
    val name: String,
    val sector: String,
    val elevationM: Int,
    val lat: Double,
    val lon: Double,
    val imageUrl: String,
    val webPageUrl: String
)

/**
 * Verified live official Val Thorens & Orelle alpine webcams (Skaping & Trinum HD feeds).
 */
object ValThorensWebcams {

    val all: List<ResortWebcam> = listOf(
        ResortWebcam(
            id = "cime-caron",
            name = "Cime Caron",
            sector = "Caron Summit",
            elevationM = 3200,
            lat = 45.26387,
            lon = 6.56029,
            imageUrl = "https://api.skaping.com/QzlPb-9TgDQ-UcTxH-xv8KW/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-cime-caron/"
        ),
        ResortWebcam(
            id = "pointe-du-bouchet",
            name = "Pointe du Bouchet",
            sector = "Orelle Summit",
            elevationM = 3230,
            lat = 45.25559,
            lon = 6.59993,
            imageUrl = "https://www.trinum.com/ibox/FTPCam/mega_val_thorens_tyrolienne.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-pointe-du-bouchet/"
        ),
        ResortWebcam(
            id = "funitel-thorens",
            name = "Funitel Thorens",
            sector = "Thorens Sector",
            elevationM = 3000,
            lat = 45.26592,
            lon = 6.59528,
            imageUrl = "https://api.skaping.com/Iz0R-K010-VJyC-XPp2-5OrM/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-funitel-thorens/"
        ),
        ResortWebcam(
            id = "3-vallees",
            name = "3 Vallées Summit",
            sector = "Col de la Chambre",
            elevationM = 2823,
            lat = 45.31230,
            lon = 6.58695,
            imageUrl = "https://api.skaping.com/4sJn-4879-A5wg-RWfm-8RKG/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-3-vallees/"
        ),
        ResortWebcam(
            id = "lac-blanc",
            name = "Lac Blanc / Péclet",
            sector = "Péclet Sector",
            elevationM = 2749,
            lat = 45.29662,
            lon = 6.60655,
            imageUrl = "https://api.skaping.com/hHWSy-HBjoG-tdsPH-6rEFl/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-lac-blanc/"
        ),
        ResortWebcam(
            id = "boismint",
            name = "Boismint",
            sector = "Boismint Sector",
            elevationM = 2733,
            lat = 45.28131,
            lon = 6.55130,
            imageUrl = "https://api.skaping.com/I1rwn-sAA3s-Qcsnp-IwOmx/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-boismint/"
        ),
        ResortWebcam(
            id = "plan-bouchet",
            name = "Plan Bouchet",
            sector = "Orelle",
            elevationM = 2364,
            lat = 45.24622,
            lon = 6.56959,
            imageUrl = "https://www.trinum.com/ibox/FTPCam/mega_orelle_sommet-tc-orelle.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-plan-bouchet/"
        ),
        ResortWebcam(
            id = "tyrolienne-la-bee",
            name = "La Bee Zipline",
            sector = "Moutière Sector",
            elevationM = 2450,
            lat = 45.28820,
            lon = 6.59450,
            imageUrl = "https://api.skaping.com/3hF6T-pqbOx-AFvLe-dpMgD/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-tyrolienne-la-bee/"
        ),
        ResortWebcam(
            id = "rond-point-des-pistes",
            name = "Rond-Point des Pistes",
            sector = "Val Thorens Village",
            elevationM = 2320,
            lat = 45.29950,
            lon = 6.58180,
            imageUrl = "https://api.skaping.com/tHCTk-f4ZXm-e4NYt-ZfRkr/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-rond-point-des-pistes/"
        ),
        ResortWebcam(
            id = "restaurant-la-maison",
            name = "La Maison Snowfront",
            sector = "Val Thorens Village",
            elevationM = 2300,
            lat = 45.29792,
            lon = 6.58132,
            imageUrl = "https://api.skaping.com/0qmB-W208-FhUp-eDJW-695z/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-restaurant-la-maison/"
        ),
        ResortWebcam(
            id = "snowcam-val-thorens",
            name = "Snowcam Val Thorens",
            sector = "Val Thorens Village",
            elevationM = 2300,
            lat = 45.29640,
            lon = 6.57820,
            imageUrl = "https://api.skaping.com/BD4ji-ApOta-vCFvB-c0MRE/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/snowcam-val-thorens/"
        ),
        ResortWebcam(
            id = "prosneige",
            name = "Prosneige Ski School",
            sector = "Val Thorens Village",
            elevationM = 2300,
            lat = 45.29720,
            lon = 6.58380,
            imageUrl = "https://api.skaping.com/EdhD-J696-lZPd-i0xE-CqXk/media/latest/large.jpg",
            webPageUrl = "https://www.valthorens.com/en/webcam/webcam-ecole-de-ski-prosneige/"
        )
    )

    fun findById(id: String): ResortWebcam? = all.firstOrNull { it.id == id }

    suspend fun fetchLiveBitmap(webcam: ResortWebcam): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val sep = if (webcam.imageUrl.contains("?")) "&" else "?"
            val bustUrl = "${webcam.imageUrl}${sep}t=${System.currentTimeMillis()}"
            val conn = (URL(bustUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SkiER-Android/1.0")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    error("HTTP ${conn.responseCode}")
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                // Decode bounded size to keep memory crisp & fast on all devices
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > 1600) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?: error("Could not decode webcam image")
            } finally {
                conn.disconnect()
            }
        }
    }
}
