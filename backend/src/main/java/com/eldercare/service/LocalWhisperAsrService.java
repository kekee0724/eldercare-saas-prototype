package com.eldercare.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * 本地 whisper.cpp 服务端转写：音频只落本机临时文件，转写后立即删除，不出机器、不产生云费用。
 * 通过 app.asr.* / ASR_* 环境变量启用；二进制或模型缺失时诚实返回不可用。
 * 支持 WAV 直转；m4a/aac 等非 WAV 在 macOS 用 afconvert、其他环境用 ffmpeg 转 16kHz 单声道 WAV。
 */
@Service
@ConditionalOnProperty(prefix = "app.asr", name = "enabled", havingValue = "true")
public class LocalWhisperAsrService implements VoiceAsrService {
    private static final Logger log = LoggerFactory.getLogger(LocalWhisperAsrService.class);

    private final Path binary;
    private final Path model;
    private final String language;
    private final String prompt;
    private final int threads;
    private final long timeoutSeconds;
    /** 串行转写，避免并发请求抢占 Metal/CPU 导致全部超时。 */
    private final Semaphore gate = new Semaphore(1, true);

    public LocalWhisperAsrService(
            @Value("${app.asr.binary:whisper-cli}") String binary,
            @Value("${app.asr.model:}") String model,
            @Value("${app.asr.language:zh}") String language,
            @Value("${app.asr.prompt:}") String prompt,
            @Value("${app.asr.threads:4}") int threads,
            @Value("${app.asr.timeout-seconds:60}") long timeoutSeconds) {
        this.binary = resolveExecutable(binary);
        this.model = (model == null || model.isBlank()) ? null : Path.of(model);
        this.language = (language == null || language.isBlank()) ? "zh" : language;
        this.prompt = prompt == null ? "" : prompt;
        this.threads = Math.max(1, Math.min(threads, 16));
        this.timeoutSeconds = Math.max(5, timeoutSeconds);
    }

    private static Path resolveExecutable(String name) {
        if (name == null || name.isBlank()) return null;
        Path direct = Path.of(name);
        if (direct.getNameCount() > 1) return Files.isExecutable(direct) ? direct : null;
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(":")) {
                if (dir.isBlank()) continue;
                Path candidate = Path.of(dir, name);
                if (Files.isExecutable(candidate)) return candidate;
            }
        }
        for (String dir : List.of("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin")) {
            Path candidate = Path.of(dir, name);
            if (Files.isExecutable(candidate)) return candidate;
        }
        return null;
    }

    @Override
    public boolean isAvailable() {
        return binary != null && model != null && Files.isReadable(model);
    }

    @Override
    public String transcribe(byte[] audio, String contentType) {
        if (!isAvailable() || audio == null || audio.length == 0) return null;
        boolean acquired = false;
        Path dir = null;
        try {
            acquired = gate.tryAcquire(timeoutSeconds, TimeUnit.SECONDS);
            if (!acquired) {
                log.warn("ASR busy: queue wait timed out");
                return null;
            }
            dir = Files.createTempDirectory("eldercare-asr-");
            Path wav = toWav(audio, contentType, dir);
            if (wav == null) return null;
            List<String> cmd = new ArrayList<>(List.of(
                    binary.toString(), "-m", model.toString(), "-f", wav.toString(),
                    "-l", language, "-nt", "-np", "-t", String.valueOf(threads), "-sns"));
            if (!prompt.isBlank()) {
                cmd.add("--prompt");
                cmd.add(prompt);
            }
            String out = run(cmd, dir.resolve("whisper.err"), timeoutSeconds);
            if (out == null) return null;
            String text = out.replaceAll("\\s+", " ").trim();
            return text.isEmpty() ? null : text;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException e) {
            log.warn("ASR failed: {}", e.getClass().getSimpleName());
            return null;
        } finally {
            if (acquired) gate.release();
            deleteQuietly(dir);
        }
    }

    private Path toWav(byte[] audio, String contentType, Path dir) throws IOException {
        if (isWav(audio)) {
            Path wav = dir.resolve("input.wav");
            Files.write(wav, audio);
            return wav;
        }
        String ext = extensionFor(contentType);
        Path input = dir.resolve("input" + ext);
        Files.write(input, audio);
        Path wav = dir.resolve("input.wav");
        Path afconvert = resolveExecutable("afconvert");
        if (afconvert != null) {
            String out = run(List.of(afconvert.toString(), "-f", "WAVE", "-d", "LEI16@16000",
                    "-c", "1", input.toString(), wav.toString()), dir.resolve("convert.err"), 30);
            if (out != null && Files.isRegularFile(wav) && Files.size(wav) > 44) return wav;
        }
        Path ffmpeg = resolveExecutable("ffmpeg");
        if (ffmpeg != null) {
            String out = run(List.of(ffmpeg.toString(), "-y", "-i", input.toString(),
                    "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", wav.toString()),
                    dir.resolve("convert.err"), 30);
            if (out != null && Files.isRegularFile(wav) && Files.size(wav) > 44) return wav;
        }
        log.warn("ASR unsupported audio format: {}", contentType);
        return null;
    }

    static boolean isWav(byte[] audio) {
        return audio.length > 12
                && audio[0] == 'R' && audio[1] == 'I' && audio[2] == 'F' && audio[3] == 'F'
                && audio[8] == 'W' && audio[9] == 'A' && audio[10] == 'V' && audio[11] == 'E';
    }

    private static String extensionFor(String contentType) {
        if (contentType == null) return ".m4a";
        String ct = contentType.toLowerCase();
        if (ct.contains("mp4") || ct.contains("m4a") || ct.contains("aac")) return ".m4a";
        if (ct.contains("mpeg") || ct.contains("mp3")) return ".mp3";
        if (ct.contains("ogg")) return ".ogg";
        if (ct.contains("flac")) return ".flac";
        if (ct.contains("webm")) return ".webm";
        return ".m4a";
    }

    /** 返回 stdout；非零退出/超时返回 null。stderr 落临时文件避免管道阻塞且不回显给客户端。 */
    private String run(List<String> cmd, Path errFile, long timeout) {
        Process process = null;
        try {
            Path outFile = errFile.resolveSibling(errFile.getFileName() + ".out");
            process = new ProcessBuilder(cmd)
                    .redirectError(errFile.toFile())
                    .redirectOutput(outFile.toFile())
                    .start();
            if (!process.waitFor(timeout, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                log.warn("ASR process timed out: {}", cmd.get(0));
                return null;
            }
            if (process.exitValue() != 0) {
                log.warn("ASR process exit={} cmd={}", process.exitValue(), cmd.get(0));
                return null;
            }
            return Files.readString(outFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("ASR process start failed: {}", e.getClass().getSimpleName());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) process.destroyForcibly();
            return null;
        }
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) return;
        try (var stream = Files.walk(dir)) {
            stream.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) {}
            });
        } catch (IOException ignored) {
        }
    }
}
