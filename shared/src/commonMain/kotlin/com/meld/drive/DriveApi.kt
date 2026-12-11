package com.meld.drive

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Minimal Google Drive API v3 client for folder browsing and recursive audio indexing.
 */
class DriveApi(
    private val http: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun accountEmail(accessToken: String): String? {
        val response =
            http.get("$API_BASE/about") {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                parameter("fields", "user(emailAddress,displayName)")
            }
        if (!response.status.isSuccess()) return null
        val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: return null
        val user = root["user"] as? JsonObject ?: return null
        return user.str("emailAddress")?.takeIf(String::isNotBlank)
            ?: user.str("displayName")?.takeIf(String::isNotBlank)
    }

    suspend fun listFolders(
        accessToken: String,
        parentId: String = "root",
    ): List<DriveFolder> {
        val escapedParent = parentId.replace("'", "\\'")
        val query = "'$escapedParent' in parents and mimeType = '$FOLDER_MIME' and trashed = false"
        val folders = mutableListOf<DriveFolder>()
        var pageToken: String? = null
        do {
            val response =
                http.get("$API_BASE/files") {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                    parameter("q", query)
                    parameter("fields", "nextPageToken,files(id,name)")
                    parameter("orderBy", "name")
                    parameter("pageSize", 200)
                    parameter("supportsAllDrives", true)
                    parameter("includeItemsFromAllDrives", true)
                    if (pageToken != null) parameter("pageToken", pageToken)
                }
            if (!response.status.isSuccess()) {
                throw IllegalStateException("Drive listFolders failed (${response.status.value})")
            }
            val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: break
            val files = (root["files"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            for (file in files) {
                val id = file.str("id") ?: continue
                val name = file.str("name")?.takeIf(String::isNotBlank) ?: continue
                folders += DriveFolder(id = id, name = name)
            }
            pageToken = root.str("nextPageToken")?.takeIf(String::isNotBlank)
        } while (pageToken != null)
        return folders
    }

    suspend fun listAudioFilesRecursive(
        accessToken: String,
        rootFolder: DriveFolder,
        onProgress: (Int) -> Unit = {},
    ): List<DriveRemoteFile> {
        val result = mutableListOf<DriveRemoteFile>()
        val queue = ArrayDeque<Pair<String, String>>()
        val visited = HashSet<String>()
        queue.add(rootFolder.id to rootFolder.name)
        visited.add(rootFolder.id)

        while (queue.isNotEmpty()) {
            val (folderId, path) = queue.removeFirst()
            val escapedId = folderId.replace("'", "\\'")
            val query = "'$escapedId' in parents and trashed = false"
            var pageToken: String? = null
            do {
                val response =
                    http.get("$API_BASE/files") {
                        header(HttpHeaders.Authorization, "Bearer $accessToken")
                        parameter("q", query)
                        parameter("fields", "nextPageToken,files(id,name,mimeType,size,modifiedTime)")
                        parameter("pageSize", 500)
                        parameter("supportsAllDrives", true)
                        parameter("includeItemsFromAllDrives", true)
                        if (pageToken != null) parameter("pageToken", pageToken)
                    }
                if (!response.status.isSuccess()) {
                    throw IllegalStateException("Drive list files failed (${response.status.value})")
                }
                val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: break
                val files = (root["files"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
                for (file in files) {
                    val id = file.str("id") ?: continue
                    val name = file.str("name")?.takeIf(String::isNotBlank) ?: continue
                    val mimeType = file.str("mimeType").orEmpty()
                    if (mimeType == FOLDER_MIME) {
                        if (visited.add(id)) {
                            queue.add(id to "$path/$name")
                        }
                    } else if (DrivePathParser.isAudioFile(name, mimeType)) {
                        val size = file.str("size")?.toLongOrNull() ?: file.long("size") ?: 0L
                        result +=
                            DriveRemoteFile(
                                id = id,
                                name = name,
                                mimeType = mimeType,
                                sizeBytes = size,
                                folderPath = path,
                                modifiedTime = file.str("modifiedTime"),
                            )
                    }
                }
                onProgress(result.size)
                pageToken = root.str("nextPageToken")?.takeIf(String::isNotBlank)
            } while (pageToken != null)
        }
        return result
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    companion object {
        private const val API_BASE = "https://www.googleapis.com/drive/v3"
        const val FOLDER_MIME = "application/vnd.google-apps.folder"

        fun mediaUrl(fileId: String): String = "$API_BASE/files/$fileId?alt=media"
    }
}
