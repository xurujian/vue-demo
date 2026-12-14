package com.trade.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.trade.entity.ServiceMessage;
import com.trade.mapper.ServiceMessageMapper;
import com.trade.service.ServiceMessageService;
import org.springframework.stereotype.Service;

@Service
public class ServiceMessageServiceImpl extends ServiceImpl<ServiceMessageMapper, ServiceMessage> implements ServiceMessageService {
}
