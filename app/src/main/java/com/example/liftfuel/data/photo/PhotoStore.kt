package com.example.liftfuel.data.photo

/** Meal photos in the app's private storage (an Android implementation in the app, a fake in tests). */
interface PhotoStore {
    /**
     * Copies a picked or taken image (content:// or file:// URI) into app storage as a JPEG of
     * at most 1024 px. Returns the saved file path, or null if the image can't be read.
     */
    suspend fun importImage(uri: String): String?

    suspend fun read(path: String): ByteArray?

    suspend fun delete(path: String)
}
