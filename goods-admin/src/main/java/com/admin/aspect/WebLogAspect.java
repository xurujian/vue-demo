package com.admin.aspect;

import com.admin.common.Result;
import com.admin.entity.OperationLog;
import com.admin.entity.SysUser;
import com.admin.service.OperationLogService;
import com.admin.service.SysUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Controller 统一请求日志切面：统一记录请求地址、操作人、入参、耗时与执行结果
 */
@Slf4j
@Aspect
@Component
public class WebLogAspect {

    /** 日志最大长度，防止大字段刷屏 */
    private static final int MAX_LOG_LENGTH = 1000;

    /** 敏感字段脱敏：password / oldPassword / newPassword / token 的值统一替换为 *** */
    private static final Pattern SENSITIVE_FIELD = Pattern.compile(
            "(\"(?:password|oldPassword|newPassword|token)\"\\s*:\\s*)\"[^\"]*\"",
            Pattern.CASE_INSENSITIVE);

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private OperationLogService operationLogService;

    @Resource
    private SysUserService userService;

    @Pointcut("execution(* com.admin.controller..*.*(..))")
    public void controllerPointcut() {
    }

    @Around("controllerPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        String requestInfo = String.format("%s %s %s#%s 操作人=%s 参数=%s",
                attributes == null ? "-" : attributes.getRequest().getMethod(),
                attributes == null ? "-" : attributes.getRequest().getRequestURI(),
                signature.getDeclaringType().getSimpleName(),
                signature.getName(),
                currentUserId(),
                formatArgs(joinPoint.getArgs()));

        long start = System.currentTimeMillis();
        ServletRequestAttributes currentAttributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        String method = currentAttributes == null ? "" : currentAttributes.getRequest().getMethod();
        try {
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - start;
            log.info("{} 结果={} 耗时={}ms", requestInfo, formatResult(result), duration);
            persistLog(signature, currentAttributes, joinPoint, method, 1, formatResult(result), duration);
            return result;
        } catch (Throwable e) {
            long duration = System.currentTimeMillis() - start;
            log.warn("{} 异常={} 耗时={}ms", requestInfo, e.getMessage(), duration);
            persistLog(signature, currentAttributes, joinPoint, method, 0, e.getMessage(), duration);
            throw e;
        }
    }

    /**
     * 当前登录用户，未登录接口（如 /login）返回 "-"
     */
    private String currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) {
            return "-";
        }
        return String.valueOf(userId);
    }

    /**
     * 序列化请求参数：跳过 Servlet 与文件对象，敏感字段脱敏并截断
     */
    private String formatArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return "[]";
        }
        String text = Arrays.stream(args)
                .filter(arg -> !(arg instanceof ServletRequest)
                        && !(arg instanceof ServletResponse)
                        && !(arg instanceof MultipartFile)
                        && !(arg instanceof MultipartFile[]))
                .map(this::toJson)
                .collect(Collectors.joining(", ", "[", "]"));
        return truncate(desensitize(text));
    }

    /**
     * 统一返回只记录状态码与提示，避免 data 中的大字段与凭证进入日志
     */
    private String formatResult(Object result) {
        if (result instanceof Result<?> resultBody) {
            return "code=" + resultBody.getCode() + ", msg=" + resultBody.getMsg();
        }
        return truncate(desensitize(String.valueOf(result)));
    }

    private String toJson(Object arg) {
        if (arg == null) {
            return "null";
        }
        try {
            return objectMapper.writeValueAsString(arg);
        } catch (Exception e) {
            return String.valueOf(arg);
        }
    }

    private void persistLog(MethodSignature signature,
                            ServletRequestAttributes attributes,
                            ProceedingJoinPoint joinPoint,
                            String method,
                            int status,
                            String message,
                            long duration) {
        if (!"POST".equalsIgnoreCase(method)
                && !"PUT".equalsIgnoreCase(method)
                && !"DELETE".equalsIgnoreCase(method)) {
            return;
        }

        Long userId = currentUserIdValue();
        String username = null;
        if (userId != null) {
            SysUser user = userService.getById(userId);
            if (user != null) {
                username = user.getNickname() != null && !user.getNickname().isBlank()
                        ? user.getNickname()
                        : user.getUsername();
            }
        }

        OperationLog logEntry = new OperationLog();
        logEntry.setUserId(userId);
        logEntry.setUsername(username);
        logEntry.setModule(signature.getDeclaringType().getSimpleName().replace("Controller", ""));
        logEntry.setAction(signature.getName());
        logEntry.setMethod(method);
        logEntry.setPath(attributes == null ? "" : attributes.getRequest().getRequestURI());
        logEntry.setParams(truncate(desensitize(formatArgs(joinPoint.getArgs()))));
        logEntry.setStatus(status);
        logEntry.setMessage(truncate(message == null ? "" : message, 500));
        logEntry.setIp(clientIp(attributes));
        logEntry.setDurationMs(duration);
        logEntry.setCreateTime(LocalDateTime.now());
        try {
            operationLogService.save(logEntry);
        } catch (Exception e) {
            log.warn("操作日志持久化失败：{}", e.getMessage());
        }
    }

    private Long currentUserIdValue() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Long userId) {
            return userId;
        }
        return null;
    }

    private String clientIp(ServletRequestAttributes attributes) {
        if (attributes == null) return "-";
        jakarta.servlet.http.HttpServletRequest request = attributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String text, int maxLength) {
        if (text == null) return "";
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
    }

    private String desensitize(String text) {
        return text == null ? "" : SENSITIVE_FIELD.matcher(text).replaceAll("$1\"***\"");
    }

    private String truncate(String text) {
        return text.length() <= MAX_LOG_LENGTH ? text : text.substring(0, MAX_LOG_LENGTH) + "...(已截断)";
    }
}
