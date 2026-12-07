package com.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户菜单授权（ROOT 给后台用户授予可见菜单）
 */
@Data
@TableName("sys_user_menu")
public class SysUserMenu {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long menuId;

    private LocalDateTime createTime;
}
