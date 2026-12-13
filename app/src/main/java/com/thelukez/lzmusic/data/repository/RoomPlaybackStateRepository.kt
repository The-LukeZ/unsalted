package com.thelukez.lzmusic.data.repository

import com.thelukez.lzmusic.data.db.SavedPlaybackEntity
import com.thelukez.lzmusic.data.db.SavedQueueDao
import com.thelukez.lzmusic.data.db.SavedQueueItemEntity
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.di.IoDispatcher
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.RepeatMode
import com.thelukez.lzmusic.domain.playback.SavedQueue
import com.thelukez.lzmusic.domain.playback.SavedQueueItem
import com.thelukez.lzmusic.domain.playback.keepOnly
import com.thelukez.lzmusic.domain.playback.startPositionFor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val ID_CHUNK = 500
private const val NO_SHUFFLE_RANK = -1

@Singleton
class RoomPlaybackStateRepository @Inject constructor(
    private val dao: SavedQueueDao,
    private val songDao: SongDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PlaybackStateRepository {

    override suspend fun save(queue: SavedQueue) = withContext(io) {
        if (queue.items.isEmpty()) {
            dao.clear()
            return@withContext
        }
        val rankOf = IntArray(queue.items.size) { NO_SHUFFLE_RANK }
        queue.shuffleOrder.forEachIndexed { rank, index -> rankOf[index] = rank }
        val playback = SavedPlaybackEntity(
            currentIndex = queue.currentIndex,
            positionMs = queue.positionMs,
            shuffle = queue.playMode.shuffle,
            repeatMode = queue.playMode.repeat.ordinal,
            savedAtMs = System.currentTimeMillis(),
        )
        val items = queue.items.mapIndexed { index, item ->
            SavedQueueItemEntity(index, item.songId, item.userQueued, rankOf[index])
        }
        dao.replace(playback, items)
    }

    override suspend fun savePosition(currentIndex: Int, positionMs: Long) = withContext(io) {
        dao.updatePosition(currentIndex, positionMs, System.currentTimeMillis())
    }

    override suspend fun clear() = withContext(io) { dao.clear() }

    override suspend fun loadRestorable(): RestorableQueue? = withContext(io) {
        val (savedPlayback, rows) = dao.snapshot()
        val playback = savedPlayback ?: return@withContext null
        if (rows.isEmpty()) return@withContext null

        val ranks = rows.map { it.shuffleRank }
        val shuffleOrder =
            if (ranks.any { it < 0 }) emptyList() else rows.indices.sortedBy { ranks[it] }
        val saved = SavedQueue(
            items = rows.map { SavedQueueItem(it.songId, it.userQueued) },
            shuffleOrder = shuffleOrder,
            currentIndex = playback.currentIndex,
            positionMs = playback.positionMs,
            playMode = PlayMode(
                shuffle = playback.shuffle,
                repeat = RepeatMode.entries.getOrElse(playback.repeatMode) { RepeatMode.Off },
            ),
        )

        val songsById = rows.map { it.songId }.distinct().chunked(ID_CHUNK)
            .flatMap { songDao.getByIds(it) }
            .associate { it.id to it.toSong() }
        val queue = saved.keepOnly { it in songsById } ?: return@withContext null
        val songs = queue.items.map { songsById.getValue(it.songId) }
        RestorableQueue(
            queue = queue.copy(positionMs = startPositionFor(queue.positionMs, songs[queue.currentIndex].durationMs)),
            songs = songs,
        )
    }
}
