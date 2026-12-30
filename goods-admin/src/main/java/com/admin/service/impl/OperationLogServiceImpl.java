package com.admin.service.impl;

import com.admin.entity.OperationLog;
import com.admin.mapper.OperationLogMapper;
import com.admin.service.OperationLogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements OperationLogService {
}
