package com.photobooth.photobooth.data.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UploadedDriveFile(
    val fileId: String,
    val webLink: String
)

sealed interface DriveApiResult<out T> {
    data class Success<T>(val value: T) : DriveApiResult<T>
    data object Unauthorized : DriveApiResult<Nothing>
    data class RetryableError(val code: Int, val message: String) : DriveApiResult<Nothing>
    data class PermanentError(val code: Int, val message: String) : DriveApiResult<Nothing>
}

/**
 * Minimal Google Drive REST API v3 client built on OkHttp:
 * locates or creates the destination folder, uploads JPEG/GIF multipart files,
 * and configures public read-only link sharing for guest QR downloads.
 */
class GoogleDriveClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    suspend fun findOrCreateFolder(
        accessToken: String,
        folderName: String
    ): DriveApiResult<String> = withContext(Dispatchers.IO) {
        val escapedName = folderName.replace("\\", "\\\\").replace("'", "\\'")
        val query =
            "name='$escapedName' and 'root' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false"

        val searchUrl = "$baseUrl/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("spaces", "drive")
            .build()

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        when (val searchRes = executeJson(searchReq)) {
            is DriveApiResult.Success -> {
                val files = searchRes.value.optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val existingId = files.getJSONObject(0).getString("id")
                    return@withContext DriveApiResult.Success(existingId)
                }
            }
            is DriveApiResult.Unauthorized -> return@withContext DriveApiResult.Unauthorized
            is DriveApiResult.RetryableError -> return@withContext searchRes
            is DriveApiResult.PermanentError -> return@withContext searchRes
        }

        // Folder not found: create it in root Drive.
        val payload = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()

        val createReq = Request.Builder()
            .url("$baseUrl/drive/v3/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        when (val createRes = executeJson(createReq)) {
            is DriveApiResult.Success -> {
                DriveApiResult.Success(createRes.value.getString("id"))
            }
            is DriveApiResult.Unauthorized -> DriveApiResult.Unauthorized
            is DriveApiResult.RetryableError -> createRes
            is DriveApiResult.PermanentError -> createRes
        }
    }

    suspend fun ensurePublicFolderLink(
        accessToken: String,
        folderId: String
    ): String = withContext(Dispatchers.IO) {
        setAnyoneReaderPermission(accessToken, folderId)
        "https://drive.google.com/drive/folders/$folderId?usp=sharing"
    }

    /**
     * Finds an existing public subfolder or creates one inside [parentFolderId] for bundling
     * a guest's Template + GIF + MP4 + RAW photos under one QR link, preventing duplicates on retry.
     */
    suspend fun findOrCreatePublicSessionFolder(
        accessToken: String,
        parentFolderId: String,
        folderName: String
    ): DriveApiResult<UploadedDriveFile> = withContext(Dispatchers.IO) {
        val escapedName = folderName.replace("\\", "\\\\").replace("'", "\\'")
        val escapedParent = parentFolderId.replace("\\", "\\\\").replace("'", "\\'")
        val query =
            "name='$escapedName' and '$escapedParent' in parents and mimeType='application/vnd.google-apps.folder' and trashed=false"

        val searchUrl = "$baseUrl/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,webViewLink)")
            .addQueryParameter("spaces", "drive")
            .build()

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        when (val searchRes = executeJson(searchReq)) {
            is DriveApiResult.Success -> {
                val files = searchRes.value.optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val existing = files.getJSONObject(0)
                    val existingId = existing.getString("id")
                    val fallbackLink = "https://drive.google.com/drive/folders/$existingId?usp=sharing"
                    val webLink = existing.optString("webViewLink").takeIf { it.isNotBlank() } ?: fallbackLink
                    setAnyoneReaderPermission(accessToken, existingId)
                    return@withContext DriveApiResult.Success(
                        UploadedDriveFile(fileId = existingId, webLink = webLink)
                    )
                }
            }
            is DriveApiResult.Unauthorized -> return@withContext DriveApiResult.Unauthorized
            is DriveApiResult.RetryableError -> return@withContext searchRes
            is DriveApiResult.PermanentError -> return@withContext searchRes
        }

        createPublicSessionFolder(accessToken, parentFolderId, folderName)
    }

    /**
     * Creates a public shareable subfolder inside [parentFolderId] for bundling
     * a guest's Template + GIF + RAW photos under one QR link.
     */
    suspend fun createPublicSessionFolder(
        accessToken: String,
        parentFolderId: String,
        folderName: String
    ): DriveApiResult<UploadedDriveFile> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
            put("parents", JSONArray().put(parentFolderId))
        }.toString()

        val createReq = Request.Builder()
            .url("$baseUrl/drive/v3/files?fields=id,webViewLink")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val createdJson = when (val createRes = executeJson(createReq)) {
            is DriveApiResult.Success -> createRes.value
            is DriveApiResult.Unauthorized -> return@withContext DriveApiResult.Unauthorized
            is DriveApiResult.RetryableError -> return@withContext createRes
            is DriveApiResult.PermanentError -> return@withContext createRes
        }

        val folderId = createdJson.getString("id")
        val fallbackLink = "https://drive.google.com/drive/folders/$folderId?usp=sharing"
        val webLink = createdJson.optString("webViewLink").takeIf { it.isNotBlank() } ?: fallbackLink
        setAnyoneReaderPermission(accessToken, folderId)

        DriveApiResult.Success(UploadedDriveFile(fileId = folderId, webLink = webLink))
    }

    suspend fun uploadFile(
        accessToken: String,
        folderId: String,
        file: File,
        mimeType: String
    ): DriveApiResult<UploadedDriveFile> = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext DriveApiResult.PermanentError(404, "File not found: ${file.name}")
        }

        val metadataJson = JSONObject().apply {
            put("name", file.name)
            put("parents", JSONArray().put(folderId))
        }.toString()

        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataJson.toRequestBody(JSON_MEDIA_TYPE))
            .addPart(file.asRequestBody(mimeType.toMediaType()))
            .build()

        val uploadReq = Request.Builder()
            .url("$baseUrl/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()

        val uploadRes = executeJson(uploadReq)
        val uploadedJson = when (uploadRes) {
            is DriveApiResult.Success -> uploadRes.value
            is DriveApiResult.Unauthorized -> return@withContext DriveApiResult.Unauthorized
            is DriveApiResult.RetryableError -> return@withContext uploadRes
            is DriveApiResult.PermanentError -> return@withContext uploadRes
        }

        val fileId = uploadedJson.getString("id")
        val fallbackLink = "https://drive.google.com/file/d/$fileId/view?usp=sharing"
        val webLink = uploadedJson.optString("webViewLink").takeIf { it.isNotBlank() } ?: fallbackLink
        setAnyoneReaderPermission(accessToken, fileId)

        DriveApiResult.Success(UploadedDriveFile(fileId = fileId, webLink = webLink))
    }

    private fun setAnyoneReaderPermission(accessToken: String, fileId: String) {
        val permPayload = JSONObject().apply {
            put("role", "reader")
            put("type", "anyone")
        }.toString()
        val permReq = Request.Builder()
            .url("$baseUrl/drive/v3/files/$fileId/permissions")
            .header("Authorization", "Bearer $accessToken")
            .post(permPayload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        runCatching { httpClient.newCall(permReq).execute().close() }
    }

    private fun executeJson(request: Request): DriveApiResult<JSONObject> {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val json = if (bodyText.isBlank()) JSONObject() else JSONObject(bodyText)
                        DriveApiResult.Success(json)
                    }
                    response.code == 401 -> DriveApiResult.Unauthorized
                    response.code == 429 || response.code >= 500 ->
                        DriveApiResult.RetryableError(response.code, bodyText)
                    else -> DriveApiResult.PermanentError(response.code, bodyText)
                }
            }
        } catch (io: IOException) {
            DriveApiResult.RetryableError(-1, io.message ?: "Network error")
        }
    }

    companion object {
        private const val DEFAULT_BASE_URL = "https://www.googleapis.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
        }
    }
}
