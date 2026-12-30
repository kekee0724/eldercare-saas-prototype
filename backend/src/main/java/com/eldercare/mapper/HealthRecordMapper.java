package com.eldercare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.entity.HealthRecord;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface HealthRecordMapper extends BaseMapper<HealthRecord> {
    List<HealthRecord> list(@Param("elderUserId") Long elderUserId,
                            @Param("recordType") String recordType,
                            @Param("limit") Integer limit);
    HealthRecord findLatest(@Param("elderUserId") Long elderUserId,
                            @Param("recordType") String recordType);
    int insert(HealthRecord record);
}
