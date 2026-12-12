package com.cashpilot.android.ui.board

import android.content.Context
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.cashpilot.android.ui.MainViewModel
import com.google.android.play.core.review.ReviewInfo
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import kotlin.coroutines.resume

private val Context.reviewDays by preferencesDataStore(name = "review_days")

/** Only composed on the real home screen. Leaving it cancels a pending request. */
@Composable
internal fun HomeReview(board: Board, vm: MainViewModel) {
    val activity = LocalActivity.current ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val scanDay by vm.lastScanDay.collectAsState()
    val day = scanDay ?: return
    if (state != Lifecycle.State.RESUMED || day != LocalDate.now().toEpochDay() || !board.healthyForReview()) return

    LaunchedEffect(activity, day) {
        try {
            if (!recordHealthyDay(activity.reviewDays, day)) return@LaunchedEffect
            val manager = ReviewManagerFactory.create(activity)
            val info = suspendCancellableCoroutine<ReviewInfo?> { pending ->
                manager.requestReviewFlow().addOnCompleteListener { task ->
                    pending.resume(if (task.isSuccessful) task.result else null)
                }
            } ?: return@LaunchedEffect
            if (lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing && !activity.isDestroyed) {
                manager.launchReviewFlow(activity, info)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Storage and Play are optional. Never interrupt the board or retry a claimed request.
        }
    }
}
