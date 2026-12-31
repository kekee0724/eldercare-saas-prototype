package com.eldercare.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LocalWhisperAsrServiceTest {
    @TempDir Path tmp;

    @Test
    void unavailableWhenModelMissing() {
        var svc = new LocalWhisperAsrService("whisper-cli", tmp.resolve("no.bin").toString(), "zh", "", 4, 10);
        assertFalse(svc.isAvailable());
        assertNull(svc.transcribe(new byte[]{1, 2, 3}, "audio/wav"));
    }

    @Test
    void transcribesWavViaBinaryAndTrims() throws Exception {
        Path model = tmp.resolve("model.bin");
        Files.write(model, new byte[]{1});
        Path fake = tmp.resolve("whisper-cli");
        Files.writeString(fake, "#!/bin/sh\necho ' 帮我查一下上次量的血压。 '\n");
        assertTrue(fake.toFile().setExecutable(true));
        var svc = new LocalWhisperAsrService(fake.toString(), model.toString(), "zh", "血压", 4, 10);
        assertTrue(svc.isAvailable());
        byte[] wav = new byte[64];
        System.arraycopy("RIFF".getBytes(), 0, wav, 0, 4);
        System.arraycopy("WAVE".getBytes(), 0, wav, 8, 4);
        assertEquals("帮我查一下上次量的血压。", svc.transcribe(wav, "audio/wav"));
    }

    @Test
    void wavDetection() {
        byte[] wav = new byte[16];
        System.arraycopy("RIFF".getBytes(), 0, wav, 0, 4);
        System.arraycopy("WAVE".getBytes(), 0, wav, 8, 4);
        assertTrue(LocalWhisperAsrService.isWav(wav));
        assertFalse(LocalWhisperAsrService.isWav(new byte[16]));
    }
}
