package com.eldercare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.entity.CareTask;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CareTaskMapper extends BaseMapper<CareTask> {
    List<CareTask> list(@Param("caregiverUserId") Long caregiverUserId, @Param("status") String status);
    CareTask findById(Long id);
    int insert(CareTask task);
    int accept(@Param("id") Long id);
    int complete(@Param("id") Long id,
                 @Param("serviceNote") String serviceNote,
                 @Param("systolic") Integer systolic,
                 @Param("diastolic") Integer diastolic,
                 @Param("heartRate") Integer heartRate,
                 @Param("glucoseValue") java.math.BigDecimal glucoseValue);
}
