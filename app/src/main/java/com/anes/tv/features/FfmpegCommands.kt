package com.anes.tv.features

/** Argument builders for common FFmpeg jobs. Paths are passed as individual ProcessBuilder args. */
object FfmpegCommands {
    fun probe(input: String) = listOf("-hide_banner", "-i", input)
    fun convert(input: String, output: String) = listOf("-y", "-i", input, "-c", "copy", output)
    fun extractAudio(input: String, output: String) = listOf("-y", "-i", input, "-vn", "-c:a", "aac", "-b:a", "192k", output)
    fun convertSubtitle(input: String, output: String) = listOf("-y", "-i", input, output)
    fun trim(input: String, output: String, startSeconds: Long, durationSeconds: Long): List<String> {
        require(startSeconds >= 0 && durationSeconds > 0)
        return listOf("-y", "-ss", startSeconds.toString(), "-i", input, "-t", durationSeconds.toString(), "-c", "copy", output)
    }
    fun record(input: String, output: String, durationSeconds: Long) = listOf("-y", "-i", input, "-t", durationSeconds.coerceAtLeast(1).toString(), "-c", "copy", output)
}
