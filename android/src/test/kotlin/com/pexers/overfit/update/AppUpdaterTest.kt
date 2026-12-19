package com.pexers.overfit.update

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class AppUpdaterTest {

    @Test
    fun checksLatestGitHubReleaseDownloadsApkAndVerifiesSha256() = runBlocking {
        val fakeApkBytes = "PK-fake-overfit-apk-payload-v1.2.0".toByteArray()
        val realSha = MessageDigest.getInstance("SHA-256")
            .digest(fakeApkBytes)
            .joinToString("") { "%02x".format(it) }
        var servedSha = "$realSha  overfit.apk\n"

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = { "http://127.0.0.1:${server.address.port}" }

        server.createContext("/releases/latest") { ex ->
            val body = """
                {
                  "tag_name": "v1.2.0",
                  "html_url": "https://github.com/Pexers/overfit/releases/tag/v1.2.0",
                  "body": "Bug fixes and faster charts",
                  "assets": [
                    {"name": "overfit.apk", "size": ${fakeApkBytes.size}, "browser_download_url": "${base()}/download/overfit.apk"},
                    {"name": "SHA256SUMS.txt", "size": 80, "browser_download_url": "${base()}/download/SHA256SUMS.txt"}
                  ]
                }
            """.trimIndent().toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/download/overfit.apk") { ex ->
            ex.sendResponseHeaders(200, fakeApkBytes.size.toLong())
            ex.responseBody.use { it.write(fakeApkBytes) }
        }
        server.createContext("/download/SHA256SUMS.txt") { ex ->
            val body = servedSha.toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val url = "${base()}/releases/latest"

            // Up-to-date and dev builds return null.
            assertNull(AppUpdater("Pexers/overfit", "1.2.0", url).checkForUpdate())
            assertNull(AppUpdater("Pexers/overfit", "0.0.0-dev", url).checkForUpdate())

            // Older release sees v1.2.0 and downloads + verifies SHA-256 cleanly.
            val updater = AppUpdater("Pexers/overfit", "1.1.0", url)
            val update = updater.checkForUpdate()
            assertNotNull(update)
            assertEquals("1.2.0", update!!.version)

            val updatesDir = File(RuntimeEnvironment.getApplication().cacheDir, "updates-test")
            val progressEvents = mutableListOf<Float>()
            val file = updater.downloadAndVerify(update, updatesDir) { progressEvents.add(it) }
            assertTrue(file.exists())
            assertEquals(fakeApkBytes.size.toLong(), file.length())
            assertEquals(1f, progressEvents.last(), 0.001f)

            // Tampered SHA-256 must fail and leave no corrupt APK behind.
            servedSha = "${"0".repeat(64)}  overfit.apk\n"
            try {
                updater.downloadAndVerify(update, updatesDir)
                fail("Expected IOException on SHA-256 mismatch")
            } catch (e: IOException) {
                assertTrue(e.message!!.contains("SHA-256"))
            }
        } finally {
            server.stop(0)
        }
    }
}
