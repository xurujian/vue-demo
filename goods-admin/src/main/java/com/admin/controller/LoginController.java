package com.admin.controller;

import com.admin.common.Result;
import com.admin.dto.LoginDTO;
import com.admin.entity.SysUser;
import com.admin.service.SysUserService;
import com.admin.util.JwtUtil;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginDTO dto) {
        SysUser user = userService.lambdaQuery()
                .eq(SysUser::getUsername, dto.getUsername())
                .one();
        if (user == null) {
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
        redisTemplate.opsForValue().set("login:goods:token:" + token, user.getId(), 1, TimeUnit.HOURS);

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
        redisTemplate.delete("login:goods:token:" + token);
        return Result.success();
    }
}
