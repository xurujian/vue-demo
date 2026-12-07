package com.trade.service.impl;

import com.alipay.api.AlipayApiException;
import com.alipay.api.domain.AlipayTradePagePayModel;
import com.alipay.api.domain.AlipayTradeQueryModel;
import com.alipay.api.internal.util.AlipaySignature;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.response.AlipayTradePagePayResponse;
import com.alipay.api.response.AlipayTradeQueryResponse;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.trade.config.AlipayClientFactory;
import com.trade.config.AlipayProperties;
import com.trade.dto.CreateOrderDTO;
import com.trade.dto.RefundDTO;
import com.trade.entity.Goods;
import com.trade.entity.Order;
import com.trade.entity.OrderItem;
import com.trade.entity.OrderRefund;
import com.trade.entity.SysUser;
import com.trade.entity.UserAddress;
import com.trade.mapper.OrderMapper;
import com.trade.service.GoodsService;
import com.trade.service.OrderItemService;
import com.trade.service.OrderRefundService;
import com.trade.service.OrderService;
import com.trade.service.SysUserService;
import com.trade.service.UserAddressService;
import com.trade.vo.OrderVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Slf4j
@Service
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    private static final DateTimeFormatter ORDER_NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private static final DateTimeFormatter PAY_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 订单状态：1-待支付 */
    private static final int ORDER_STATUS_UNPAID = 1;

    /** 订单状态：2-已支付 */
    private static final int ORDER_STATUS_PAID = 2;

    /** 订单状态：4-已超时（超时未支付自动更新） */
    private static final int ORDER_STATUS_TIMEOUT = 4;

    /** 订单状态：5-已退款 */
    private static final int ORDER_STATUS_REFUNDED = 5;

    /** 订单状态：6-已退货 */
    private static final int ORDER_STATUS_RETURNED = 6;

    /** 退款记录状态：1-处理中 2-退款成功 */
    private static final int REFUND_STATUS_SUCCESS = 2;

    private static final String PAY_METHOD_ALIPAY = "ALIPAY";

    private static final String TRADE_STATUS_SUCCESS = "TRADE_SUCCESS";

    private static final String TRADE_STATUS_FINISHED = "TRADE_FINISHED";

    /** 订单总额上限，与库表 DECIMAL(10,2) 保持一致 */
    private static final BigDecimal MAX_ORDER_AMOUNT = new BigDecimal("99999999.99");

    @Resource
    private GoodsService goodsService;

    @Resource
    private OrderItemService orderItemService;

    @Resource
    private UserAddressService userAddressService;

    @Resource
    private OrderRefundService orderRefundService;

    @Resource
    private SysUserService userService;

    @Resource
    private AlipayProperties alipayProperties;

    @Resource
    private AlipayClientFactory alipayClientFactory;

    /** 待支付订单超时时长（分钟） */
    @Value("${order.timeout-minutes:20}")
    private long timeoutMinutes;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Order createOrder(Long userId, CreateOrderDTO dto) {
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("请选择要购买的商品");
        }
        if (dto.getAddressId() == null) {
            throw new IllegalArgumentException("请选择收货地址");
        }

        // 校验收货地址归属，并保存下单时的地址快照
        UserAddress address = userAddressService.getById(dto.getAddressId());
        if (address == null || !Objects.equals(address.getUserId(), userId)) {
            throw new IllegalArgumentException("收货地址不存在，请重新选择");
        }

        // 合并同一商品的数量，保持选择顺序
        Map<Long, Integer> quantityMap = new LinkedHashMap<>();
        for (CreateOrderDTO.Item item : dto.getItems()) {
            if (item.getGoodsId() == null) {
                throw new IllegalArgumentException("商品信息不完整");
            }
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            if (quantity <= 0) {
                throw new IllegalArgumentException("购买数量必须大于0");
            }
            quantityMap.merge(item.getGoodsId(), quantity, Integer::sum);
        }

        Map<Long, Goods> goodsMap = goodsService.listByIds(quantityMap.keySet()).stream()
                .collect(Collectors.toMap(Goods::getId, goods -> goods));

        // 第一轮整体校验：先把所有超库存商品汇总提醒，避免用户一次次提交才能发现
        BigDecimal totalAmount = BigDecimal.ZERO;
        List<String> overStockMessages = new ArrayList<>();
        List<OrderItem> orderItems = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : quantityMap.entrySet()) {
            Goods goods = goodsMap.get(entry.getKey());
            if (goods == null) {
                throw new IllegalArgumentException("商品不存在或已删除");
            }
            if (!Integer.valueOf(1).equals(goods.getStatus())) {
                throw new IllegalArgumentException("商品【" + goods.getGoodsName() + "】已下架");
            }
            int quantity = entry.getValue();
            int stock = goods.getStock() == null ? 0 : goods.getStock();
            if (stock < quantity) {
                overStockMessages.add(String.format("【%s】当前库存 %d 件，下单 %d 件", goods.getGoodsName(), stock, quantity));
                continue;
            }

            BigDecimal subtotal = goods.getPrice().multiply(BigDecimal.valueOf(quantity));
            totalAmount = totalAmount.add(subtotal);

            OrderItem orderItem = new OrderItem();
            orderItem.setGoodsId(goods.getId());
            orderItem.setGoodsName(goods.getGoodsName());
            orderItem.setPrice(goods.getPrice());
            orderItem.setQuantity(quantity);
            orderItem.setSubtotal(subtotal);
            orderItems.add(orderItem);
        }
        if (!overStockMessages.isEmpty()) {
            throw new IllegalArgumentException("库存数量不足：" + String.join("；", overStockMessages) + "，请调整购买数量后重新下单");
        }
        if (totalAmount.compareTo(MAX_ORDER_AMOUNT) > 0) {
            throw new IllegalArgumentException("订单金额超出上限 " + MAX_ORDER_AMOUNT.toPlainString()
                    + " 元，请减少购买数量");
        }

        // 第二轮原子扣减库存，避免并发超卖；扣减失败说明库存刚好被其他订单占用
        for (OrderItem orderItem : orderItems) {
            boolean deducted = goodsService.lambdaUpdate()
                    .eq(Goods::getId, orderItem.getGoodsId())
                    .eq(Goods::getStatus, 1)
                    .ge(Goods::getStock, orderItem.getQuantity())
                    .setSql("stock = stock - " + orderItem.getQuantity())
                    .update();
            if (!deducted) {
                throw new IllegalArgumentException("商品【" + orderItem.getGoodsName()
                        + "】库存数量不足（可能已被其他订单占用），请刷新商品后减少购买数量重试");
            }
        }

        Order order = new Order();
        order.setOrderNo(generateOrderNo());
        order.setUserId(userId);
        order.setTotalAmount(totalAmount);
        order.setStatus(ORDER_STATUS_UNPAID);
        order.setCreateTime(LocalDateTime.now());
        order.setAddressId(address.getId());
        order.setReceiverName(address.getReceiverName());
        order.setReceiverPhone(address.getReceiverPhone());
        order.setReceiverAddress(address.getReceiverAddress());
        save(order);

        for (OrderItem orderItem : orderItems) {
            orderItem.setOrderId(order.getId());
        }
        orderItemService.saveBatch(orderItems);
        return order;
    }

    @Override
    public List<OrderVO> listOrders() {
        List<Order> orders = lambdaQuery().orderByDesc(Order::getCreateTime).list();
        if (orders.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> orderIds = orders.stream().map(Order::getId).collect(Collectors.toList());
        Map<Long, List<OrderItem>> itemMap = orderItemService.lambdaQuery()
                .in(OrderItem::getOrderId, orderIds)
                .list()
                .stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));

        // 批量查询订单内商品当前图片，用于订单列表图片展示（商品被删除时无图片）
        Set<Long> goodsIds = itemMap.values().stream()
                .flatMap(List::stream)
                .map(OrderItem::getGoodsId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, List<String>> goodsImageMap = goodsIds.isEmpty()
                ? Collections.emptyMap()
                : goodsService.listByIds(goodsIds).stream()
                        .filter(goods -> goods.getImages() != null && !goods.getImages().isEmpty())
                        .collect(Collectors.toMap(Goods::getId, Goods::getImages));

        Set<Long> userIds = orders.stream()
                .map(Order::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> usernameMap = userIds.isEmpty()
                ? Collections.emptyMap()
                : userService.listByIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user ->
                                user.getNickname() != null && !user.getNickname().isEmpty()
                                        ? user.getNickname()
                                        : user.getUsername()));

        // 退款 / 退货记录，按订单取最新一条用于展示
        Map<Long, OrderRefund> refundMap = orderRefundService.lambdaQuery()
                .in(OrderRefund::getOrderId, orderIds)
                .orderByDesc(OrderRefund::getId)
                .list()
                .stream()
                .collect(Collectors.toMap(OrderRefund::getOrderId, refund -> refund, (first, second) -> first));

        return orders.stream().map(order -> {
            OrderVO vo = new OrderVO();
            vo.setId(order.getId());
            vo.setOrderNo(order.getOrderNo());
            vo.setUserId(order.getUserId());
            vo.setUsername(order.getUserId() == null ? "-" : usernameMap.getOrDefault(order.getUserId(), "-"));
            vo.setTotalAmount(order.getTotalAmount());
            vo.setStatus(order.getStatus());
            vo.setPayMethod(order.getPayMethod());
            vo.setTradeNo(order.getTradeNo());
            vo.setPayTime(order.getPayTime());
            vo.setCreateTime(order.getCreateTime());
            vo.setReceiverName(order.getReceiverName());
            vo.setReceiverPhone(order.getReceiverPhone());
            vo.setReceiverAddress(order.getReceiverAddress());
            OrderRefund refund = refundMap.get(order.getId());
            if (refund != null) {
                vo.setRefundType(refund.getType());
                vo.setRefundReason(refund.getReason());
            }
            vo.setItems(itemMap.getOrDefault(order.getId(), Collections.emptyList()).stream()
                    .map(item -> {
                        OrderVO.ItemVO itemVO = new OrderVO.ItemVO();
                        itemVO.setGoodsId(item.getGoodsId());
                        itemVO.setGoodsName(item.getGoodsName());
                        itemVO.setImages(goodsImageMap.getOrDefault(item.getGoodsId(), Collections.emptyList()));
                        itemVO.setPrice(item.getPrice());
                        itemVO.setQuantity(item.getQuantity());
                        itemVO.setSubtotal(item.getSubtotal());
                        return itemVO;
                    })
                    .collect(Collectors.toList()));
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public String createAlipayPagePay(Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (Integer.valueOf(ORDER_STATUS_PAID).equals(order.getStatus())) {
            throw new IllegalArgumentException("该订单已完成支付");
        }
        if (!Integer.valueOf(ORDER_STATUS_UNPAID).equals(order.getStatus())) {
            throw new IllegalArgumentException("该订单当前状态不可支付");
        }
        if (isPaymentExpired(order)) {
            markPaymentTimeout(order);
            throw new IllegalArgumentException("该订单已超时（下单后超过" + timeoutMinutes + "分钟未支付），请重新下单");
        }
        if (order.getTotalAmount() == null || order.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("订单金额异常，无法支付");
        }

        AlipayTradePagePayModel model = new AlipayTradePagePayModel();
        model.setOutTradeNo(order.getOrderNo());
        model.setTotalAmount(order.getTotalAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());
        model.setSubject("商城订单 " + order.getOrderNo());
        model.setProductCode(alipayProperties.getProductCode());

        AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
        request.setNotifyUrl(alipayProperties.getNotifyUrl());
        request.setReturnUrl(alipayProperties.getReturnUrl());
        request.setBizModel(model);

        try {
            AlipayTradePagePayResponse response = alipayClientFactory.getClient().pageExecute(request);
            if (!response.isSuccess()) {
                log.warn("发起支付宝支付失败，订单号 {}，错误码 {}，错误信息 {}", order.getOrderNo(), response.getSubCode(), response.getSubMsg());
                throw new IllegalArgumentException("发起支付宝支付失败：" + response.getSubMsg());
            }
            log.info("订单 {} 发起支付宝支付，金额 {}", order.getOrderNo(), model.getTotalAmount());
            return response.getBody();
        } catch (AlipayApiException e) {
            log.error("调用支付宝支付接口异常，订单号 {}", order.getOrderNo(), e);
            throw new IllegalArgumentException("调用支付宝支付接口异常：" + e.getMessage());
        }
    }

    @Override
    public boolean handleAlipayNotify(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return false;
        }
        String outTradeNo = params.get("out_trade_no");
        try {
            boolean signValid = AlipaySignature.rsaCheckV1(params, alipayProperties.getAlipayPublicKey(),
                    alipayProperties.getCharset(), alipayProperties.getSignType());
            if (!signValid) {
                log.warn("支付宝异步通知验签失败，订单号 {}", outTradeNo);
                return false;
            }
        } catch (AlipayApiException e) {
            log.error("支付宝异步通知验签异常，订单号 {}", outTradeNo, e);
            return false;
        }

        if (!alipayProperties.getAppId().equals(params.get("app_id"))) {
            log.warn("支付宝异步通知 app_id 不匹配，订单号 {}", outTradeNo);
            return false;
        }

        String tradeStatus = params.get("trade_status");
        if (!TRADE_STATUS_SUCCESS.equals(tradeStatus) && !TRADE_STATUS_FINISHED.equals(tradeStatus)) {
            // 等待付款等非成功状态无需更新订单，直接确认收到通知避免支付宝重复推送
            log.info("支付宝异步通知状态为 {}，订单号 {}，暂不更新", tradeStatus, outTradeNo);
            return true;
        }

        Order order = lambdaQuery().eq(Order::getOrderNo, outTradeNo).one();
        if (order == null) {
            log.warn("支付宝异步通知对应的订单不存在：{}", outTradeNo);
            return false;
        }

        BigDecimal notifyAmount;
        try {
            notifyAmount = new BigDecimal(params.getOrDefault("total_amount", "0"));
        } catch (NumberFormatException e) {
            log.warn("支付宝异步通知金额格式错误，订单号 {}，金额 {}", outTradeNo, params.get("total_amount"));
            return false;
        }
        if (order.getTotalAmount() == null || order.getTotalAmount().compareTo(notifyAmount) != 0) {
            log.warn("支付宝异步通知金额与订单不一致，订单号 {}，订单金额 {}，通知金额 {}",
                    outTradeNo, order.getTotalAmount(), notifyAmount);
            return false;
        }

        return syncPaidStatus(order, params.get("trade_no"), params.get("gmt_payment"));
    }

    @Override
    public Order syncAlipayPaymentStatus(Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!Integer.valueOf(ORDER_STATUS_UNPAID).equals(order.getStatus())) {
            return order;
        }

        boolean expired = isPaymentExpired(order);
        AlipayTradeQueryModel model = new AlipayTradeQueryModel();
        model.setOutTradeNo(order.getOrderNo());
        AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
        request.setBizModel(model);

        try {
            AlipayTradeQueryResponse response = alipayClientFactory.getClient().execute(request);
            if (response.isSuccess() && (TRADE_STATUS_SUCCESS.equals(response.getTradeStatus())
                    || TRADE_STATUS_FINISHED.equals(response.getTradeStatus()))) {
                syncPaidStatus(order, response.getTradeNo(), formatPayTime(response.getSendPayDate()));
                return getById(orderId);
            }
            log.info("订单 {} 支付宝交易状态：{} {}", order.getOrderNo(), response.getTradeStatus(), response.getSubMsg());
            if (expired) {
                // 支付宝侧已确认未支付，超时订单在此兜底关闭，无需等待定时任务
                markPaymentTimeout(order);
                return getById(orderId);
            }
        } catch (AlipayApiException e) {
            // 轮询期间查询失败不阻断前端，保留当前订单状态
            log.warn("查询订单 {} 支付宝交易状态失败：{}", order.getOrderNo(), e.getMessage());
        }
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyRefund(Long userId, RefundDTO dto) {
        applyAfterSale(userId, dto, OrderRefund.TYPE_REFUND);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyReturn(Long userId, RefundDTO dto) {
        applyAfterSale(userId, dto, OrderRefund.TYPE_RETURN);
    }

    /**
     * 退款 / 退货统一处理：仅已支付订单可申请，成功后恢复库存并记录售后单
     */
    private void applyAfterSale(Long userId, RefundDTO dto, String type) {
        boolean refund = OrderRefund.TYPE_REFUND.equals(type);
        String actionName = refund ? "退款" : "退货";
        if (dto == null || dto.getOrderId() == null) {
            throw new IllegalArgumentException("请选择要" + actionName + "的订单");
        }

        Order order = getById(dto.getOrderId());
        if (order == null || !Objects.equals(order.getUserId(), userId)) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!Integer.valueOf(ORDER_STATUS_PAID).equals(order.getStatus())) {
            throw new IllegalArgumentException("仅已支付订单可申请" + actionName);
        }

        int targetStatus = refund ? ORDER_STATUS_REFUNDED : ORDER_STATUS_RETURNED;
        boolean updated = lambdaUpdate()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, ORDER_STATUS_PAID)
                .set(Order::getStatus, targetStatus)
                .update();
        if (!updated) {
            throw new IllegalArgumentException("订单状态已变化，请刷新后重试");
        }

        // 恢复库存，避免商品被售后订单持续占用
        List<OrderItem> items = orderItemService.lambdaQuery()
                .eq(OrderItem::getOrderId, order.getId())
                .list();
        for (OrderItem item : items) {
            goodsService.lambdaUpdate()
                    .eq(Goods::getId, item.getGoodsId())
                    .setSql("stock = stock + " + item.getQuantity())
                    .update();
        }

        OrderRefund record = new OrderRefund();
        record.setOrderId(order.getId());
        record.setOrderNo(order.getOrderNo());
        record.setUserId(userId);
        record.setType(type);
        record.setAmount(order.getTotalAmount());
        record.setReason(dto.getReason());
        // 简化流程：模拟审核直接通过并完成退款，实际接入支付宝退款接口时改为异步回调更新
        record.setStatus(REFUND_STATUS_SUCCESS);
        record.setCreateTime(LocalDateTime.now());
        record.setFinishTime(LocalDateTime.now());
        orderRefundService.save(record);

        log.info("订单 {} {}成功，退款金额 {}，原因：{}", order.getOrderNo(), actionName,
                order.getTotalAmount(), dto.getReason());
    }

    /**
     * 支付宝查询接口返回的支付时间为 Date，统一转换为 yyyy-MM-dd HH:mm:ss 文本
     */
    private String formatPayTime(Date sendPayDate) {
        return sendPayDate == null
                ? null
                : LocalDateTime.ofInstant(sendPayDate.toInstant(), ZoneId.systemDefault()).format(PAY_TIME_FORMATTER);
    }

    /**
     * 幂等更新订单为已支付，仅待支付订单可更新成功
     */
    private boolean syncPaidStatus(Order order, String tradeNo, String gmtPayment) {
        if (Integer.valueOf(ORDER_STATUS_PAID).equals(order.getStatus())) {
            return true;
        }
        if (Integer.valueOf(ORDER_STATUS_TIMEOUT).equals(order.getStatus())) {
            // 订单已超时关闭却收到了支付成功结果，需人工退款；返回成功避免支付宝反复重推
            log.error("订单 {} 已超时关闭但收到支付成功结果，支付宝交易号 {}，请尽快人工退款", order.getOrderNo(), tradeNo);
            return true;
        }
        if (!Integer.valueOf(ORDER_STATUS_UNPAID).equals(order.getStatus())) {
            log.warn("订单 {} 当前状态 {} 不可支付，忽略支付成功结果", order.getOrderNo(), order.getStatus());
            return false;
        }

        LocalDateTime payTime = LocalDateTime.now();
        if (gmtPayment != null && !gmtPayment.isBlank()) {
            try {
                payTime = LocalDateTime.parse(gmtPayment, PAY_TIME_FORMATTER);
            } catch (DateTimeParseException ignored) {
                // 支付宝时间格式异常时退回当前时间
            }
        }

        boolean updated = lambdaUpdate()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, ORDER_STATUS_UNPAID)
                .set(Order::getStatus, ORDER_STATUS_PAID)
                .set(Order::getPayMethod, PAY_METHOD_ALIPAY)
                .set(Order::getTradeNo, tradeNo)
                .set(Order::getPayTime, payTime)
                .update();
        if (updated) {
            log.info("订单 {} 支付成功，支付宝交易号 {}", order.getOrderNo(), tradeNo);
        } else {
            log.info("订单 {} 已被并发更新为已支付，忽略本次同步", order.getOrderNo());
        }
        return true;
    }

    @Override
    public int markTimeoutOrders() {
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        // 单条 SQL 完成批量关闭，仅待支付订单可更新，避免与支付回调互相覆盖
        int updatedCount = getBaseMapper().update(null, Wrappers.<Order>lambdaUpdate()
                .eq(Order::getStatus, ORDER_STATUS_UNPAID)
                .lt(Order::getCreateTime, deadline)
                .set(Order::getStatus, ORDER_STATUS_TIMEOUT));
        if (updatedCount > 0) {
            log.info("本次共将 {} 笔超时未支付订单（下单时间早于 {}）更新为订单超时", updatedCount, deadline);
        }
        return updatedCount;
    }

    /**
     * 判断待支付订单是否已超过支付时限
     */
    private boolean isPaymentExpired(Order order) {
        return order.getCreateTime() != null
                && order.getCreateTime().plusMinutes(timeoutMinutes).isBefore(LocalDateTime.now());
    }

    /**
     * 幂等关闭单笔超时订单，仅待支付订单可更新成功
     *
     * @return 本次是否由当前调用更新成功
     */
    private boolean markPaymentTimeout(Order order) {
        boolean updated = lambdaUpdate()
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, ORDER_STATUS_UNPAID)
                .set(Order::getStatus, ORDER_STATUS_TIMEOUT)
                .update();
        if (updated) {
            order.setStatus(ORDER_STATUS_TIMEOUT);
            log.info("订单 {} 下单超过 {} 分钟未支付，已更新为订单超时", order.getOrderNo(), timeoutMinutes);
            return true;
        }
        // 并发情况下可能已支付或已被其他任务关闭，不重复处理
        return false;
    }

    private String generateOrderNo() {
        String timestamp = LocalDateTime.now().format(ORDER_NO_FORMATTER);
        int random = ThreadLocalRandom.current().nextInt(1000);
        return "ORD" + timestamp + String.format("%03d", random);
    }
}
