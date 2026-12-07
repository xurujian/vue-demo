package com.admin.service;

import com.admin.entity.SysUser;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysUserService extends IService<SysUser> {

    /**
     * 当前登录用户（由 JWT 过滤器写入 SecurityContext 的用户ID 查询）
     */
    SysUser getCurrentUser();
}
