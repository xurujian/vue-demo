package com.trade.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 统一异常处理：业务校验异常直接返回提示信息
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Jackson 数值溢出提示形如：Numeric value (9999999999999) out of range of int */
    private static final Pattern NUMERIC_OUT_OF_RANGE = Pattern.compile("Numeric value \\((\\S+?)\\) out of range");

    @ExceptionHandler(IllegalArgumentException.class)
    public Result<Void> handleIllegalArgument(IllegalArgumentException e) {
        return Result.fail(e.getMessage());
    }

    /**
     * 请求体 JSON 无法解析（数值超出字段类型范围、格式错误等），
     * 避免直接把 Spring 默认 400 报错抛给前端
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleNotReadable(HttpMessageNotReadableException e) {
        String detail = e.getMostSpecificCause().getMessage();
        log.warn("请求体解析失败：{}", detail);

        Matcher matcher = NUMERIC_OUT_OF_RANGE.matcher(detail == null ? "" : detail);
        if (matcher.find()) {
            return Result.fail("输入的数值超出可填写范围：" + matcher.group(1) + "，请减少后重试");
        }
        return Result.fail("请求参数格式有误，请检查填写内容后重试");
    }
}
