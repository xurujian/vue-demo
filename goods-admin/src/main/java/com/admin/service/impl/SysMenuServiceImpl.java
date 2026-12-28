package com.admin.service.impl;

import com.admin.entity.SysMenu;
import com.admin.entity.SysUser;
import com.admin.entity.SysUserMenu;
import com.admin.mapper.SysMenuMapper;
import com.admin.mapper.SysUserMenuMapper;
import com.admin.service.SysMenuService;
import com.admin.service.SysUserService;
import com.admin.vo.MenuVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SysMenuServiceImpl extends ServiceImpl<SysMenuMapper, SysMenu> implements SysMenuService {

    private static final String ROLE_ROOT = "ROOT";
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_USER = "USER";
    private static final long DASHBOARD_MENU_ID = 12L;
    private static final String ORDER_ROOT_PATH = "/order";
    private static final String GAME_ROOT_PATH = "/jiping";
    private static final String FIGHT_GAME_ROOT_PATH = "/game";

    @Resource
    private SysUserService userService;

    @Resource
    private SysUserMenuMapper userMenuMapper;

    @Override
    public List<MenuVO> listMenuTree(Long userId) {
        List<SysMenu> menus = enabledMenus();
        SysUser user = userId == null ? null : userService.getById(userId);
        String role = user == null || user.getRole() == null ? ROLE_USER : user.getRole();

        if (ROLE_ROOT.equals(role)) {
            // 超级管理员：全部菜单
            return buildTree(menus);
        }
        if (ROLE_ADMIN.equals(role)) {
            // 后台用户：授权菜单 + 默认首页 + 自动补齐上级目录
            Set<Long> granted = userMenuMapper.selectList(
                            Wrappers.<SysUserMenu>lambdaQuery().eq(SysUserMenu::getUserId, userId))
                    .stream().map(SysUserMenu::getMenuId).collect(Collectors.toSet());
            granted.add(DASHBOARD_MENU_ID);
            Set<Long> visible = includeAncestors(menus, granted);
            return buildTree(menus.stream()
                    .filter(menu -> visible.contains(menu.getId()))
                    .collect(Collectors.toList()));
        }
        // 普通用户：只看下单相关与休闲游戏菜单
        return buildTree(menus.stream()
                .filter(menu -> menu.getPath() != null
                        && (ORDER_ROOT_PATH.equals(menu.getPath())
                        || menu.getPath().startsWith(ORDER_ROOT_PATH + "/")
                        || GAME_ROOT_PATH.equals(menu.getPath())
                        || menu.getPath().startsWith(GAME_ROOT_PATH + "/")
                        || FIGHT_GAME_ROOT_PATH.equals(menu.getPath())
                        || menu.getPath().startsWith(FIGHT_GAME_ROOT_PATH + "/")))
                .collect(Collectors.toList()));
    }

    @Override
    public List<MenuVO> listAllMenuTree() {
        return buildTree(enabledMenus());
    }

    private List<SysMenu> enabledMenus() {
        return lambdaQuery()
                .eq(SysMenu::getStatus, 1)
                .orderByAsc(SysMenu::getSort)
                .list();
    }

    /**
     * 已授权菜单补齐上级目录，避免子菜单因父目录未授权而无法展示
     */
    private Set<Long> includeAncestors(List<SysMenu> menus, Set<Long> granted) {
        Map<Long, SysMenu> menuById = menus.stream().collect(Collectors.toMap(SysMenu::getId, menu -> menu));
        Set<Long> visible = new HashSet<>(granted);
        for (Long id : granted) {
            SysMenu current = menuById.get(id);
            while (current != null && current.getParentId() != null && current.getParentId() != 0L) {
                visible.add(current.getParentId());
                current = menuById.get(current.getParentId());
            }
        }
        return visible;
    }

    private List<MenuVO> buildTree(List<SysMenu> menus) {
        Map<Long, List<SysMenu>> childrenMap = menus.stream()
                .filter(menu -> menu.getParentId() != null && menu.getParentId() != 0L)
                .collect(Collectors.groupingBy(SysMenu::getParentId));

        return menus.stream()
                .filter(menu -> menu.getParentId() == null || menu.getParentId() == 0L)
                .map(parent -> {
                    MenuVO vo = toVO(parent);
                    List<SysMenu> children = childrenMap.getOrDefault(parent.getId(), Collections.emptyList());
                    vo.setChildren(children.stream().map(this::toVO).collect(Collectors.toList()));
                    return vo;
                })
                .collect(Collectors.toList());
    }

    private MenuVO toVO(SysMenu menu) {
        MenuVO vo = new MenuVO();
        vo.setId(menu.getId());
        vo.setMenuName(menu.getMenuName());
        vo.setPath(menu.getPath());
        vo.setIcon(menu.getIcon());
        return vo;
    }
}
