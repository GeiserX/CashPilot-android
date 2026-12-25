package com.cashpilot.android.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The JSON the heartbeat client sends and reads with. One copy, so a test that
 * encodes with it sees exactly what the server receives.
 *
 * It drops default values, so a field the server needs every time must carry
 * [EncodeDefault]: `device_type` defaulted to "android" and was never sent,
 * and the server took the phones for Docker hosts and their apps for stopped
 * containers.
 */
val HeartbeatJson = Json { ignoreUnknownKeys = true }

/**
 * Heartbeat payload sent to CashPilotClub server.
 * Matches the WorkerHeartbeat schema at POST /api/workers/heartbeat.
 */
@Serializable
data class WorkerHeartbeat(
    val name: String,
    val url: String = "",
    /** Docker containers (empty for Android workers). */
    val containers: List<AppContainer> = emptyList(),
    /** Android app statuses (empty for Docker workers). */
    val apps: List<AppStatus> = emptyList(),
    @SerialName("system_info") val systemInfo: SystemInfo = SystemInfo(),
    /** This install's random id, which the server keys the phone on. Absent for a phone its server knows by [name]. */
    @SerialName("client_id") val clientId: String? = null,
    /**
     * Sent with the old [name] only: the install id the server should move this
     * phone's worker to. A server without the move ignores it.
     */
    @SerialName("new_client_id") val newClientId: String? = null,
)

/** Maps an Android app to the server's container-like representation.
 *  Must include `slug` — the server discovers worker items via `containers[*].slug`. */
@Serializable
data class AppContainer(
    val slug: String,
    val name: String,
    val status: String,
    val image: String = "",
    val labels: Map<String, String> = emptyMap(),
)

@Serializable
data class SystemInfo(
    val os: String = "",
    val arch: String = "",
    @SerialName("os_version") val osVersion: String = "",
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault
    @SerialName("device_type") val deviceType: String = "android",
    val apps: List<AppStatus> = emptyList(),
    /**
     * This app's own version, e.g. "0.2.1".
     *
     * The server reads `system_info.version` to decide whether a worker is on a
     * different release series from the UI. Android never sent it, so every
     * device read as "version unknown" and there was no way to see which phones
     * were on an outdated build -- which is how two devices sat on a
     * pre-enrollment release for weeks without anyone noticing.
     *
     * Defaults to empty on purpose: an ABSENT version must read as unknown, not
     * as a match. The server's own rule is that both sides must be known
     * releases before it will call anything a mismatch.
     *
     * Declared LAST on purpose: DataClassContractTest destructures SystemInfo
     * positionally, so member order is part of this class's contract and
     * inserting anywhere else silently changes what component5() means.
     */
    val version: String = "",
)

@Serializable
data class AppStatus(
    val slug: String,
    /**
     * Whether the app is running, or **null when it could not be determined**.
     *
     * Null is UNKNOWN and must never be rendered or forwarded as "stopped".
     * Without notification and usage access every detection signal degrades to
     * false, and this used to be a non-nullable Boolean -- so a device with the
     * permissions denied reported every earning app as STOPPED, which is a claim
     * nobody measured. See [com.cashpilot.android.service.Detection].
     */
    val running: Boolean?,
    @SerialName("notification_active") val notificationActive: Boolean = false,
    @SerialName("net_tx_24h") val netTx24h: Long = 0,
    @SerialName("net_rx_24h") val netRx24h: Long = 0,
    @SerialName("last_active") val lastActive: String? = null,
)

/**
 * Response from POST /api/workers/heartbeat.
 *
 * On this device's first (enrollment) heartbeat — and re-delivered on each
 * subsequent heartbeat until the device confirms it — the server returns a
 * per-worker key in [workerKey]. The client persists it and authenticates with
 * it thereafter (the shared key becomes enrollment-only). [workerKey] is absent
 * once the device is enrolled and confirmed.
 */
@Serializable
data class WorkerHeartbeatResponse(
    val status: String = "",
    @SerialName("worker_id") val workerId: Long? = null,
    @SerialName("worker_key") val workerKey: String? = null,
    /**
     * What the platforms on this device have earned, when the server chose to
     * send it. Null means UNKNOWN — an older server, or one that could not
     * produce the figures — and must never be rendered as zero.
     */
    val earnings: Earnings? = null,
    /**
     * The id the report was stored under. Sent only to a report that carried
     * [WorkerHeartbeat.newClientId]: the install id when the server moved the
     * worker, the old name when it did not. Null from a server without the move.
     */
    @SerialName("client_id") val clientId: String? = null,
)

/**
 * Earnings for the platforms this device is running.
 *
 * Deliberately NOT "what this device earned". Providers report one balance per
 * account, so when the same app runs on two machines nothing can split it — see
 * [PlatformEarnings.sharedWithOtherWorkers]. Claiming a per-device figure would
 * be inventing one.
 */
@Serializable
data class Earnings(
    @SerialName("window_days") val windowDays: Int = 30,
    val currency: String = "USD",
    val platforms: List<PlatformEarnings> = emptyList(),
    /** Sum of the platforms that HAVE a reading. Null when none do. */
    @SerialName("total_usd") val totalUsd: Double? = null,
    @SerialName("platforms_without_readings") val platformsWithoutReadings: List<String> = emptyList(),
)

@Serializable
data class PlatformEarnings(
    val slug: String = "",
    /** Null means nothing has ever been read for this platform. Not zero. */
    val usd: Double? = null,
    @SerialName("shared_with_other_workers") val sharedWithOtherWorkers: Boolean = false,
)
