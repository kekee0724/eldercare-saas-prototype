package com.eldercare.service;

/**
 * 录音转写服务抽象。
 * 当前演示环境未接入外部 ASR 服务，由 NoopVoiceAsrService 诚实返回不可用；
 * 后续接入真实 ASR 时只需提供新的实现，不改动 Controller 与前端契约。
 */
public interface VoiceAsrService {
    boolean isAvailable();

    /** 返回识别文本；无法识别时返回 null，绝不伪造转写结果。 */
    String transcribe(byte[] audio, String contentType);
}
