package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import java.nio.file.Path

class FilesystemArtifactExporter(private val root: Path) : ArtifactExporter {
    override fun export(artifacts: List<RenderedArtifact>): List<String> {
        val batch = OutputBatch(root)
        artifacts.forEach { batch.write(it.outputPath, it.content, it.conflictPolicy) }
        return batch.commit()
    }
}
