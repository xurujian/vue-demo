package com.admin.controller;

import com.admin.common.Result;
import com.admin.entity.OperationLog;
import com.admin.entity.SysUser;
import com.admin.service.OperationLogService;
import com.admin.service.SysUserService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/operation-log")
public class OperationLogController {

    @Resource
    private OperationLogService operationLogService;

    @Resource
    private SysUserService userService;

    @GetMapping("/list")
    public Result<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "20") Long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) Integer status) {
        SysUser current = userService.getCurrentUser();
        if (current == null || "USER".equals(current.getRole())) {
            return Result.fail("无权限查看操作日志");
        }

        Page<OperationLog> pageResult = operationLogService.lambdaQuery()
                .and(keyword != null && !keyword.isBlank(), wrapper -> wrapper
                        .like(OperationLog::getUsername, keyword.trim())
                        .or().like(OperationLog::getAction, keyword.trim())
                        .or().like(OperationLog::getPath, keyword.trim()))
                .eq(module != null && !module.isBlank(), OperationLog::getModule, module)
                .eq(status != null, OperationLog::getStatus, status)
                .orderByDesc(OperationLog::getCreateTime)
                .page(new Page<>(Math.max(page, 1L), Math.max(1L, Math.min(size, 100L))));

        Map<String, Object> data = new HashMap<>();
        data.put("records", pageResult.getRecords());
        data.put("total", pageResult.getTotal());
        data.put("current", pageResult.getCurrent());
        data.put("pageSize", pageResult.getSize());
        return Result.success(data);
    }
}
