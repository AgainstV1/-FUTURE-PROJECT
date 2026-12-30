package com.example.data.sandbox

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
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
    val askAgentPrompt: String? = null
)

/**
 * A real shell inside the app's private storage.
 *
 * Every command that is not a Kelvin built-in (`help`, `tree`, `status`, `diff`,
 * `undo`, `ask`, `clear`) is executed by `/system/bin/sh -c <command>` with the
 * current directory set to `filesDir/kelvin_sandbox`. That is the device's real
 * shell (Android's toybox utilities: ls, cat, grep, sed, awk, find, …), running as
 * the app's own UID — not a simulator.
 *
 * Limits that come from Android, not from this code:
 *  - the process runs as the app's UID, so it can only read/write app-owned storage
 *    (no `/sdcard` outside the app's folders, no root);
 *  - there is no PTY, so full-screen interactive programs (vim, top, less, a REPL
 *    waiting on a TTY) cannot drive the screen — use non-interactive forms;
 *  - each command is a fresh shell: `cd` is handled by this class so it persists.
 */
class SandboxEngine(context: Context) {
    val rootDir: File = File(context.applicationContext.filesDir, "kelvin_sandbox").apply {
        mkdirs()
    }
    var currentDir: File = rootDir
        private set

    private val undoStack = ArrayDeque<Map<String, ByteArray>>()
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

                This is a real shell in the app's private storage.
                Try: ls, cat hello.py, grep Kelvin, echo hi > note.txt, python3 (if installed).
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
        val candidate = if (pathArg.trim().startsWith("~/") || pathArg.trim().startsWith("/")) {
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
        pushUndoSnapshot()
        target.writeText(content)
        val snap = SandboxSnapshot(
            relativePath = relPathOf(target),
            previousContent = prev,
            description = if (prev == null) "Created ${relPathOf(target)}" else "Updated ${relPathOf(target)}"
        )
        lastDiffText = "written: ${snap.relativePath}"
        snap
    }

    suspend fun execute(rawInput: String, requireConfirmForRm: Boolean = false): SandboxCommandResult =
        withContext(Dispatchers.IO) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return@withContext SandboxCommandResult(emptyList())

            val echo = TerminalEntry(kind = TerminalLineKind.COMMAND, text = "${relativeCwd()} $ $trimmed")
            val head = trimmed.substringBefore(' ').lowercase()

            when (head) {
                "clear", "cls" -> return@withContext SandboxCommandResult(emptyList(), clearBuffer = true)
                "help" -> return@withContext SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = HELP_TEXT)))
                "tree" -> return@withContext SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = treeText())))
                "status" -> return@withContext SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.OUTPUT, text = statusText())))
                "diff" -> return@withContext SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.DIFF, text = lastDiffText)))
                "undo" -> return@withContext SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.SUCCESS, text = undo())))
                "ask", "/ask" -> {
                    val prompt = trimmed.substringAfter(' ').trim()
                    return@withContext if (prompt.isBlank()) {
                        SandboxCommandResult(listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "Usage: ask <instruction>")))
                    } else {
                        SandboxCommandResult(listOf(echo), askAgentPrompt = prompt)
                    }
                }
            }

            // `cd` persists for following commands; a shell would forget it on exit.
            var command = trimmed
            if (head == "cd") {
                val after = trimmed.removePrefix("cd").trim()
                val dirArg = after.substringBefore("&&").trim().ifBlank { "~" }
                val target = resolveSafe(dirArg)
                if (target == null || !target.isDirectory) {
                    return@withContext SandboxCommandResult(
                        listOf(echo, TerminalEntry(kind = TerminalLineKind.ERROR, text = "cd: no such directory: $dirArg"))
                    )
                }
                currentDir = target
                val rest = if (after.contains("&&")) after.substringAfter("&&").trim() else ""
                if (rest.isEmpty()) return@withContext SandboxCommandResult(listOf(echo))
                command = rest
            }

            val before = captureWorkspace()
            if (before != null) pushUndo(before)

            val result = runShell(command)

            val entries = mutableListOf(echo)
            if (result.output.isNotBlank()) entries.add(TerminalEntry(kind = TerminalLineKind.OUTPUT, text = result.output))
            if (result.error.isNotBlank()) entries.add(TerminalEntry(kind = TerminalLineKind.ERROR, text = result.error))
            if (result.timedOut) {
                entries.add(TerminalEntry(kind = TerminalLineKind.ERROR, text = "Timed out after ${TIMEOUT_MS / 1000}s — stopped."))
            } else if (result.exitCode != 0 && result.error.isBlank()) {
                entries.add(TerminalEntry(kind = TerminalLineKind.ERROR, text = "exit ${result.exitCode}"))
            }
            val changes = diffSummary(before)
            if (changes.isNotBlank()) lastDiffText = changes
            SandboxCommandResult(entries = entries)
        }

    private suspend fun runShell(command: String): ShellResult = withContext(Dispatchers.IO) {
        val tmpDir = File(rootDir, ".tmp").apply { mkdirs() }
        val builder = ProcessBuilder("/system/bin/sh", "-c", command)
        builder.directory(currentDir)
        builder.environment().apply {
            put("HOME", rootDir.absolutePath)
            put("PWD", currentDir.absolutePath)
            put("TMPDIR", tmpDir.absolutePath)
            put("PATH", "/system/bin:/system/xbin:/vendor/bin:/product/bin")
            put("TERM", "dumb")
            put("LANG", "C.UTF-8")
        }

        val process = runCatching { builder.start() }.getOrElse { e ->
            return@withContext ShellResult("", e.localizedMessage ?: "Could not start /system/bin/sh", 127, false)
        }

        val out = StringBuilder()
        val err = StringBuilder()
        val outThread = Thread { drain(process.inputStream, out) }.apply { isDaemon = true; start() }
        val errThread = Thread { drain(process.errorStream, err) }.apply { isDaemon = true; start() }
        val waiter = Thread { runCatching { process.waitFor() } }.apply { isDaemon = true; start() }

        waiter.join(TIMEOUT_MS)
        val finished = !waiter.isAlive
        if (!finished) {
            if (android.os.Build.VERSION.SDK_INT >= 26) process.destroyForcibly() else process.destroy()
        }
        outThread.join(1500)
        errThread.join(1500)

        ShellResult(
            output = out.toString().trimEnd(),
            error = err.toString().trimEnd(),
            exitCode = if (finished) runCatching { process.exitValue() }.getOrDefault(-1) else -1,
            timedOut = !finished
        )
    }

    private fun drain(input: InputStream, sink: StringBuilder) {
        runCatching {
            input.bufferedReader().use { reader ->
                val buffer = CharArray(4096)
                var total = 0
                while (true) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    if (total >= MAX_OUTPUT_CHARS) continue
                    val take = minOf(read, MAX_OUTPUT_CHARS - total)
                    sink.append(buffer, 0, take)
                    total += take
                }
                if (total >= MAX_OUTPUT_CHARS) sink.append("\n… output truncated")
            }
        }
    }

    private fun captureWorkspace(): Map<String, ByteArray>? {
        val files = rootDir.walkTopDown().filter { it.isFile && !it.name.startsWith(".tmp") }.toList()
        if (files.sumOf { it.length() } > MAX_UNDO_BYTES) return null
        return files.associate { relPathOf(it) to it.readBytes() }
    }

    private fun pushUndo(snapshot: Map<String, ByteArray>) {
        undoStack.addLast(snapshot)
        while (undoStack.size > MAX_UNDO_DEPTH) undoStack.removeFirst()
    }

    private fun pushUndoSnapshot() {
        captureWorkspace()?.let { pushUndo(it) }
    }

    private fun restoreWorkspace(snapshot: Map<String, ByteArray>) {
        rootDir.walkTopDown().filter { it.isFile }.toList().forEach { file ->
            if (!snapshot.containsKey(relPathOf(file))) file.delete()
        }
        snapshot.forEach { (rel, bytes) ->
            val file = File(rootDir, rel)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun undo(): String {
        val snapshot = undoStack.removeLastOrNull() ?: return "Nothing to undo."
        restoreWorkspace(snapshot)
        lastDiffText = "Reverted the last change."
        return "Reverted the last change."
    }

    private fun diffSummary(before: Map<String, ByteArray>?): String {
        if (before == null) return ""
        val after = captureWorkspace() ?: return ""
        val added = after.keys - before.keys
        val removed = before.keys - after.keys
        val modified = after.keys.filter { key -> before[key]?.contentEquals(after[key]) == false }
        if (added.isEmpty() && removed.isEmpty() && modified.isEmpty()) return ""
        return buildString {
            if (modified.isNotEmpty()) append("modified: ${modified.joinToString(", ")}\n")
            if (added.isNotEmpty()) append("added: ${added.joinToString(", ")}\n")
            if (removed.isNotEmpty()) append("deleted: ${removed.joinToString(", ")}\n")
        }.trimEnd()
    }

    private fun treeText(): String {
        val files = listAllFiles()
        if (files.isEmpty()) return "(empty workspace)"
        return "~\n" + files.joinToString("\n") { item ->
            val depth = item.relativePath.count { it == File.separatorChar }
            val indent = "  ".repeat(depth) + "├─ "
            if (item.isDirectory) "$indent${item.name}/" else "$indent${item.name} (${item.sizeBytes} B)"
        }
    }

    private fun statusText(): String {
        val files = listAllFiles().filter { !it.isDirectory }
        return "workspace ~/kelvin_sandbox · ${files.size} files · ${totalSizeBytes()} B · undo steps: ${undoStack.size}"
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

    private data class ShellResult(
        val output: String,
        val error: String,
        val exitCode: Int,
        val timedOut: Boolean
    )

    companion object {
        private const val TIMEOUT_MS = 60_000L
        private const val MAX_OUTPUT_CHARS = 200_000
        private const val MAX_UNDO_BYTES = 2_000_000L
        private const val MAX_UNDO_DEPTH = 30

        private val HELP_TEXT = """
            Kelvin Code runs a real shell (/system/bin/sh) in ~/kelvin_sandbox.
            Built-ins:  help · clear · tree · status · diff · undo · ask <prompt>
            Anything else is a shell command: ls, cat, echo hi > a.txt, grep -r x .,
            sed, awk, find, wc, mkdir, rm, cp, mv, pipes and redirects all work.
            Limits: app UID only (no /sdcard, no root), no PTY (no vim/top/REPL).
        """.trimIndent()
    }
}
