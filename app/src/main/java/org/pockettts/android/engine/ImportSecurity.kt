package org.pockettts.android.engine

import java.nio.file.Path

internal object ImportSecurity {
    fun isSafePackId(id: String): Boolean = id.matches(Regex("[a-z0-9][a-z0-9._-]*"))

    fun isSafeVoiceFile(name: String): Boolean = name.isNotBlank() &&
        name !in setOf(".", "..") && '/' !in name && '\\' !in name && ':' !in name

    fun isArchiveTargetInsideRoot(root: Path, target: Path): Boolean =
        target != root && target.startsWith(root)

    fun isBlockedDocumentPath(path: Path): Boolean =
        path.startsWith("/data") ||
            path.startsWith("/proc") ||
            path.startsWith("/sys") ||
            path.startsWith("/dev")
}
