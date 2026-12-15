package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactAddonId
import com.only4.keel.plugin.pipeline.api.ArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.LocalInputArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.PipelineContributionBinding
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Discovery needs only options, even when reconstructing a historical checkout. */
fun declaredAddonInputs(
    config: ProjectConfig,
    addons: List<PipelineContributionBinding<ArtifactAddonProvider>>,
): List<AddonLocalInput> = addons.flatMap { binding ->
    val addon = binding.contribution as? LocalInputArtifactAddonProvider ?: return@flatMap emptyList()
    val options = config.pipelineExtensions[binding.extensionId]?.contributions?.get(addon.id)?.options.orEmpty()
    val owner = ArtifactAddonId(binding.extensionId, addon.id)
    val paths = try {
        addon.localInputPaths(options)
    } catch (error: Exception) {
        throw PipelineExtensionLoadException(
            "Cannot declare local inputs for ${owner.extensionId}/${owner.contributionId}: ${error.message}", error,
        )
    }
    paths.toSortedSet().map { path -> AddonLocalInput(owner, path) }
}

data class AddonLocalInput(val owner: ArtifactAddonId, val path: String) {
    private val label get() = "${owner.extensionId}/${owner.contributionId}: $path"

    init {
        if (!safeTemplateId(path)) {
            throw PipelineExtensionLoadException("Expected a project-relative add-on input: $label")
        }
    }

    fun read(root: Path): ByteArray {
        val file = root.resolve(path)
        try {
            if (!Files.isRegularFile(file) || !file.toRealPath().startsWith(root.toRealPath())) {
                throw PipelineExtensionLoadException("Missing or invalid required add-on input: $label")
            }
            return Files.readAllBytes(file)
        } catch (error: IOException) {
            throw PipelineExtensionLoadException("Unreadable required add-on input: $label", error)
        }
    }
}
