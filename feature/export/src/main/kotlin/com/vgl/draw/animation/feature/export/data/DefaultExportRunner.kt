package com.vgl.draw.animation.feature.export.data

import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.encode.GifPngExporter
import com.vgl.draw.animation.feature.export.encode.Mp4Exporter
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Gives each run a new folder in [root], which holds nothing else. [mutex] covers a whole run with its cleaning, so a
 * new run never deletes the folder of a cancelled one that is still closing its files. There must be one runner for
 * [root]. [freeBytes] is the space left where a file is.
 */
internal class DefaultExportRunner(
    private val root: File,
    private val mp4: Mp4Exporter,
    private val gifPng: GifPngExporter,
    private val ioDispatcher: CoroutineDispatcher,
    private val freeBytes: (File) -> Long = File::getUsableSpace,
) : ExportRunner {
    override suspend fun run(
        project: Project,
        options: ExportOptions,
        onFrameDone: (done: Int, total: Int) -> Unit,
    ): ExportRunResult = TODO("T-045")

    override suspend fun discard(): Unit = TODO("T-045")
}
