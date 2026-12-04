package com.example.liftfuel.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Where product data for a barcode comes from (Open Food Facts in the app, a fake in tests). */
interface ProductSource {
    /**
     * The raw JSON for [barcode], or null when the database has no such product.
     * Throws [IOException] when there is no connection or the server can't answer.
     */
    suspend fun fetchProduct(barcode: String): String?
}

/**
 * Open Food Facts API v2 (free, no key). Their rules: identify the app with a User-Agent
 * ("AppName/Version (contact)"), ask only for the fields you need, at most 100 product
 * requests a minute — one per scan here, and found products are cached in the foods table.
 * Data licence: ODbL, so the app shows "Data: Open Food Facts".
 */
class OpenFoodFactsClient(
    private val userAgent: String,
    private val baseUrl: String = "https://world.openfoodfacts.org",
) : ProductSource {

    override suspend fun fetchProduct(barcode: String): String? = withContext(Dispatchers.IO) {
        val connection = URI("$baseUrl/api/v2/product/$barcode.json?fields=$FIELDS").toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "application/json")
            when (val code = connection.responseCode) {
                in 200..299 -> connection.inputStream.bufferedReader().use { it.readText() }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("Open Food Facts answered HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8_000
        const val FIELDS = "code,product_name,product_name_en,product_name_uk,generic_name,brands,nutriments," +
            "serving_quantity,serving_quantity_unit,serving_size,categories_tags"
    }
}
