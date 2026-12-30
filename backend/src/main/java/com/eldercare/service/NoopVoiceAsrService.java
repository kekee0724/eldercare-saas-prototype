package com.eldercare.service;

import org.springframework.stereotype.Service;

/**
 * 未接入 ASR 时的诚实实现：不接收、不存储音频内容，不生成假转写文本。
 * 前端据此明确提示「当前设备不支持语音识别，可打字输入」，并引导文字查询。
 */
@Service
public class NoopVoiceAsrService implements VoiceAsrService {
    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public String transcribe(byte[] audio, String contentType) {
        return null;
    }
}
