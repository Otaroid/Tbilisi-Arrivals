package otaroid.arrivals.widget.data.local.entity

import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.LeaveAt
import otaroid.arrivals.widget.domain.model.StopBoard
import otaroid.arrivals.widget.domain.model.WidgetSnapshot

@Serializable
data class WidgetSnapshotEntity(
    val updatedAt: Long,
    val boards: List<StopBoardEntity>,
)

@Serializable
data class StopBoardEntity(
    val stopId: String,
    val code: String? = null,
    val name: String,
    /** null = the fetch failed; an empty list = no upcoming arrivals. */
    val arrivals: List<ArrivalEntity>? = null,
    val distanceMeters: Double? = null,
    val leave: LeaveAtEntity? = null,
)

@Serializable
data class LeaveAtEntity(
    val atMillis: Long,
    val routeName: String,
    val realtime: Boolean = false,
)

@Serializable
data class ArrivalEntity(
    val shortName: String = "?",
    val headsign: String = "",
    val realtime: Boolean = false,
    val waitMinutes: Int? = null,
)

fun WidgetSnapshotEntity.toDomain(): WidgetSnapshot = WidgetSnapshot(
    updatedAt = updatedAt,
    boards = boards.map(StopBoardEntity::toDomain),
)

fun WidgetSnapshot.toEntity(): WidgetSnapshotEntity = WidgetSnapshotEntity(
    updatedAt = updatedAt,
    boards = boards.map(StopBoard::toEntity),
)

private fun StopBoardEntity.toDomain(): StopBoard = StopBoard(
    stopId = stopId,
    code = code,
    name = name,
    arrivals = arrivals?.map(ArrivalEntity::toDomain)?.let(ArrivalsState::Ready)
        ?: ArrivalsState.Unavailable,
    distanceMeters = distanceMeters,
    leave = leave?.let { LeaveAt(it.atMillis, it.routeName, it.realtime) },
)

private fun StopBoard.toEntity(): StopBoardEntity = StopBoardEntity(
    stopId = stopId,
    code = code,
    name = name,
    arrivals = (arrivals as? ArrivalsState.Ready)?.arrivals?.map(Arrival::toEntity),
    distanceMeters = distanceMeters,
    leave = leave?.let { LeaveAtEntity(it.atMillis, it.routeName, it.isRealtime) },
)

private fun ArrivalEntity.toDomain(): Arrival = Arrival(
    routeName = shortName,
    headsign = headsign,
    isRealtime = realtime,
    waitMinutes = waitMinutes,
)

private fun Arrival.toEntity(): ArrivalEntity = ArrivalEntity(
    shortName = routeName,
    headsign = headsign,
    realtime = isRealtime,
    waitMinutes = waitMinutes,
)
