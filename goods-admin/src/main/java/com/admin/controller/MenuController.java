package com.admin.controller;

import com.admin.common.Result;
import com.admin.entity.SysUser;
import com.admin.service.SysMenuService;
import com.admin.service.SysUserService;
import com.admin.vo.MenuVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/menu")
public class MenuController {

    @Resource
    private SysMenuService menuService;

    @Resource
    private SysUserService userService;

    /**
     * 当前登录用户可见的菜单树（按角色与授权过滤）
     */
    @GetMapping("/tree")
    public Result<List<MenuVO>> tree() {
        SysUser user = userService.getCurrentUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        return Result.success(menuService.listMenuTree(user.getId()));
    }

    /**
     * 全部启用菜单树（仅超级管理员，用于授权配置）
     */
    @GetMapping("/all")
    public Result<List<MenuVO>> all() {
        SysUser user = userService.getCurrentUser();
        if (user == null || !"ROOT".equals(user.getRole())) {
            return Result.fail("仅超级管理员可查看全部菜单");
        }
        return Result.success(menuService.listAllMenuTree());
    }
}
