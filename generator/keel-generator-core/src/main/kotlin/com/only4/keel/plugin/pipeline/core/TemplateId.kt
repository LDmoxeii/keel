package com.only4.keel.plugin.pipeline.core

/** The planner and regeneration must agree on the same portable, relative template id. */
fun safeTemplateId(path: String): Boolean =
    path.none { it == '\\' || it == ':' || it.isISOControl() } &&
        path.split('/').none { it.isBlank() || it == "." || it == ".." || it.equals(".git", true) }
