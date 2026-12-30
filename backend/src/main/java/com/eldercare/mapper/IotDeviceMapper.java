package com.eldercare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.entity.IotDevice;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface IotDeviceMapper extends BaseMapper<IotDevice> {
    int upsertHeartbeat(@Param("deviceId") String deviceId,
                        @Param("elderUserId") Long elderUserId,
                        @Param("deviceType") String deviceType,
                        @Param("model") String model,
                        @Param("lastHeartbeatAt") LocalDateTime lastHeartbeatAt);
    List<IotDevice> list();
    IotDevice findById(@Param("deviceId") String deviceId);
}
