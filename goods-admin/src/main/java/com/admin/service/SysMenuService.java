package com.admin.service;

import com.admin.entity.SysMenu;
import com.admin.vo.MenuVO;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface SysMenuService extends IService<SysMenu> {

    /**
     * 当前用户可见的菜单树：
     * ROOT-全部菜单 ADMIN-授权菜单（含上级目录） USER-下单相关菜单
     */
    List<MenuVO> listMenuTree(Long userId);

    /**
     * 全部启用菜单树（仅 ROOT 用于授权配置）
     */
    List<MenuVO> listAllMenuTree();
}
