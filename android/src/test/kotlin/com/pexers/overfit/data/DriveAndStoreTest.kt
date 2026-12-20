package com.pexers.overfit.data

import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.pexers.overfit.core.LoggedExercise
import com.pexers.overfit.core.LoggedSet
import com.pexers.overfit.core.OverfitDataException
import com.pexers.overfit.core.PLAN_FILE
import com.pexers.overfit.core.PlannedExercise
import com.pexers.overfit.core.PlannedSet
import com.pexers.overfit.core.QuarterHistory
import com.pexers.overfit.core.UNIT_LBS
import com.pexers.overfit.core.WorkoutLog
import com.pexers.overfit.core.WorkoutTemplate
import com.pexers.overfit.core.defaultPlannedSets
import com.pexers.overfit.core.quarterFileName
import com.pexers.overfit.core.startWorkout
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
class DriveAndStoreTest {

    @Test
    fun storePersistsV3PerSetPlanQuartersAndActiveWorkoutAcrossRestarts() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = Store(ctx)

        val push = WorkoutTemplate(
            "wk_push",
            "Upper Push",
            listOf(
                PlannedExercise(
                    "e1",
                    "bench-press",
                    listOf(PlannedSet(70.0, 10), PlannedSet(75.0, 8), PlannedSet(80.0, 8), PlannedSet(85.0, 6)),
                ),
            ),
        )
        store.editPlan {
            it.withWorkout(push)
                .withDaySchedule("mon", listOf("wk_push"))
                .withDaySchedule("fri", listOf("wk_push"))
                .withUnit(UNIT_LBS)
        }

        val log = WorkoutLog(
            date = "2026-12-18",
            day = "fri",
            workoutId = "wk_push",
            name = "Upper Push",
            completedAt = 1_797_600_000_000L,
            durationSec = 2400,
            exercises = listOf(LoggedExercise("bench-press", listOf(LoggedSet(85.0, 6)))),
        )
        val q = QuarterHistory("2026-Q4").recordWorkout(log, now = 1_797_600_000_000L)
        store.saveQuarter(q)

        val active = startWorkout(push, day = "fri", date = "2026-12-18", startedAt = 1_797_610_000_000L)
        store.saveActiveWorkout(active)
        assertNull(store.theme.value)
        store.setTheme(THEME_DARK)

        val reloaded = Store(ctx)
        assertEquals(UNIT_LBS, reloaded.plan.value.settings.unit)
        assertEquals(THEME_DARK, reloaded.theme.value)
        assertEquals(listOf("mon", "fri"), reloaded.plan.value.daysForWorkout("wk_push"))
        assertEquals(
            listOf(PlannedSet(70.0, 10), PlannedSet(75.0, 8), PlannedSet(80.0, 8), PlannedSet(85.0, 6)),
            reloaded.plan.value.workout("wk_push")!!.exercises.single().sets,
        )
        assertEquals(
            85.0,
            reloaded.loadQuarter("2026-Q4")!!.entries["2026-12-18#wk_push"]!!.exercises.single().sets.single().weightKg,
            0.001,
        )
        assertNotNull(reloaded.active.value)
        assertEquals("wk_push", reloaded.active.value!!.workoutId)
        assertEquals(listOf(70.0, 75.0, 80.0, 85.0), reloaded.active.value!!.exercises.single().sets.map { it.weightKg })

        reloaded.setTheme("unknown")
        assertNull(reloaded.theme.value)
    }

    @Test
    fun multiFileQuarterlySyncUploadsPrunesOldQuartersAndHandlesAuthErrors() = runBlocking {
        val driveFiles = LinkedHashMap<String, Pair<String, String>>()
        var nextId = 1
        var failUnauthorized = false

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/drive/v3/files") { ex ->
            if (failUnauthorized || ex.requestHeaders.getFirst("Authorization") != "Bearer test-token") {
                ex.sendResponseHeaders(401, -1)
                ex.close()
                return@createContext
            }
            val id = ex.requestURI.path.removePrefix("/drive/v3/files").removePrefix("/")
            val query = ex.requestURI.rawQuery.orEmpty()
            when {
                id.isEmpty() && ex.requestMethod == "GET" -> {
                    val entries = driveFiles.entries.joinToString(",") { (fid, pair) ->
                        """{"id":"$fid","name":"${pair.first}"}"""
                    }
                    val body = """{"files":[$entries]}""".toByteArray()
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
                id.isNotEmpty() && ex.requestMethod == "GET" && query.contains("alt=media") -> {
                    val content = driveFiles[id]?.second
                    if (content == null) {
                        ex.sendResponseHeaders(404, -1)
                        ex.close()
                    } else {
                        val body = content.toByteArray()
                        ex.sendResponseHeaders(200, body.size.toLong())
                        ex.responseBody.use { it.write(body) }
                    }
                }
                id.isNotEmpty() && ex.requestMethod == "DELETE" -> {
                    driveFiles.remove(id)
                    ex.sendResponseHeaders(204, -1)
                    ex.close()
                }
                else -> {
                    ex.sendResponseHeaders(404, -1)
                    ex.close()
                }
            }
        }
        server.createContext("/upload/drive/v3/files") { ex ->
            if (failUnauthorized || ex.requestHeaders.getFirst("Authorization") != "Bearer test-token") {
                ex.sendResponseHeaders(401, -1)
                ex.close()
                return@createContext
            }
            val id = ex.requestURI.path.removePrefix("/upload/drive/v3/files").removePrefix("/")
            val payload = ex.requestBody.readBytes().decodeToString()
            val effectiveMethod = ex.requestHeaders.getFirst("X-HTTP-Method-Override")?.uppercase() ?: ex.requestMethod
            when {
                effectiveMethod == "POST" && id.isEmpty() -> {
                    val nameMatch = Regex("\"name\":\"([^\"]+)\"").find(payload)!!.groupValues[1]
                    val parts = payload.split("\r\n\r\n")
                    val content = parts.last().substringBefore("\r\n--")
                    val fid = "f${nextId++}"
                    driveFiles[fid] = nameMatch to content
                    val body = """{"id":"$fid"}""".toByteArray()
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
                effectiveMethod == "PATCH" && id.isNotEmpty() -> {
                    val existing = driveFiles[id]
                    if (existing == null) {
                        ex.sendResponseHeaders(404, -1)
                        ex.close()
                    } else {
                        driveFiles[id] = existing.first to payload
                        ex.sendResponseHeaders(200, 0)
                        ex.close()
                    }
                }
                else -> {
                    ex.sendResponseHeaders(400, -1)
                    ex.close()
                }
            }
        }
        server.start()

        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val ctx = RuntimeEnvironment.getApplication()
            val store = Store(ctx)
            val drive = Drive("test-token", "$base/drive/v3/files", "$base/upload/drive/v3/files")

            driveFiles["expired-1"] = quarterFileName("2016-Q1") to QuarterHistory("2016-Q1").encode()

            val push = WorkoutTemplate("wk_push", "Push", listOf(PlannedExercise("p1", "bench-press", defaultPlannedSets(3, 8, 80.0))))
            val q4 = QuarterHistory("2026-Q4").recordWorkout(
                WorkoutLog("2026-12-18", "fri", "wk_push", "Push", 1_797_600_000_000L, 1800, listOf(LoggedExercise("bench-press", listOf(LoggedSet(80.0, 8))))),
                now = 1_797_600_000_000L,
            )
            store.saveQuarter(q4)
            store.editPlan {
                it.withWorkout(push)
                    .withDaySchedule("fri", listOf("wk_push"))
                    .withQuarterUpdated("2026-Q4", q4.updated, "2026-Q4")
            }

            Sync.syncWithDrive(drive, store, currentQuarter = "2026-Q4")

            val namesOnDrive = driveFiles.values.map { it.first }.toSet()
            assertTrue(PLAN_FILE in namesOnDrive)
            assertTrue(quarterFileName("2026-Q4") in namesOnDrive)
            assertFalse("Expired quarter (>10 years) should be pruned from Drive", quarterFileName("2016-Q1") in namesOnDrive)
            assertFalse(store.driveDirty)

            // Seamless v2 remote plan migrates automatically and re-uploads as v3 without failing.
            val planId = driveFiles.entries.first { it.value.first == PLAN_FILE }.key
            store.synced = true
            driveFiles[planId] = PLAN_FILE to """{"version":2,"updated":"2027-01-01T00:00:00.000Z","workouts":[{"id":"wk_v2","name":"Cloud Push","exercises":[{"id":"e1","exerciseId":"bench-press","sets":3,"reps":10,"weightKg":60}]}],"schedule":{"mon":["wk_v2"]}}"""
            Sync.syncWithDrive(drive, store, currentQuarter = "2026-Q4")
            assertEquals("wk_v2", store.plan.value.workouts.single().id)
            assertEquals(defaultPlannedSets(3, 10, 60.0), store.plan.value.workouts.single().exercises.single().sets)
            assertTrue(driveFiles[planId]!!.second.contains(""""version":3"""))

            // Genuinely corrupt remote overfit.json fails cleanly as overwritable, then recovers via overwriteUnreadable while preserving valid quarters.
            driveFiles[planId] = PLAN_FILE to "{corrupt"
            val corruptErr = try {
                Sync.syncWithDrive(drive, store, currentQuarter = "2026-Q4")
                fail("Expected OverfitDataException for corrupt remote plan")
                null
            } catch (e: OverfitDataException) {
                e
            }
            assertTrue(corruptErr!!.incompatibleRemote)

            Sync.syncWithDrive(drive, store, currentQuarter = "2026-Q4", overwriteUnreadable = true)
            assertTrue(driveFiles[planId]!!.second.contains(""""version":3"""))
            assertTrue(quarterFileName("2026-Q4") in driveFiles.values.map { it.first })

            // Future-version remote file is never overwritten even when overwriteUnreadable=true.
            driveFiles[planId] = PLAN_FILE to """{"version":99,"workouts":[]}"""
            val futureErr = try {
                Sync.syncWithDrive(drive, store, currentQuarter = "2026-Q4", overwriteUnreadable = true)
                fail("Expected OverfitDataException for future-version remote plan")
                null
            } catch (e: OverfitDataException) {
                e
            }
            assertFalse(futureErr!!.incompatibleRemote)

            failUnauthorized = true
            try {
                drive.listFiles()
                fail("Expected DriveAuthException on HTTP 401")
            } catch (_: DriveAuthException) {
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun authErrorReturnsCleanFriendlyMessages() {
        val dev = ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR, "DEVELOPER_ERROR"))
        assertFalse(Drive.authError(dev).contains("DEVELOPER_ERROR"))

        val net = ApiException(Status(CommonStatusCodes.NETWORK_ERROR, "NETWORK_ERROR"))
        assertEquals("Couldn’t reach Google. Check your connection and try again.", Drive.authError(net))

        val cancel = ApiException(Status(CommonStatusCodes.CANCELED, "CANCELED"))
        assertEquals("Google Drive sign-in was canceled.", Drive.authError(cancel))
    }
}
