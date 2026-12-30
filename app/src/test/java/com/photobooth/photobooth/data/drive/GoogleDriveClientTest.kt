package com.photobooth.photobooth.data.drive

import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.data.settings.SettingsRepository
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GoogleDriveClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var client: GoogleDriveClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("").toString().trimEnd('/')
        client = GoogleDriveClient(baseUrl = baseUrl)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `findOrCreateFolder returns existing folder id when found`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[{"id":"folder-123","name":"Photobooth"}]}""")
        )

        val result = client.findOrCreateFolder("token-abc", "Photobooth")

        assertTrue(result is DriveApiResult.Success)
        assertEquals("folder-123", (result as DriveApiResult.Success).value)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `findOrCreateFolder creates folder when search returns empty`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"new-folder-99"}"""))

        val result = client.findOrCreateFolder("token-abc", "Photobooth Acara")

        assertTrue(result is DriveApiResult.Success)
        assertEquals("new-folder-99", (result as DriveApiResult.Success).value)
        assertEquals(2, server.requestCount)
        val searchRequest = server.takeRequest()
        assertTrue(searchRequest.requestUrl?.queryParameter("q")?.contains("'root' in parents") == true)
        val createRequest = server.takeRequest()
        assertTrue(createRequest.body.readUtf8().contains("Photobooth Acara"))
    }

    @Test
    fun `findOrCreatePublicSessionFolder reuses existing session folder on retry`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[{"id":"existing-sess-12","webViewLink":"https://drive.google.com/drive/folders/existing-sess-12"}]}""")
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"anyone"}"""))

        val result = client.findOrCreatePublicSessionFolder(
            accessToken = "token-abc",
            parentFolderId = "parent-folder-1",
            folderName = "Sesi_20261230_233052"
        )

        assertTrue(result is DriveApiResult.Success)
        val folder = (result as DriveApiResult.Success).value
        assertEquals("existing-sess-12", folder.fileId)
        assertEquals("https://drive.google.com/drive/folders/existing-sess-12", folder.webLink)
        assertEquals(2, server.requestCount)
        val searchReq = server.takeRequest()
        assertTrue(searchReq.requestUrl?.queryParameter("q")?.contains("'parent-folder-1' in parents") == true)
    }

    @Test
    fun `uploadFile sends multipart upload, sets public permission, and returns link`() = runTest {
        val sampleFile = tempFolder.newFile("photo.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"file-777","webViewLink":"https://drive.google.com/file/d/file-777/view"}""")
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"anyone"}"""))

        val result = client.uploadFile("token-abc", "folder-123", sampleFile, "image/jpeg")

        assertTrue(result is DriveApiResult.Success)
        val uploaded = (result as DriveApiResult.Success).value
        assertEquals("file-777", uploaded.fileId)
        assertEquals("https://drive.google.com/file/d/file-777/view", uploaded.webLink)

        val uploadReq = server.takeRequest()
        assertTrue(uploadReq.path!!.contains("/upload/drive/v3/files"))
        val permReq = server.takeRequest()
        assertTrue(permReq.path!!.contains("/drive/v3/files/file-777/permissions"))
        assertTrue(permReq.body.readUtf8().contains("anyone"))
    }

    @Test
    fun `findOrCreateFolder maps 401 to Unauthorized`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("Unauthorized"))

        val result = client.findOrCreateFolder("expired-token", "Photobooth")

        assertTrue(result is DriveApiResult.Unauthorized)
    }

    @Test
    fun `createPublicSessionFolder creates child folder, shares public link, and returns url`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"sess-folder-55","webViewLink":"https://drive.google.com/drive/folders/sess-folder-55"}""")
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"anyone"}"""))

        val result = client.createPublicSessionFolder("token-abc", "parent-folder-1", "Sesi_20261215")

        assertTrue(result is DriveApiResult.Success)
        val folder = (result as DriveApiResult.Success).value
        assertEquals("sess-folder-55", folder.fileId)
        assertEquals("https://drive.google.com/drive/folders/sess-folder-55", folder.webLink)

        val createReq = server.takeRequest()
        val body = createReq.body.readUtf8()
        assertTrue(body.contains("parent-folder-1"))
        assertTrue(body.contains("Sesi_20261215"))
        val permReq = server.takeRequest()
        assertTrue(permReq.path!!.contains("/drive/v3/files/sess-folder-55/permissions"))
    }

    @Test
    fun `ensurePublicFolderLink sets anyone permission and returns sharing folder link`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"anyone"}"""))

        val link = client.ensurePublicFolderLink("token-abc", "root-folder-9")

        assertEquals("https://drive.google.com/drive/folders/root-folder-9?usp=sharing", link)
        val permReq = server.takeRequest()
        assertTrue(permReq.path!!.contains("/drive/v3/files/root-folder-9/permissions"))
        assertTrue(permReq.body.readUtf8().contains("anyone"))
    }

    @Test
    fun `resolvePreferredDriveUrl prioritizes admin custom url then session link then root folder link`() {
        val customAndSession = PhotoboothSettings(
            driveCustomUrl = "https://drive.google.com/drive/folders/admin-custom",
            driveFolderWebLink = "https://drive.google.com/drive/folders/root-auto"
        )
        assertEquals(
            "https://drive.google.com/drive/folders/admin-custom",
            customAndSession.resolvePreferredDriveUrl("https://drive.google.com/file/d/sess-1/view")
        )

        val sessionAndRoot = PhotoboothSettings(
            driveCustomUrl = "",
            driveFolderWebLink = "https://drive.google.com/drive/folders/root-auto"
        )
        assertEquals(
            "https://drive.google.com/file/d/sess-1/view",
            sessionAndRoot.resolvePreferredDriveUrl("https://drive.google.com/file/d/sess-1/view")
        )
        assertEquals(
            "https://drive.google.com/drive/folders/root-auto",
            sessionAndRoot.resolvePreferredDriveUrl(null)
        )

        assertNull(PhotoboothSettings().resolvePreferredDriveUrl(null))
        assertEquals(
            "https://drive.google.com/drive/folders/abc",
            SettingsRepository.normalizeDriveUrl("  drive.google.com/drive/folders/abc  ")
        )
        assertEquals("", SettingsRepository.normalizeDriveUrl("   "))
    }
}
