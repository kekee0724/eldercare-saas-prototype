package com.eldercare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.entity.ServiceOrder;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ServiceOrderMapper extends BaseMapper<ServiceOrder> {
    List<ServiceOrder> list(@Param("status") String status, @Param("elderUserId") Long elderUserId);
    ServiceOrder findById(Long id);
    int insert(ServiceOrder order);
    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("caregiverUserId") Long caregiverUserId);
    int updateCaregiver(@Param("id") Long id, @Param("caregiverUserId") Long caregiverUserId);
}
