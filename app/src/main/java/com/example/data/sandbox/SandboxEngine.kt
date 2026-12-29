package com.example.data.sandbox

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class TerminalLineKind {
    COMMAND,
    OUTPUT,
    ERROR,
    SUCCESS,
    AGENT,
    DIFF
}

data class TerminalEntry(
    val id: String = UUID.randomUUID().toString(),
    val kind: TerminalLineKind,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class SandboxFileItem(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

data class SandboxSnapshot(
    val relativePath: String,
    val previousContent: String?, // null means file did not exist before
    val description: String
)

data class ProposedSandboxEdit(
    val relativePath: String,
    val newContent: String,
    val summary: String
)

data class SandboxCommandResult(
    val entries: List<TerminalEntry>,
    val clearBuffer: Boolean = false,
    val changedFile: String? = null,
    val snapshot: SandboxSnapshot? = null,
    val askAgentPrompt: String? = null,
    val needsApprovalForRm: String? = null
)

/**
 * Isolated app-private terminal sandbox rooted at filesDir/kelvin_sandbox/.
 * Enforces canonical-path containment so commands can never read or write outside
 * the sandbox directory.
 */
class SandboxEngine(context: Context) {
    val rootDir: File = File(context.applicationContext.filesDir, "kelvin_sandbox").apply {
        mkdirs()
    }
    var currentDir: File = rootDir
        private set

    private val undoStack = ArrayDeque<SandboxSnapshot>()
    var lastDiffText: String = "No edits recorded yet."
        private set

    init {
        seedStarterWorkspaceIfEmpty()
    }

    private fun seedStarterWorkspaceIfEmpty() {
        if (rootDir.listFiles().isNullOrEmpty()) {
            File(rootDir, "README.md").writeText(
                """
                # Kelvin Code Sandbox
                
                Welcome to your isolated on-device coding workspace.
                Try commands like `ls`, `tree`, `cat hello.py`, `grep Kelvin`,
                or switch to Agent mode to plan and apply edits with your active model.
                """.trimIndent() + "\n"
            )
            File(rootDir, "hello.py").writeText(
                """
                def greet(name: str = "Kelvin") -> str:
                    return f"Hello from {name} sandbox!"
                
                if __name__ == "__main__":
                    print(greet())
                """.trimIndent() + "\n"
            )
            File(rootDir, "notes.md").writeText("- Local-first workspace\n- Reversible edits via `undo`\n")
        }
    }

    fun relativeCwd(): String {
        val rel = currentDir.canonicalPath.removePrefix(rootDir.canonicalPath).trimStart(File.separatorChar)
        return if (rel.isEmpty()) "~" else "~/$rel"
    }

    fun undoCount(): Int = undoStack.size

    fun listAllFiles(): List<SandboxFileItem> {
        val rootCanonical = rootDir.canonicalPath
        return rootDir.walkTopDown()
            .filter { it != rootDir }
            .sortedWith(compareBy({ !it.isDirectory }, { it.canonicalPath.lowercase() }))
            .map { file ->
                val rel = file.canonicalPath.removePrefix(rootCanonical).trimStart(File.separatorChar)
                SandboxFileItem(
                    relativePath = rel,
                    name = file.name,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L
                )
            }.toList()
    }

    fun totalSizeBytes(): Long =
        rootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun resolveSafe(pathArg: String): File? {
        val cleaned = pathArg.trim().removePrefix("~/").removePrefix("/")
        val candidate = if (pathArg.startsWith("~/") || pathArg.startsWith("/")) {
            File(rootDir, cleaned)
        } else {
            File(currentDir, pathArg.trim())
        }
        return runCatching {
            val canon = candidate.canonicalFile
            val rootCanon = rootDir.canonicalFile
            if (canon == rootCanon || canon.path.startsWith(rootCanon.path + File.separator)) canon else null
        }.getOrNull()
    }

    private fun relPathOf(file: File): String =
        file.canonicalPath.removePrefix(rootDir.canonicalPath).trimStart(File.separatorChar)

    suspend fun readFile(relativePath: String): String = withContext(Dispatchers.IO) {
        val target = resolveSafe("~/$relativePath")
        if (target != null && target.exists() && target.isFile) {
            target.readText()
        } else ""
    }

    suspend fun writeFileDirect(relativePath: String, content: String): SandboxSnapshot? = withContext(Dispatchers.IO) {
        val target = resolveSafe("~/$relativePath") ?: return@withContext null
        target.parentFile?.mkdirs()
        val prev = if (target.exists() && target.isFile) target.readText() else null
        val snap = SandboxSnapshot(
            relativePath = relPathOf(target),
            previousContent = prev,
            description = if (prev == null) "Created ${relPathOf(target)}" else "Updated ${relPathOf(target)}"
        )
        undoStack.addLast(snap)
        target.writeText(content)
        lastDiffText = buildSimpleDiff(snap.relativePath, prev, content)
        snap
    }

    suspend fun deleteConfirmed(pathArg: String): SandboxCommandResult = withContext(Dispatchers.IO) {
        val target = resolveSafe(pathArg)
            ?: return@withContext SandboxCommandResult(
                listOf(TerminalEntry(kind = TerminalLineKind.ERROR, text = "Blocked: path escapes sandbox root."))
            )
        if (!target.exists() || target == rootDir) {
            return@withContext SandboxCommandResult(
                listOf(TerminalEntry(kind = TerminalLineKind.ERROR, text = "rm: cannot remove '$pathArg'"))
            )
        }
        val rel = relPathOf(target)
        val snap = if (target.isFile) {
            SandboxSnapshot(rel, target.readText(), "Deleted $rel").also { undoStack.addLast(it) }
        } else null
        target.deleteRecursively()
        if (snap != null) lastDiffText = buildSimpleDiff(rel, snap.previousContent, null)
        SandboxCommandResult(
            entries = listOf(TerminalEntry(kind = TerminalLineKind.SUCCESS, text = "Removed $rel")),
            changedFile = rel,
            snapshot = snap
        )
    }

    suspend fun execute(rawInput: String, requireConfirmForRm: Boolean): SandboxCommandResult =
        withContext(Dispatchers.IO) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return@withContext SandboxCommandResult(emptyList())

            val echo = TerminalEntry(kind = TerminalLineKind.COMMAND, text = "${relativeCwd()} $ $trimmed")
            val parts = splitFirstCommand(trimmed)
            val cmd = parts.first.lowercase()
            val rest = parts.second

            when (cmd) {
                "clear", "cls" -> SandboxCommandResult(emptyList(), clearBuffer = true)

                "help" -> SandboxCommandResult(
                    listOf(
                        echo,
                        TerminalEntry(
                            kind = TerminalLineKind.OUTPUT,
                            text = """
                                Kelvin Code Sandbox commands:
                                  ls [path]              List directory entries
                                  tree                   Show full workspace tree
                                  pwd                    Print working directory
                                  cd <dir>               Change directory inside sandbox
                                  cat <file>             Read file with line numbers
                                  touch <file>           Create empty file
                                  mkdir <dir>            Create folder
                                  write <file> <text>    Write content (undoable)
                                  append <file> <text>   Append line (undoable)
                                  grep <pattern>         Search text across sandbox
                                  rm <path>              Delete file/dir (undoable for files)
                                  diff                   Show last edit diff
                                  undo                   Restore previous snapshot
                                  status                 Workspace & disk summary
                                  ask <prompt>           Ask active AI model with file context
                                  clear                  Clear terminal output
                            """.trimIndent()
                        )
                    )
                )

                "pwd" -> SandboxCommandResult(
                    listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = relativeCwd()))
                )

                "ls" -> {
                    val target = if (rest.isBlank()) currentDir else resolveSafe(rest)
                    if (target == null || !target.exists() || !target.isDirectory) {
                        SandboxCommandResult(
                            listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "ls: directory not found: $rest"))
                        )
                    } else {
                        val items = target.listFiles().orEmpty()
                            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                        val out = if (items.isEmpty()) "(empty directory)" else items.joinToString("\n") { f ->
                            if (f.isDirectory) "dir   ${f.name}/"
                            else "file  ${f.name.padEnd(24)} ${f.length()} B"
                        }
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = out)))
                    }
                }

                "tree" -> {
                    val files = listAllFiles()
                    val body = if (files.isEmpty()) "(empty sandbox)" else files.joinToString("\n") { item ->
                        val depth = item.relativePath.count { it == File.separatorChar }
                        val indent = "  ".repeat(depth) + "├─ "
                        if (item.isDirectory) "$indent${item.name}/" else "$indent${item.name} (${item.sizeBytes} B)"
                    }
                    SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = "~\n$body")))
                }

                "cd" -> {
                    val destArg = rest.ifBlank { "~" }
                    val target = resolveSafe(destArg)
                    if (target == null || !target.exists() || !target.isDirectory) {
                        SandboxCommandResult(
                            listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "cd: invalid sandbox directory: $destArg"))
                        )
                    } else {
                        currentDir = target
                        SandboxCommandResult(
                            listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = "Now in ${relativeCwd()}"))
                        )
                    }
                }

                "cat" -> {
                    if (rest.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: cat <file>")))
                    } else {
                        val target = resolveSafe(rest)
                        if (target == null || !target.exists() || !target.isFile) {
                            SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "cat: file not found: $rest")))
                        } else {
                            val numbered = target.readLines().mapIndexed { idx, line ->
                                "${(idx + 1).toString().padStart(3)} | $line"
                            }.joinToString("\n").ifEmpty { "(empty file)" }
                            SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = numbered)))
                        }
                    }
                }

                "mkdir" -> {
                    if (rest.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: mkdir <dir>")))
                    } else {
                        val target = resolveSafe(rest)
                        if (target == null) {
                            SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Blocked: path escapes sandbox.")))
                        } else {
                            target.mkdirs()
                            SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.SUCCESS, text = "Created folder ${relPathOf(target)}/")))
                        }
                    }
                }

                "touch" -> {
                    if (rest.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: touch <file>")))
                    } else {
                        val target = resolveSafe(rest)
                        if (target == null) {
                            SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Blocked: path escapes sandbox.")))
                        } else {
                            target.parentFile?.mkdirs()
                            if (!target.exists()) {
                                target.writeText("")
                                val snap = SandboxSnapshot(relPathOf(target), null, "Touched ${relPathOf(target)}")
                                undoStack.addLast(snap)
                                SandboxCommandResult(
                                    listOf(echo, TerminalEntry(kind = TerminalLineKind.SUCCESS, text = "Created ${relPathOf(target)}")),
                                    changedFile = relPathOf(target),
                                    snapshot = snap
                                )
                            } else {
                                target.setLastModified(System.currentTimeMillis())
                                SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = "Updated timestamp for ${relPathOf(target)}")))
                            }
                        }
                    }
                }

                "write" -> {
                    val split = splitFirstCommand(rest)
                    val fileArg = split.first
                    val content = split.second.replace("\\n", "\n")
                    if (fileArg.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: write <file> <content>")))
                    } else {
                        val target = resolveSafe(fileArg)
                        if (target == null) {
                            SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Blocked: path escapes sandbox.")))
                        } else {
                            val rel = relPathOf(target)
                            val snap = writeFileDirect(rel, content + if (content.endsWith("\n")) "" else "\n")
                            SandboxCommandResult(
                                listOf(
                                    echo,
                                    TerminalEntry(kind = TerminalLineKind.SUCCESS, text = "Wrote ${content.length} chars to $rel (use `undo` to revert)")
                                ),
                                changedFile = rel,
                                snapshot = snap
                            )
                        }
                    }
                }

                "append" -> {
                    val split = splitFirstCommand(rest)
                    val fileArg = split.first
                    val line = split.second.replace("\\n", "\n")
                    val target = resolveSafe(fileArg)
                    if (fileArg.isBlank() || target == null) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: append <file> <text>")))
                    } else {
                        val existing = if (target.exists() && target.isFile) target.readText() else ""
                        val updated = if (existing.isEmpty() || existing.endsWith("\n")) "$existing$line\n" else "$existing\n$line\n"
                        val rel = relPathOf(target)
                        val snap = writeFileDirect(rel, updated)
                        SandboxCommandResult(
                            listOf(echo, TerminalEntry(kind = TerminalLineKind.SUCCESS, text = "Appended to $rel")),
                            changedFile = rel,
                            snapshot = snap
                        )
                    }
                }

                "grep" -> {
                    if (rest.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: grep <pattern>")))
                    } else {
                        val hits = mutableListOf<String>()
                        rootDir.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = relPathOf(f)
                            f.readLines().forEachIndexed { idx, line ->
                                if (line.contains(rest, ignoreCase = true)) {
                                    hits.add("$rel:${idx + 1}: ${line.trim()}")
                                }
                            }
                        }
                        val output = if (hits.isEmpty()) "No matches for '$rest'." else hits.take(40).joinToString("\n")
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = output)))
                    }
                }

                "rm" -> {
                    if (rest.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: rm <path>")))
                    } else if (requireConfirmForRm) {
                        SandboxCommandResult(
                            entries = listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = "Awaiting permission to delete '$rest'…")),
                            needsApprovalForRm = rest
                        )
                    } else {
                        val res = deleteConfirmed(rest)
                        res.copy(entries = listOf(echo) + res.entries)
                    }
                }

                "diff" -> SandboxCommandResult(
                    listOf(echo, TerminalEntry(kind = TerminalLineKind.DIFF, text = lastDiffText))
                )

                "undo" -> {
                    val snap = undoStack.removeLastOrNull()
                    if (snap == null) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = "Nothing to undo.")))
                    } else {
                        val target = File(rootDir, snap.relativePath)
                        if (snap.previousContent == null) {
                            target.delete()
                        } else {
                            target.parentFile?.mkdirs()
                            target.writeText(snap.previousContent)
                        }
                        lastDiffText = "Reverted: ${snap.description}"
                        SandboxCommandResult(
                            listOf(echo, TerminalEntry(kind = TerminalLineKind.SUCCESS, text = "Reverted: ${snap.description}")),
                            changedFile = snap.relativePath
                        )
                    }
                }

                "status" -> {
                    val files = listAllFiles().filter { !it.isDirectory }
                    val summary = "Sandbox: ~/kelvin_sandbox\nFiles: ${files.size} · Disk: ${totalSizeBytes()} B · Undo stack: ${undoStack.size}"
                    SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = summary)))
                }

                "ask", "/ask" -> {
                    if (rest.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: ask <instruction>")))
                    } else {
                        SandboxCommandResult(entries = listOf(echo), askAgentPrompt = rest)
                    }
                }

                else -> SandboxCommandResult(
                    listOf(
                        echo,
                        TerminalEntry(
                            kind = TerminalLineKind.ERROR,
                            text = "Unknown command '$cmd'. Type `help` or switch to Agent mode for natural language."
                        )
                    )
                )
            }
        }

    fun buildContextSummary(activeFilePath: String?): String {
        val tree = listAllFiles().take(40).joinToString("\n") {
            if (it.isDirectory) "- ${it.relativePath}/" else "- ${it.relativePath} (${it.sizeBytes} B)"
        }
        val activeSnippet = if (!activeFilePath.isNullOrBlank()) {
            val f = resolveSafe("~/$activeFilePath")
            if (f != null && f.exists() && f.isFile) {
                "\nActive file ($activeFilePath):\n```\n${f.readText().take(3500)}\n```"
            } else ""
        } else ""
        return "Sandbox files:\n$tree$activeSnippet"
    }

    /**
     * Parses simple proposed file edits formatted by the AI model as:
     * ```file:path/to/file.ext
     * ...content...
     * ```
     */
    fun parseProposedEdits(aiText: String): List<ProposedSandboxEdit> {
        val regex = Regex("```file:([^\\n]+)\\n([\\s\\S]*?)```")
        return regex.findAll(aiText).map { match ->
            val path = match.groupValues[1].trim()
            val body = match.groupValues[2]
            ProposedSandboxEdit(
                relativePath = path,
                newContent = body,
                summary = "Apply AI edit to $path (${body.lines().size} lines)"
            )
        }.toList()
    }

    private fun buildSimpleDiff(path: String, before: String?, after: String?): String = buildString {
        append("--- $path\n")
        val oldLines = before?.lines() ?: emptyList()
        val newLines = after?.lines() ?: emptyList()
        if (before == null) {
            newLines.take(12).forEach { append("+ $it\n") }
        } else if (after == null) {
            oldLines.take(12).forEach { append("- $it\n") }
        } else {
            val max = maxOf(oldLines.size, newLines.size).coerceAtMost(20)
            for (i in 0 until max) {
                val o = oldLines.getOrNull(i)
                val n = newLines.getOrNull(i)
                if (o != n) {
                    if (o != null) append("- $o\n")
                    if (n != null) append("+ $n\n")
                }
            }
        }
    }.trimEnd()

    private fun splitFirstCommand(input: String): Pair<String, String> {
        val idx = input.indexOfFirst { it.isWhitespace() }
        return if (idx == -1) input to "" else input.substring(0, idx) to input.substring(idx).trim()
    }
}
