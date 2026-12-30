package com.eldercare.service;

import com.eldercare.common.BusinessException;
import com.eldercare.dto.RequestDtos;
import com.eldercare.entity.SysUser;
import com.eldercare.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class UserService {
    private static final Set<String> ROLES = Set.of("ELDER", "FAMILY", "CAREGIVER");
    private final UserMapper userMapper;

    public UserService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public List<SysUser> list(String role, String keyword) {
        if (role != null && !role.isBlank() && !ROLES.contains(role)) {
            throw BusinessException.badRequest("无效角色");
        }
        return userMapper.list(role, keyword);
    }

    public SysUser get(Long id) {
        // MyBatis-Plus BaseMapper 通用查询（自动带 tenant_id 行级过滤）
        SysUser user = userMapper.selectById(id);
        if (user == null) throw BusinessException.notFound("用户不存在: " + id);
        return user;
    }

    public SysUser requireRole(Long id, String expectedRole) {
        SysUser user = get(id);
        if (!expectedRole.equals(user.getRole())) {
            throw BusinessException.badRequest("用户 " + id + " 角色不是 " + expectedRole);
        }
        return user;
    }

    @Transactional
    public SysUser create(RequestDtos.UserUpsert req) {
        SysUser user = new SysUser();
        apply(user, req);
        user.setTenantId(com.eldercare.config.TenantContext.get());
        userMapper.insert(user);
        return user;
    }

    @Transactional
    public SysUser update(Long id, RequestDtos.UserUpsert req) {
        get(id);
        SysUser user = new SysUser();
        user.setId(id);
        apply(user, req);
        userMapper.update(user);
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        get(id);
        userMapper.deleteById(id);
    }

    private void apply(SysUser user, RequestDtos.UserUpsert req) {
        user.setName(req.name().trim());
        user.setRole(req.role());
        user.setContactCode(req.contactCode());
        user.setAddress(req.address());
        user.setRemark(req.remark());
    }
}
