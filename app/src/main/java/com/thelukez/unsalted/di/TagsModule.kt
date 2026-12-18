package com.thelukez.unsalted.di

import android.content.Context
import android.util.Log
import com.thelukez.unsalted.data.tags.AudioProbe
import com.thelukez.unsalted.data.tags.ContentResolverMediaFileAccess
import com.thelukez.unsalted.data.tags.CoverArtEncoder
import com.thelukez.unsalted.data.tags.EditJournal
import com.thelukez.unsalted.data.tags.EditRecovery
import com.thelukez.unsalted.data.tags.JAudioTaggerEngine
import com.thelukez.unsalted.data.tags.MediaFileAccess
import com.thelukez.unsalted.data.tags.RetrieverAudioProbe
import com.thelukez.unsalted.data.tags.SafeTagWriter
import com.thelukez.unsalted.data.tags.TagEngine
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TagsModule {
    @Binds
    abstract fun bindTagEngine(impl: JAudioTaggerEngine): TagEngine

    companion object {
        /** The largest duration change seen on the device spike was 0 ms; the rule is that plus 50 ms. */
        private const val DURATION_TOLERANCE_MS = 50L

        /** Where [SafeTagWriter] keeps its backups, and [EditRecovery] sweeps orphans from. */
        private const val BACKUP_DIR = "tag-backups"

        @Provides
        @Singleton
        fun provideMediaFileAccess(@ApplicationContext context: Context): MediaFileAccess =
            ContentResolverMediaFileAccess(context.contentResolver)

        @Provides
        @Singleton
        fun provideCoverArtEncoder(@ApplicationContext context: Context): CoverArtEncoder =
            CoverArtEncoder(context.contentResolver)

        @Provides
        @Singleton
        fun provideAudioProbe(): AudioProbe = RetrieverAudioProbe()

        @Provides
        @Singleton
        fun provideEditJournal(@ApplicationContext context: Context): EditJournal =
            EditJournal(File(context.filesDir, "tag-journal"))

        @Provides
        @Singleton
        fun provideEditRecovery(
            @ApplicationContext context: Context,
            journal: EditJournal,
            files: MediaFileAccess,
        ): EditRecovery = EditRecovery(journal, files, File(context.filesDir, BACKUP_DIR))

        @Provides
        @Singleton
        fun provideSafeTagWriter(
            @ApplicationContext context: Context,
            engine: TagEngine,
            files: MediaFileAccess,
            probe: AudioProbe,
            journal: EditJournal,
        ): SafeTagWriter = SafeTagWriter(
            engine = engine,
            files = files,
            probe = probe,
            journal = journal,
            workDir = File(context.cacheDir, "tag-edit"),
            backupDir = File(context.filesDir, BACKUP_DIR),
            durationToleranceMs = DURATION_TOLERANCE_MS,
            timingLog = { Log.d(SafeTagWriter.TIMING_TAG, it) },
        )
    }
}
