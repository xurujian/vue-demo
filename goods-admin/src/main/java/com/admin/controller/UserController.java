package com.admin.controller;

import com.admin.common.Result;
import com.admin.dto.ChangePasswordDTO;
import com.admin.dto.CreateUserDTO;
import com.admin.dto.GrantMenuDTO;
import com.admin.entity.SysUser;
import com.admin.entity.SysUserMenu;
import com.admin.mapper.SysUserMenuMapper;
import com.admin.service.SysUserService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/user")
public class UserController {

    private static final String ROLE_ROOT = "ROOT";
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_USER = "USER";

    @Resource
    private SysUserService userService;

    @Resource
    private SysUserMenuMapper userMenuMapper;

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    /**
     * 当前登录用户信息（用于顶部展示用户名与前端角色判断）
     */
    @GetMapping("/current")
    public Result<Map<String, Object>> current() {
        SysUser user = userService.getCurrentUser();
        if (user == null) {
            return Result.fail("账号不存在");
        }
        Map<String, Object> map = new HashMap<>();
        map.put("userId", user.getId());
        map.put("username", user.getUsername());
        map.put("nickname", user.getNickname());
        map.put("role", user.getRole());
        return Result.success(map);
    }

    /**
     * 用户列表（仅超级管理员）
     */
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        SysUser current = userService.getCurrentUser();
        if (!isRoot(current)) {
            return Result.fail("仅超级管理员可查看用户列表");
        }
        List<Map<String, Object>> list = userService.lambdaQuery()
                .orderByAsc(SysUser::getId)
                .list()
                .stream()
                .map(user -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", user.getId());
                    map.put("username", user.getUsername());
                    map.put("nickname", user.getNickname());
                    map.put("phone", user.getPhone());
                    map.put("role", user.getRole());
                    map.put("status", user.getStatus());
                    map.put("createTime", user.getCreateTime());
                    return map;
                })
                .collect(Collectors.toList());
        return Result.success(list);
    }

    /**
     * 查询指定用户已授权的菜单与角色（仅超级管理员）
     */
    @GetMapping("/granted")
    public Result<Map<String, Object>> granted(@RequestParam Long userId) {
        SysUser current = userService.getCurrentUser();
        if (!isRoot(current)) {
            return Result.fail("仅超级管理员可查看用户授权");
        }
        SysUser target = userService.getById(userId);
        if (target == null) {
            return Result.fail("用户不存在");
        }
        List<Long> menuIds = userMenuMapper.selectList(
                        Wrappers.<SysUserMenu>lambdaQuery().eq(SysUserMenu::getUserId, userId))
                .stream().map(SysUserMenu::getMenuId).collect(Collectors.toList());
        Map<String, Object> map = new HashMap<>();
        map.put("role", target.getRole());
        map.put("menuIds", menuIds);
        return Result.success(map);
    }

    /**
     * 设置用户角色并授予后台菜单（仅超级管理员）
     */
    @PostMapping("/grant")
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> grant(@RequestBody GrantMenuDTO dto) {
        SysUser current = userService.getCurrentUser();
        if (!isRoot(current)) {
            return Result.fail("仅超级管理员可授权菜单");
        }
        if (dto.getUserId() == null) {
            return Result.fail("请选择要授权的用户");
        }
        SysUser target = userService.getById(dto.getUserId());
        if (target == null) {
            return Result.fail("用户不存在");
        }
        if (ROLE_ROOT.equals(target.getRole())) {
            return Result.fail("不能修改超级管理员的权限");
        }

        String role = ROLE_ADMIN.equals(dto.getRole()) ? ROLE_ADMIN : ROLE_USER;
        userService.lambdaUpdate()
                .eq(SysUser::getId, target.getId())
                .set(SysUser::getRole, role)
                .set(SysUser::getUpdateTime, LocalDateTime.now())
                .update();

        userMenuMapper.delete(Wrappers.<SysUserMenu>lambdaQuery().eq(SysUserMenu::getUserId, target.getId()));
        int grantedCount = 0;
        if (ROLE_ADMIN.equals(role) && dto.getMenuIds() != null) {
            Set<Long> menuIds = new LinkedHashSet<>(dto.getMenuIds());
            for (Long menuId : menuIds) {
                if (menuId == null) {
                    continue;
                }
                SysUserMenu record = new SysUserMenu();
                record.setUserId(target.getId());
                record.setMenuId(menuId);
                record.setCreateTime(LocalDateTime.now());
                userMenuMapper.insert(record);
                grantedCount++;
            }
        }
        log.info("超级管理员 {} 设置用户 {} 角色为 {}，授权菜单 {} 个",
                current.getUsername(), target.getUsername(), role, grantedCount);
        return Result.success();
    }

    /**
     * 修改当前登录用户的密码
     */
    @PostMapping("/changePassword")
    public Result<Void> changePassword(@RequestBody ChangePasswordDTO dto, HttpServletRequest request) {
        if (dto.getOldPassword() == null || dto.getOldPassword().isEmpty()) {
            return Result.fail("请输入原密码");
        }
        if (dto.getNewPassword() == null || dto.getNewPassword().length() < 6) {
            return Result.fail("新密码长度不能少于6位");
        }
        if (dto.getNewPassword().equals(dto.getOldPassword())) {
            return Result.fail("新密码不能与原密码相同");
        }

        SysUser user = userService.getCurrentUser();
        if (user == null) {
            return Result.fail("账号不存在");
        }
        if (!matches(dto.getOldPassword(), user.getPassword())) {
            return Result.fail("原密码错误");
        }

        userService.lambdaUpdate()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getPassword, passwordEncoder.encode(dto.getNewPassword()))
                .set(SysUser::getUpdateTime, LocalDateTime.now())
                .update();

        // 密码已变更，吊销当前登录 token，要求重新登录
        String token = request.getHeader("token");
        if (token != null) {
            redisTemplate.delete("login:goods:token:" + token);
        }
        log.info("用户 {} 修改密码成功", user.getUsername());
        return Result.success();
    }

    /**
     * 创建账户（超级管理员可创建后台用户/普通用户，后台用户仅可创建普通用户）
     */
    @PostMapping("/create")
    public Result<Void> create(@RequestBody CreateUserDTO dto) {
        SysUser current = userService.getCurrentUser();
        if (current == null || ROLE_USER.equals(current.getRole())) {
            return Result.fail("当前账号无权限创建账户");
        }

        String username = dto.getUsername() == null ? "" : dto.getUsername().trim();
        if (username.isEmpty()) {
            return Result.fail("用户名不能为空");
        }
        if (dto.getPassword() == null || dto.getPassword().length() < 6) {
            return Result.fail("密码长度不能少于6位");
        }
        String role = ROLE_ADMIN.equals(dto.getRole()) ? ROLE_ADMIN : ROLE_USER;
        if (ROLE_ADMIN.equals(role) && !isRoot(current)) {
            return Result.fail("仅超级管理员可创建后台用户");
        }
        if (userService.lambdaQuery().eq(SysUser::getUsername, username).count() > 0) {
            return Result.fail("用户名已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getNickname());
        user.setPhone(dto.getPhone());
        user.setRole(role);
        user.setStatus(1);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        userService.save(user);

        log.info("创建账户成功: {}（角色 {}）", username, role);
        return Result.success();
    }

    private boolean isRoot(SysUser user) {
        return user != null && ROLE_ROOT.equals(user.getRole());
    }

    /**
     * 校验密码，兼容历史明文存储
     */
    private boolean matches(String rawPassword, String storedPassword) {
        if (storedPassword == null) {
            return false;
        }
        return storedPassword.startsWith("$2")
                ? passwordEncoder.matches(rawPassword, storedPassword)
                : storedPassword.equals(rawPassword);
    }
}
