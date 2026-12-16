package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.PipelineDiagnostics
import com.only4.keel.plugin.pipeline.api.PipelineDiagnosticsException
import java.nio.file.Path

const val DDL_VIEW_PATH = "build/keel/views/schema.sql"

class OutputOwnershipConflict(message: String) :
    PipelineDiagnosticsException(message, PipelineDiagnostics(outputConflict = message))

/** Compare final destinations, not templates or the policy for an existing file. */
fun checkOutputOwnership(claims: List<Pair<String, String>>) {
    val owners = mutableMapOf<Path, String>()
    // The CLI writes this view alongside rendered artifacts.
    owners[Path.of(DDL_VIEW_PATH)] = "keel DDL view"
    for ((output, owner) in claims) {
        val path = Path.of(output.replace('\\', '/')).normalize()
        val previous = owners.putIfAbsent(path, owner) ?: continue
        throw OutputOwnershipConflict(
            "Conflicting output ${path.toString().replace('\\', '/')}: $previous and $owner",
        )
    }
}
