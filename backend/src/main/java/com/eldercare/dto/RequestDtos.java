package com.eldercare.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class RequestDtos {
    private RequestDtos() {}

    public record UserUpsert(
            @NotBlank(message = "姓名不能为空") @Size(max = 64) String name,
            @NotBlank(message = "角色不能为空") @Pattern(regexp = "ELDER|FAMILY|CAREGIVER", message = "角色必须是 ELDER/FAMILY/CAREGIVER") String role,
            @Size(max = 32) String contactCode,
            @Size(max = 255) String address,
            @Size(max = 255) String remark) {}

    public record OrderCreate(
            @NotNull @Positive Long familyUserId,
            @NotNull @Positive Long elderUserId,
            @NotBlank @Size(max = 64) String serviceType,
            @NotBlank @Size(max = 64) String timeSlot,
            @NotBlank @Size(max = 255) String address,
            @Size(max = 255) String remark,
            @Pattern(regexp = "[A-Za-z0-9_-]{1,32}", message = "机构标识格式不正确") String tenantId) {
        public OrderCreate(Long familyUserId, Long elderUserId, String serviceType, String timeSlot,
                           String address, String remark) {
            this(familyUserId, elderUserId, serviceType, timeSlot, address, remark, null);
        }
    }

    public record OrderStatusUpdate(
            @NotBlank @Pattern(regexp = "ACCEPTED|IN_SERVICE|COMPLETED") String status,
            @Positive Long caregiverUserId) {}

    public record HealthRecordCreate(
            @NotNull @Positive Long elderUserId,
            @NotBlank @Pattern(regexp = "BLOOD_PRESSURE|HEART_RATE|BLOOD_GLUCOSE|BLOOD_OXYGEN|BODY_TEMPERATURE") String recordType,
            @Min(60) @Max(250) Integer systolic,
            @Min(40) @Max(180) Integer diastolic,
            @Min(30) @Max(220) Integer heartRate,
            @DecimalMin("1.0") @DecimalMax("30.0") BigDecimal glucoseValue,
            @Pattern(regexp = "FASTING|POSTPRANDIAL") String glucoseContext,
            @Min(50) @Max(100) Integer spo2,
            @DecimalMin("34.0") @DecimalMax("43.0") BigDecimal temperature,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime measuredAt,
            @Size(max = 32) String source) {}

    public record AppointmentCreate(
            @NotBlank @Size(max = 80) String requestKey,
            @NotNull @Positive Long elderUserId,
            @NotNull @Positive Long familyUserId,
            @NotBlank @Size(max = 64) String serviceType,
            @NotNull LocalDate serviceDate,
            @NotBlank @Size(max = 64) String timeSlot,
            @NotBlank @Size(max = 255) String address,
            @Size(max = 255) String remark) {}

    public record TaskRecordSubmit(
            @NotBlank @Size(max = 500) String serviceNote,
            @Min(60) @Max(250) Integer systolic,
            @Min(40) @Max(180) Integer diastolic,
            @Min(30) @Max(220) Integer heartRate,
            @DecimalMin("1.0") @DecimalMax("30.0") BigDecimal glucoseValue) {}

    public record VoiceQuery(
            @NotBlank(message = "语音识别文本不能为空") @Size(max = 500) String text,
            @Positive Long elderUserId,
            @Pattern(regexp = "auto|rule|deepseek", message = "mode 必须是 auto/rule/deepseek") String mode) {}

    public record FamilyCallCreate(
            @NotNull @Positive Long elderUserId,
            @NotNull @Positive Long contactId) {}

    public record IotHeartbeat(
            @NotBlank @Size(max = 64) String deviceId,
            @NotNull @Positive Long elderUserId,
            @Size(max = 32) String deviceType,
            @Size(max = 64) String model) {}

    public record IotReading(
            @NotBlank @Size(max = 64) String deviceId,
            @NotNull @Positive Long elderUserId,
            @Pattern(regexp = "BLOOD_PRESSURE|HEART_RATE|BLOOD_GLUCOSE|BLOOD_OXYGEN|BODY_TEMPERATURE") String recordType,
            @Min(60) @Max(250) Integer systolic,
            @Min(40) @Max(180) Integer diastolic,
            @Min(30) @Max(220) Integer heartRate,
            @DecimalMin("1.0") @DecimalMax("30.0") BigDecimal glucoseValue,
            @Pattern(regexp = "FASTING|POSTPRANDIAL") String glucoseContext,
            @Min(50) @Max(100) Integer spo2,
            @DecimalMin("34.0") @DecimalMax("43.0") BigDecimal temperature,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime measuredAt,
            @Pattern(regexp = "HTTP|MQTT", message = "protocol 必须是 HTTP 或 MQTT") String protocol,
            @Size(max = 64) String model,
            @Size(max = 128) String requestId) {}
}
