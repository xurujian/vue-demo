package com.trade.controller;

import com.trade.common.Result;
import com.trade.dto.LoginDTO;
import com.trade.entity.SysUser;
import com.trade.service.SysUserService;
import com.trade.util.JwtUtil;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@RestController
public class LoginController {

    @Resource
    private JwtUtil jwtUtil;

    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    @Resource
    private SysUserService userService;

    @Resource
    private PasswordEncoder passwordEncoder;

    /**
     * 交易系统登录：独立签发 token（与商品后台互不通用）
     */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginDTO dto) {
        String loginName = dto.getUsername() == null ? "" : dto.getUsername().trim();
        SysUser user = userService.lambdaQuery()
                .eq(SysUser::getUsername, loginName)
                .eq(SysUser::getStatus, 1)
                .one();
        if (user == null) {
            user = userService.lambdaQuery()
                    .eq(SysUser::getPhone, loginName)
                    .eq(SysUser::getStatus, 1)
                    .one();
        }
        if (user == null) {
            user = userService.lambdaQuery()
                    .eq(SysUser::getEmail, loginName)
                    .eq(SysUser::getStatus, 1)
                    .one();
        }
        if (user == null) {
            user = userService.lambdaQuery()
                    .eq(SysUser::getNickname, loginName)
                    .eq(SysUser::getStatus, 1)
                    .last("LIMIT 1")
                    .one();
        }
        if (user == null) {
            log.warn("登录账号不存在或已停用：{}", loginName);
            return Result.fail("账号不存在");
        }
        String storedPassword = user.getPassword();
        boolean matched;
        if (storedPassword != null && storedPassword.startsWith("$2")) {
            // 数据库已是 BCrypt 密文，正常比对
            matched = passwordEncoder.matches(dto.getPassword(), storedPassword);
        } else {
            // 兼容历史明文密码：比对通过后自动升级为 BCrypt 密文
            matched = storedPassword != null && storedPassword.equals(dto.getPassword());
            if (matched) {
                userService.lambdaUpdate()
                        .eq(SysUser::getId, user.getId())
                        .set(SysUser::getPassword, passwordEncoder.encode(dto.getPassword()))
                        .update();
                log.info("用户 {} 的密码为明文存储，已自动升级为 BCrypt 密文", dto.getUsername());
            }
        }
        if (!matched) {
            return Result.fail("密码错误");
        }
        String token = jwtUtil.generateToken(user.getId());
        redisTemplate.opsForValue().set("login:trade:token:" + token, user.getId(), 1, TimeUnit.HOURS);

        Map<String, Object> map = new HashMap<>();
        map.put("token", token);
        map.put("userId", user.getId());
        map.put("username", user.getUsername());
        map.put("nickname", user.getNickname());
        map.put("role", user.getRole());
        return Result.success(map);
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        String token = request.getHeader("token");
        redisTemplate.delete("login:trade:token:" + token);
        return Result.success();
    }

    /**
     * 当前登录用户信息（交易系统视角）
     */
    @GetMapping("/user/current")
    public Result<Map<String, Object>> current() {
        Long userId = (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        SysUser user = userService.getById(userId);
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
}
