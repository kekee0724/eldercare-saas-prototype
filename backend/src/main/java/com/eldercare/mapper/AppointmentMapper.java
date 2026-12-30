package com.eldercare.mapper;

import com.eldercare.entity.Appointment;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface AppointmentMapper {
    List<Appointment> list(@Param("elderUserId") Long elderUserId);
    Appointment findById(Long id);
    int insert(Appointment appointment);
    int deleteById(Long id);
}
