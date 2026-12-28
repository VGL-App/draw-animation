package com.vgl.draw.animation.feature.export.di

import android.content.Context
import android.os.SystemClock
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.export.ExportClock
import com.vgl.draw.animation.feature.export.data.DefaultExportRunner
import com.vgl.draw.animation.feature.export.data.ExportRunner
import com.vgl.draw.animation.feature.export.data.GallerySaver
import com.vgl.draw.animation.feature.export.data.createGallerySaver
import com.vgl.draw.animation.feature.export.encode.DefaultGifPngExporter
import com.vgl.draw.animation.feature.export.encode.GifPngExporter
import com.vgl.draw.animation.feature.export.encode.Mp4Exporter
import com.vgl.draw.animation.feature.export.encode.SoundFiles
import com.vgl.draw.animation.feature.export.encode.WatermarkPainter
import com.vgl.draw.animation.feature.export.encode.createMp4Exporter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
internal object ExportEncodingModule {
    @Provides
    @Singleton
    fun watermarkPainter(@ApplicationContext context: Context): WatermarkPainter = WatermarkPainter.create(context)

    @Provides
    fun gifPngExporter(renderer: FrameRenderer, watermark: WatermarkPainter, logger: AppLogger): GifPngExporter =
        // Encoding uses the CPU; the renderer reads files on its own dispatcher.
        DefaultGifPngExporter(renderer, watermark, Dispatchers.Default, logger)

    @Provides
    fun mp4Exporter(
        renderer: FrameRenderer,
        watermark: WatermarkPainter,
        store: ProjectStore,
        logger: AppLogger,
    ): Mp4Exporter = createMp4Exporter(
        renderer,
        watermark,
        object : SoundFiles {
            override suspend fun read(projectId: ProjectId, clip: SoundClip): ByteArray? =
                store.readFile(projectId, ProjectFile.Sound(clip.id, clip.fileExtension))
        },
        logger,
    )

    /** One for the app: it owns the folder of temporary files. */
    @Provides
    @Singleton
    fun exportRunner(@ApplicationContext context: Context, mp4: Mp4Exporter, gifPng: GifPngExporter): ExportRunner =
        DefaultExportRunner(File(context.cacheDir, "export"), mp4, gifPng, Dispatchers.IO)

    @Provides
    fun gallerySaver(@ApplicationContext context: Context, logger: AppLogger): GallerySaver =
        createGallerySaver(context, logger)

    @Provides
    fun exportClock(): ExportClock = ExportClock { SystemClock.elapsedRealtime() }
}
