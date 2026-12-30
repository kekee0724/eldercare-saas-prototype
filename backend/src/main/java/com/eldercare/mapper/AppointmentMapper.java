package com.eldercare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.entity.Appointment;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface AppointmentMapper extends BaseMapper<Appointment> {
    List<Appointment> list(@Param("elderUserId") Long elderUserId);
    Appointment findById(Long id);
    int insert(Appointment appointment);
    int deleteById(Long id);
}
