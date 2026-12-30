package com.admin.controller;

import com.admin.common.Result;
import com.admin.dto.LoginDTO;
import com.admin.dto.RegisterDTO;
import com.admin.dto.SendResetCodeDTO;
import com.admin.dto.ResetPasswordDTO;
import com.admin.entity.SysUser;
import com.admin.service.SysUserService;
import com.admin.util.JwtUtil;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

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

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailFrom;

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
        redisTemplate.opsForValue().set("login:goods:token:" + token, user.getId(), 1, TimeUnit.HOURS);

        Map<String, Object> map = new HashMap<>();
        map.put("token", token);
        map.put("userId", user.getId());
        map.put("username", user.getUsername());
        map.put("nickname", user.getNickname());
        map.put("role", user.getRole());
        return Result.success(map);
    }

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody RegisterDTO dto) {
        if (dto == null) {
            return Result.fail("注册信息不能为空");
        }
        String username = dto.getUsername() == null ? "" : dto.getUsername().trim();
        String phone = dto.getPhone() == null ? "" : dto.getPhone().trim();
        String email = dto.getEmail() == null ? "" : dto.getEmail().trim().toLowerCase();
        String code = dto.getCode() == null ? "" : dto.getCode().trim();
        String nickname = dto.getNickname() == null ? "" : dto.getNickname().trim();
        String password = dto.getPassword() == null ? "" : dto.getPassword().trim();

        if (!username.matches("^[A-Za-z0-9_\\u4e00-\\u9fa5]{2,20}$")) {
            return Result.fail("用户名需为2到20位，支持中英文、数字和下划线");
        }
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            return Result.fail("请输入有效的邮箱地址");
        }
        if (!phone.isEmpty() && !phone.matches("^1[3-9]\\d{9}$")) {
            return Result.fail("请输入有效的11位手机号");
        }
        if (!code.matches("^\\d{6}$")) {
            return Result.fail("请输入6位邮箱验证码");
        }
        if (password.length() < 6 || password.length() > 32) {
            return Result.fail("密码长度需为6到32位");
        }

        Object savedCode = redisTemplate.opsForValue().get("register:email:code:" + email);
        if (savedCode == null || !code.equals(savedCode.toString())) {
            return Result.fail("邮箱验证码错误或已过期");
        }

        long phoneCount = phone.isEmpty() ? 0 : userService.lambdaQuery()
                .eq(SysUser::getPhone, phone)
                .count();
        if (phoneCount > 0) {
            return Result.fail("该手机号已注册，请直接登录");
        }

        long emailCount = userService.lambdaQuery()
                .eq(SysUser::getEmail, email)
                .count();
        if (emailCount > 0) {
            return Result.fail("该邮箱已注册，请直接登录");
        }

        long usernameCount = userService.lambdaQuery()
                .eq(SysUser::getUsername, username)
                .count();
        if (usernameCount > 0) {
            return Result.fail("该用户名已注册，请直接登录");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPhone(phone.isEmpty() ? null : phone);
        user.setEmail(email);
        user.setNickname(nickname.isEmpty() ? username : nickname);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole("USER");
        user.setStatus(1);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        try {
            if (!userService.save(user)) {
                return Result.fail("注册失败，请稍后重试");
            }
        } catch (DuplicateKeyException e) {
            return Result.fail("该手机号已注册，请直接登录");
        }

        Map<String, Object> map = new HashMap<>();
        map.put("userId", user.getId());
        map.put("username", user.getUsername());
        map.put("phone", user.getPhone());
        map.put("email", user.getEmail());
        map.put("nickname", user.getNickname());
        map.put("role", user.getRole());
        redisTemplate.delete("register:email:code:" + email);
        redisTemplate.delete("register:email:resend:" + email);
        log.info("新用户注册成功，邮箱：{}，用户ID：{}", email, user.getId());
        return Result.success(map);
    }

    @PostMapping("/register/send-email-code")
    public Result<Void> sendRegisterEmailCode(@RequestBody SendResetCodeDTO dto) {
        String email = dto == null || dto.getEmail() == null ? "" : dto.getEmail().trim().toLowerCase();
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            return Result.fail("请输入有效的邮箱地址");
        }
        if (userService.lambdaQuery().eq(SysUser::getEmail, email).count() > 0) {
            return Result.fail("该邮箱已注册，请直接登录");
        }
        return sendEmailCode(email, "register:email");
    }

    private Result<Void> sendEmailCode(String email, String prefix) {
        String resendKey = prefix + ":resend:" + email;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(resendKey))) {
            return Result.fail("验证码已发送，请稍后再试");
        }

        String code = String.format("%06d", new SecureRandom().nextInt(1_000_000));
        redisTemplate.opsForValue().set(prefix + ":code:" + email, code, 5, TimeUnit.MINUTES);
        redisTemplate.opsForValue().set(resendKey, "1", 60, TimeUnit.SECONDS);

        if (mailSender == null || mailFrom == null || mailFrom.isBlank()) {
            log.warn("未配置邮箱 SMTP，测试验证码 email={} code={}", email, code);
            return Result.success();
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailFrom);
            message.setTo(email);
            message.setSubject(prefix.startsWith("register") ? "交易系统注册验证码" : "交易系统密码重置验证码");
            message.setText("您的验证码是：" + code + "，5分钟内有效，请勿泄露给他人。");
            mailSender.send(message);
            return Result.success();
        } catch (Exception e) {
            redisTemplate.delete(prefix + ":code:" + email);
            redisTemplate.delete(resendKey);
            log.error("发送邮箱验证码失败：{}", e.getMessage());
            return Result.fail("验证码邮件发送失败，请检查邮箱配置或稍后重试");
        }
    }

    @PostMapping("/password/reset/send-code")
    public Result<Void> sendResetCode(@RequestBody SendResetCodeDTO dto) {
        String email = dto == null || dto.getEmail() == null ? "" : dto.getEmail().trim().toLowerCase();
        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            return Result.fail("请输入有效的邮箱地址");
        }

        SysUser user = userService.lambdaQuery()
                .eq(SysUser::getEmail, email)
                .eq(SysUser::getStatus, 1)
                .one();
        if (user == null) {
            return Result.fail("该邮箱未注册或账号已停用");
        }

        return sendEmailCode(email, "password:reset");
    }

    @PostMapping("/password/reset/confirm")
    public Result<Void> resetPassword(@RequestBody ResetPasswordDTO dto) {
        String email = dto == null || dto.getEmail() == null ? "" : dto.getEmail().trim().toLowerCase();
        String code = dto == null || dto.getCode() == null ? "" : dto.getCode().trim();
        String password = dto == null || dto.getPassword() == null ? "" : dto.getPassword().trim();

        if (!email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$") || !code.matches("^\\d{6}$")) {
            return Result.fail("邮箱或验证码格式不正确");
        }
        if (password.length() < 6 || password.length() > 32) {
            return Result.fail("新密码长度需为6到32位");
        }

        Object savedCode = redisTemplate.opsForValue().get("password:reset:code:" + email);
        if (savedCode == null || !code.equals(savedCode.toString())) {
            return Result.fail("验证码错误或已过期");
        }

        SysUser user = userService.lambdaQuery()
                .eq(SysUser::getEmail, email)
                .eq(SysUser::getStatus, 1)
                .one();
        if (user == null) {
            return Result.fail("该邮箱未注册或账号已停用");
        }

        if (passwordEncoder.matches(password, user.getPassword())) {
            return Result.fail("新密码不能与当前密码相同");
        }

        userService.lambdaUpdate()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getPassword, passwordEncoder.encode(password))
                .set(SysUser::getUpdateTime, LocalDateTime.now())
                .update();

        redisTemplate.delete("password:reset:code:" + email);
        redisTemplate.delete("password:reset:resend:" + email);
        revokeUserTokens("login:goods:token:*", user.getId());
        revokeUserTokens("login:trade:token:*", user.getId());
        log.info("用户 {} 通过邮箱验证码重置密码成功", email);
        return Result.success();
    }

    private void revokeUserTokens(String pattern, Long userId) {
        java.util.Set<String> keys = redisTemplate.keys(pattern);
        if (keys == null) return;
        for (String key : keys) {
            Object value = redisTemplate.opsForValue().get(key);
            if (value != null && value.toString().equals(userId.toString())) {
                redisTemplate.delete(key);
            }
        }
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        String token = request.getHeader("token");
        redisTemplate.delete("login:goods:token:" + token);
        return Result.success();
    }
}
