package com.lings.venera.desktop

import com.lings.venera.platform.AppPaths
import okio.Path.Companion.toOkioPath
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import kotlin.concurrent.thread
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.div
import kotlin.io.path.writeBytes
import kotlin.system.exitProcess

/**
 * The release build's AOT training run (`aot` in desktopApp/build.gradle.kts) starts the packaged app
 * with [TRAINING_RUN_PROPERTY]. The app then works on throwaway data, walks through its main pages and
 * exits; the JVM stores the classes it loaded and the methods it profiled in the cache shipped with the
 * app. Setting the property on an installed app replays the same walk and reports the same timings.
 */
internal class AotTrainingRun private constructor(
    private val root: Path,
) {
    val paths = AppPaths(dataDirectory = (root / "data").toOkioPath(), cacheDirectory = (root / "cache").toOkioPath())
    val sampleComicDirectory = (root / "sample-comic").toOkioPath()

    fun report(message: String) {
        println("[AOT training] $message")
    }

    fun reportStartup() {
        val started =
            ProcessHandle
                .current()
                .info()
                .startInstant()
                .orElse(null) ?: return
        report("Process start to first page: ${Duration.between(started, Instant.now()).toMillis()} ms")
    }

    fun fail(throwable: Throwable): Nothing {
        System.err.println("[AOT training] The page walk failed")
        throwable.printStackTrace()
        System.err.flush()
        exitProcess(1)
    }

    companion object {
        @OptIn(ExperimentalPathApi::class)
        fun startIfRequested(): AotTrainingRun? {
            if (System.getProperty(TRAINING_RUN_PROPERTY) != "true") return null
            val root = Path.of(System.getProperty("java.io.tmpdir"), "venera-aot-training")
            root.deleteRecursively()
            writeSampleComic(root / "sample-comic")
            // A hung walk must fail the build instead of blocking it.
            thread(isDaemon = true, name = "AOT training watchdog") {
                Thread.sleep(TRAINING_TIMEOUT.toMillis())
                System.err.println("[AOT training] Timed out after $TRAINING_TIMEOUT")
                System.err.flush()
                Runtime.getRuntime().halt(1)
            }
            return AotTrainingRun(root)
        }

        private fun writeSampleComic(directory: Path) {
            Files.createDirectories(directory)
            SAMPLE_PAGE_COLORS.forEachIndexed { index, color ->
                Surface.makeRasterN32Premul(SAMPLE_PAGE_WIDTH, SAMPLE_PAGE_HEIGHT).use { surface ->
                    surface.canvas.clear(color)
                    Paint().use { paint ->
                        paint.color = 0xFFF5F5F5.toInt()
                        surface.canvas.drawCircle(
                            SAMPLE_PAGE_WIDTH / 2F,
                            SAMPLE_PAGE_HEIGHT / 2F,
                            SAMPLE_PAGE_WIDTH / 3F,
                            paint,
                        )
                    }
                    surface.makeImageSnapshot().use { image ->
                        val data =
                            image.encodeToData(EncodedImageFormat.JPEG, 90)
                                ?: error("Could not encode a sample comic page")
                        data.use { (directory / "%02d.jpg".format(index + 1)).writeBytes(it.bytes) }
                    }
                }
            }
        }
    }
}

private const val TRAINING_RUN_PROPERTY = "compose.aot.training-run"
private val TRAINING_TIMEOUT: Duration = Duration.ofMinutes(5)
private const val SAMPLE_PAGE_WIDTH = 1_200
private const val SAMPLE_PAGE_HEIGHT = 1_700
private val SAMPLE_PAGE_COLORS =
    intArrayOf(0xFF3E6FB0.toInt(), 0xFFB0503E.toInt(), 0xFF4E9A5B.toInt(), 0xFF8E4EC6.toInt())
