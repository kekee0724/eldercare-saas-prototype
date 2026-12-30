package com.eldercare.mapper;

import com.eldercare.entity.SysUser;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface UserMapper {
    List<SysUser> list(@Param("role") String role, @Param("keyword") String keyword);
    SysUser findById(Long id);
    int insert(SysUser user);
    int update(SysUser user);
    int deleteById(Long id);
    List<SysUser> findFamilyByElder(@Param("elderUserId") Long elderUserId);
}
