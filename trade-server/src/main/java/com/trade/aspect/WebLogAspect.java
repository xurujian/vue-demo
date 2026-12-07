package com.trade.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trade.common.Result;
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

    @Pointcut("execution(* com.trade.controller..*.*(..))")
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
        try {
            Object result = joinPoint.proceed();
            log.info("{} 结果={} 耗时={}ms", requestInfo, formatResult(result), System.currentTimeMillis() - start);
            return result;
        } catch (Throwable e) {
            log.warn("{} 异常={} 耗时={}ms", requestInfo, e.getMessage(), System.currentTimeMillis() - start);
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

    private String desensitize(String text) {
        return text == null ? "" : SENSITIVE_FIELD.matcher(text).replaceAll("$1\"***\"");
    }

    private String truncate(String text) {
        return text.length() <= MAX_LOG_LENGTH ? text : text.substring(0, MAX_LOG_LENGTH) + "...(已截断)";
    }
}
