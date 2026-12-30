package com.eldercare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.entity.Notification;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface NotificationMapper extends BaseMapper<Notification> {
    int insert(Notification notification);
    List<Notification> list(@Param("familyUserId") Long familyUserId, @Param("limit") Integer limit);
    int markRead(@Param("id") Long id, @Param("familyUserId") Long familyUserId);
}
