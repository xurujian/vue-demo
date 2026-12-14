package com.trade.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.trade.entity.ServiceTicket;
import com.trade.mapper.ServiceTicketMapper;
import com.trade.service.ServiceTicketService;
import org.springframework.stereotype.Service;

@Service
public class ServiceTicketServiceImpl extends ServiceImpl<ServiceTicketMapper, ServiceTicket> implements ServiceTicketService {
}
