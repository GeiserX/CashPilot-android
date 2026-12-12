package com.cashpilot.android.ui.board

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cashpilot.android.board.Situations
import com.cashpilot.android.ui.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ReviewDaysTest {
    @Test
    fun `only a visible running fleet with a working or absent server counts`() {
        val good = Situations.healthy
        assertTrue(good.healthyForReview())
        assertTrue(good.copy(server = ServerState.NONE, lastReport = 0).healthyForReview())
        assertFalse(good.copy(lastReport = 0).healthyForReview())
        assertFalse(good.copy(notif = false, usage = false).healthyForReview())
        assertFalse(good.copy(apps = emptyList()).healthyForReview())
        for (state in listOf(AppState.UNKNOWN, AppState.STOPPED)) {
            val apps = good.running.take(2).mapIndexed { i, app -> if (i == 0) app.copy(state = state) else app }
            assertFalse(good.copy(apps = apps).healthyForReview())
        }
        for (server in listOf(ServerState.FAILING, ServerState.LATE, ServerState.NEEDS_HTTPS)) {
            assertFalse(good.copy(server = server).healthyForReview())
        }
    }

    @Test
    fun `only the seventh distinct day can claim a request even across restarts`(@TempDir dir: File) = runBlocking {
        val file = File(dir, "review.preferences_pb")
        suspend fun session(checkDays: suspend (suspend (Long) -> Boolean) -> Unit) {
            val job = SupervisorJob()
            try {
                val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
                checkDays { day -> recordHealthyDay(store, day) }
            } finally {
                job.cancelAndJoin()
            }
        }
        session { record ->
            for (day in 1L..6L) assertFalse(record(day))
            assertFalse(record(6)) // Another scan today.
            assertFalse(record(5)) // Clock moved back.
        }
        session { record ->
            val claims = List(4) { async { record(10) } }.awaitAll()
            assertEquals(1, claims.count { it })
        }
        session { record ->
            assertFalse(record(10))
            assertFalse(record(11))
        }
    }
}
