package com.trade.controller;

import com.trade.common.Result;
import com.trade.dto.CreateOrderDTO;
import com.trade.dto.RefundDTO;
import com.trade.entity.Order;
import com.trade.entity.SysUser;
import com.trade.mq.OrderCreatedEvent;
import com.trade.mq.OrderEventProducer;
import com.trade.service.SysUserService;
import com.trade.service.OrderService;
import com.trade.vo.OrderVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@RestController
@RequestMapping("/order")
public class OrderController {

    @Resource
    private OrderService orderService;

    @Resource
    private SysUserService sysUserService;

    @Resource
    private OrderEventProducer orderEventProducer;

    private Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    /**
     * 下单：选择已上架商品与数量、收货地址，成功后扣减库存生成订单
     */
    @PostMapping("/create")
    public Result<Map<String, Object>> create(@RequestBody CreateOrderDTO dto) {
        Long userId = currentUserId();
        Order order = orderService.createOrder(userId, dto);

        Map<String, Object> data = new HashMap<>();
        data.put("id", order.getId());
        data.put("orderNo", order.getOrderNo());
        data.put("totalAmount", order.getTotalAmount());
        log.info("用户 {} 下单成功，订单号 {}", userId, order.getOrderNo());
        try {
            orderEventProducer.publishOrderCreated(new OrderCreatedEvent(
                    order.getId(), userId, order.getOrderNo(), order.getTotalAmount(), order.getCreateTime()));
        } catch (Exception e) {
            log.warn("订单创建消息发送失败，已降级，不影响下单：{}", e.getMessage());
        }
        return Result.success(data);
    }

    /**
     * 订单列表（含下单用户、收货地址与商品明细）
     */
    @GetMapping("/list")
    public Result<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "10") Long size) {
        Long userId = currentUserId();
        SysUser current = sysUserService.getById(userId);
        boolean staff = current != null && !"USER".equals(current.getRole());

        List<OrderVO> all = orderService.listOrders();
        if (!staff) {
            all = all.stream()
                    .filter(order -> Objects.equals(order.getUserId(), userId))
                    .collect(java.util.stream.Collectors.toList());
        }

        long currentPage = Math.max(page == null ? 1L : page, 1L);
        long pageSize = Math.max(1L, Math.min(size == null ? 10L : size, 100L));
        long total = all.size();
        int from = (int) Math.min((currentPage - 1) * pageSize, total);
        int to = (int) Math.min(from + pageSize, total);
        List<OrderVO> records = all.subList(from, to);

        Map<String, Object> data = new HashMap<>();
        data.put("records", records);
        data.put("total", total);
        data.put("current", currentPage);
        data.put("pageSize", pageSize);
        return Result.success(data);
    }

    /**
     * 发起支付宝沙箱电脑网站支付，返回自动提交的支付表单 HTML
     */
    @PostMapping("/pay/{id}")
    public Result<Map<String, Object>> pay(@PathVariable Long id) {
        Long userId = currentUserId();
        String payHtml = orderService.createAlipayPagePay(id);
        log.info("用户 {} 发起订单 {} 支付", userId, id);

        Map<String, Object> data = new HashMap<>();
        data.put("payHtml", payHtml);
        return Result.success(data);
    }

    /**
     * 支付宝异步通知：验签后更新订单支付状态，必须返回纯文本 success / failure
     */
    @PostMapping(value = "/notify", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.TEXT_PLAIN_VALUE)
    public String notify(@RequestParam Map<String, String> params) {
        boolean handled = orderService.handleAlipayNotify(params);
        log.info("支付宝异步通知处理{}，订单号 {}", handled ? "成功" : "失败", params.get("out_trade_no"));
        return handled ? "success" : "failure";
    }

    /**
     * 查询并同步支付宝支付状态（本地无公网回调时由前端轮询调用）
     */
    @GetMapping("/pay/status/{id}")
    public Result<Map<String, Object>> payStatus(@PathVariable Long id) {
        Order order = orderService.syncAlipayPaymentStatus(id);

        Map<String, Object> data = new HashMap<>();
        data.put("id", order.getId());
        data.put("status", order.getStatus());
        data.put("payMethod", order.getPayMethod());
        data.put("tradeNo", order.getTradeNo());
        data.put("payTime", order.getPayTime());
        return Result.success(data);
    }

    /**
     * 申请仅退款（仅已支付订单）
     */
    @PostMapping("/refund")
    public Result<Void> refund(@RequestBody RefundDTO dto) {
        orderService.applyRefund(currentUserId(), dto);
        return Result.success();
    }

    /**
     * 申请退货退款（仅已支付订单）
     */
    @PostMapping("/return")
    public Result<Void> returnGoods(@RequestBody RefundDTO dto) {
        orderService.applyReturn(currentUserId(), dto);
        return Result.success();
    }
}
