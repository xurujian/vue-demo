package com.trade.controller;

import com.trade.common.Result;
import com.trade.dto.OpenTicketDTO;
import com.trade.dto.ServiceMessageDTO;
import com.trade.entity.Order;
import com.trade.entity.ServiceMessage;
import com.trade.entity.ServiceTicket;
import com.trade.entity.SysUser;
import com.trade.service.AiReplyService;
import com.trade.service.OrderService;
import com.trade.service.ServiceMessageService;
import com.trade.service.ServiceTicketService;
import com.trade.service.SysUserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 客服会话：用户与 AI/人工客服多轮对话
 * 自动回复策略：大模型优先，未配置或失败降级本地 FAQ，仍无法回答则转人工
 */
@Slf4j
@RestController
@RequestMapping("/service")
public class ServiceController {

    private static final int MAX_CONTENT_LENGTH = 500;

    private static final int LAST_MESSAGE_LIMIT = 200;

    /** 取最近消息条数上限（交给 AiReplyService 再按配置的时间窗口/条数裁剪） */
    private static final int HISTORY_LIMIT = 30;

    private static final String ROLE_USER = "USER";
    private static final String TICKET_NOT_FOUND = "会话不存在";
    private static final ZoneId BEIJING_ZONE = ZoneId.of("Asia/Shanghai");

    @Resource
    private ServiceTicketService serviceTicketService;

    @Resource
    private ServiceMessageService serviceMessageService;

    @Resource
    private SysUserService sysUserService;

    @Resource
    private OrderService orderService;

    @Resource
    private AiReplyService aiReplyService;

    private Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    private SysUser currentUser() {
        return sysUserService.getById(currentUserId());
    }

    /** 后台用户（ROOT/ADMIN）才能处理客服工作台 */
    private boolean isStaff(SysUser user) {
        return user != null && !ROLE_USER.equals(user.getRole());
    }

    private String displayName(SysUser user) {
        if (user == null) {
            return "用户" + currentUserId();
        }
        return user.getNickname() != null && !user.getNickname().isBlank()
                ? user.getNickname()
                : user.getUsername();
    }

    /**
     * 打开会话：每个用户复用最近一个会话，不存在则创建
     */
    @PostMapping("/ticket")
    public Result<ServiceTicket> openTicket(@RequestBody(required = false) OpenTicketDTO dto) {
        Long userId = currentUserId();
        ServiceTicket existing = serviceTicketService.lambdaQuery()
                .eq(ServiceTicket::getUserId, userId)
                .orderByDesc(ServiceTicket::getId)
                .last("LIMIT 1")
                .one();
        if (existing != null) {
            String bindError = bindExistingTicketOrder(existing, dto, userId);
            return bindError == null ? Result.success(existing) : Result.fail(bindError);
        }

        ServiceTicket ticket = new ServiceTicket();
        ticket.setUserId(userId);
        ticket.setUsername(displayName(sysUserService.getById(userId)));
        ticket.setContent("会话开始");
        ticket.setStatus(0);
        ticket.setNeedHuman(0);
        ticket.setCreateTime(LocalDateTime.now(BEIJING_ZONE));
        ticket.setLastTime(LocalDateTime.now(BEIJING_ZONE));
        if (dto != null && dto.getOrderId() != null) {
            Order order = orderService.getById(dto.getOrderId());
            if (order == null || !Objects.equals(order.getUserId(), userId)) {
                return Result.fail("关联订单不存在");
            }
            ticket.setOrderId(order.getId());
            ticket.setOrderNo(order.getOrderNo());
        }
        serviceTicketService.save(ticket);
        log.info("用户 {} 创建客服会话 {}", userId, ticket.getId());
        return Result.success(ticket);
    }

    /**
     * 会话消息：afterId 用于前端增量轮询，只返回比它新的消息
     */
    @GetMapping("/messages")
    public Result<List<ServiceMessage>> messages(@RequestParam Long ticketId,
                                                 @RequestParam(required = false) Long afterId) {
        ServiceTicket ticket = serviceTicketService.getById(ticketId);
        if (ticket == null) {
            return Result.fail(TICKET_NOT_FOUND);
        }
        if (!isStaff(currentUser()) && !Objects.equals(ticket.getUserId(), currentUserId())) {
            return Result.fail("无权查看该会话");
        }
        List<ServiceMessage> messages = serviceMessageService.lambdaQuery()
                .eq(ServiceMessage::getTicketId, ticketId)
                .gt(afterId != null, ServiceMessage::getId, afterId)
                .orderByAsc(ServiceMessage::getId)
                .list();
        return Result.success(messages);
    }

    /**
     * 用户发送消息：保存后立即触发自动回复（AI 优先，FAQ 兜底，未命中转人工）
     */
    @PostMapping("/message")
    public Result<Map<String, Object>> send(@RequestBody ServiceMessageDTO dto) {
        String content = normalize(dto.getContent());
        if (content.isEmpty()) {
            return Result.fail("请填写消息内容");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            return Result.fail("消息不能超过" + MAX_CONTENT_LENGTH + "字");
        }
        ServiceTicket ticket = ticketById(dto.getTicketId());
        if (ticket == null) {
            return Result.fail(TICKET_NOT_FOUND);
        }
        Long userId = currentUserId();
        if (!Objects.equals(ticket.getUserId(), userId)) {
            return Result.fail("无权发送消息");
        }
        SysUser user = currentUser();

        List<ServiceMessage> created = new ArrayList<>();
        created.add(saveMessage(ticket, ServiceMessage.TYPE_USER, userId, displayName(user), content));

        if (aiReplyService.isTransferRequest(content)) {
            markNeedHuman(ticket);
            created.add(saveMessage(ticket, ServiceMessage.TYPE_SYSTEM, null, "系统",
                    "已为你转接人工客服，请稍候，客服会尽快回复。"));
        } else if (ticket.getNeedHuman() != null && ticket.getNeedHuman() == 1) {
            created.add(saveMessage(ticket, ServiceMessage.TYPE_SYSTEM, null, "系统",
                    "当前会话已转人工，AI 暂停自动回复，请等待人工客服处理。"));
        } else {
            created.addAll(autoReply(ticket, content));
        }

        Map<String, Object> data = new HashMap<>();
        data.put("messages", created);
        data.put("needHuman", ticket.getNeedHuman());
        return Result.success(data);
    }

    /**
     * 客服发送消息：回复后会话交还机器人接待
     */
    @PostMapping("/staff-message")
    public Result<ServiceMessage> staffSend(@RequestBody ServiceMessageDTO dto) {
        SysUser user = currentUser();
        if (!isStaff(user)) {
            return Result.fail("无权限回复客服会话");
        }
        String content = normalize(dto.getContent());
        if (content.isEmpty()) {
            return Result.fail("请填写回复内容");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            return Result.fail("回复内容不能超过" + MAX_CONTENT_LENGTH + "字");
        }
        ServiceTicket ticket = ticketById(dto.getTicketId());
        if (ticket == null) {
            return Result.fail(TICKET_NOT_FOUND);
        }

        ServiceMessage message = saveMessage(ticket, ServiceMessage.TYPE_STAFF, currentUserId(), displayName(user), content);
        ticket.setNeedHuman(0);
        serviceTicketService.lambdaUpdate()
                .eq(ServiceTicket::getId, ticket.getId())
                .set(ServiceTicket::getNeedHuman, 0)
                .update();
        log.info("{} 回复客服会话 {}", displayName(user), ticket.getId());
        return Result.success(message);
    }

    /**
     * 客服工作台会话列表：待人工优先，按最后消息时间倒序
     */
    @GetMapping("/tickets")
    public Result<List<ServiceTicket>> tickets(@RequestParam(required = false) Integer needHuman) {
        if (!isStaff(currentUser())) {
            return Result.fail("无权限查看客服工作台");
        }
        List<ServiceTicket> tickets = serviceTicketService.lambdaQuery()
                .eq(needHuman != null, ServiceTicket::getNeedHuman, needHuman)
                .orderByDesc(ServiceTicket::getNeedHuman)
                .orderByDesc(ServiceTicket::getLastTime)
                .list();
        return Result.success(tickets);
    }

    /**
     * 自动回复：大模型 → FAQ → 转人工
     */
    private List<ServiceMessage> autoReply(ServiceTicket ticket, String question) {
        List<ServiceMessage> history = serviceMessageService.lambdaQuery()
                .eq(ServiceMessage::getTicketId, ticket.getId())
                .orderByDesc(ServiceMessage::getId)
                .last("LIMIT " + HISTORY_LIMIT)
                .list();
        Collections.reverse(history);

        String reply = aiReplyService.generateReply(question, history, ticket);
        if (reply == null) {
            reply = aiReplyService.faqReply(question, history);
        }

        List<ServiceMessage> created = new ArrayList<>();
        if (reply == null) {
            markNeedHuman(ticket);
            created.add(saveMessage(ticket, ServiceMessage.TYPE_SYSTEM, null, "系统",
                    "这个情况需要人工同事协助，已为你转接人工客服，请稍候。"));
        } else {
            created.add(saveMessage(ticket, ServiceMessage.TYPE_AI, null, "AI 助手", reply));
        }
        return created;
    }

    private ServiceMessage saveMessage(ServiceTicket ticket, String type, Long senderId,
                                       String senderName, String content) {
        ServiceMessage message = new ServiceMessage();
        message.setTicketId(ticket.getId());
        message.setSenderType(type);
        message.setSenderId(senderId);
        message.setSenderName(senderName);
        message.setContent(content);
        message.setCreateTime(LocalDateTime.now(BEIJING_ZONE));
        serviceMessageService.save(message);

        // 同步会话尾消息，供工作台列表展示与排序
        ticket.setLastMessage(abbreviate(content));
        ticket.setLastTime(message.getCreateTime());
        serviceTicketService.lambdaUpdate()
                .eq(ServiceTicket::getId, ticket.getId())
                .set(ServiceTicket::getLastMessage, ticket.getLastMessage())
                .set(ServiceTicket::getLastTime, ticket.getLastTime())
                .update();
        return message;
    }

    private void markNeedHuman(ServiceTicket ticket) {
        ticket.setNeedHuman(1);
        serviceTicketService.lambdaUpdate()
                .eq(ServiceTicket::getId, ticket.getId())
                .set(ServiceTicket::getNeedHuman, 1)
                .update();
    }

    private String bindExistingTicketOrder(ServiceTicket existing, OpenTicketDTO dto, Long userId) {
        if (dto == null || dto.getOrderId() == null) {
            return null;
        }
        Order order = orderService.getById(dto.getOrderId());
        if (order == null || !Objects.equals(order.getUserId(), userId)) {
            return "关联订单不存在";
        }
        if (!Objects.equals(existing.getOrderId(), order.getId())) {
            existing.setOrderId(order.getId());
            existing.setOrderNo(order.getOrderNo());
            serviceTicketService.lambdaUpdate()
                    .eq(ServiceTicket::getId, existing.getId())
                    .set(ServiceTicket::getOrderId, order.getId())
                    .set(ServiceTicket::getOrderNo, order.getOrderNo())
                    .update();
        }
        return null;
    }

    private ServiceTicket ticketById(Long ticketId) {
        return ticketId == null ? null : serviceTicketService.getById(ticketId);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private String abbreviate(String content) {
        return content.length() > LAST_MESSAGE_LIMIT
                ? content.substring(0, LAST_MESSAGE_LIMIT) + "..."
                : content;
    }
}
