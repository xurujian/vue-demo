package com.admin.dto;

import lombok.Data;

import java.util.List;

/**
 * ROOT 授予用户后台菜单权限
 */
@Data
public class GrantMenuDTO {

    private Long userId;

    /** ADMIN-后台用户 USER-普通用户 */
    private String role;

    /** 授权菜单ID集合（role=USER 时忽略） */
    private List<Long> menuIds;
}
