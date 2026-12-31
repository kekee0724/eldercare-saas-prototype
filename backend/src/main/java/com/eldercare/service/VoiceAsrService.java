package com.eldercare.service;

/**
 * 录音转写服务抽象。
 * 演示环境可启用本地 whisper.cpp（LocalWhisperAsrService，音频不出机器）；
 * 未启用时由 NoopVoiceAsrService 诚实返回不可用，不改动 Controller 与前端契约。
 */
public interface VoiceAsrService {
    boolean isAvailable();

    /** 返回识别文本；无法识别时返回 null，绝不伪造转写结果。 */
    String transcribe(byte[] audio, String contentType);
}
