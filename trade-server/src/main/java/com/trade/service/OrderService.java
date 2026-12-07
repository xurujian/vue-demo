package com.trade.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.trade.dto.CreateOrderDTO;
import com.trade.dto.RefundDTO;
import com.trade.entity.Order;
import com.trade.vo.OrderVO;

import java.util.List;

public interface OrderService extends IService<Order> {

    /**
     * 批量下单：校验收货地址与库存，原子扣减库存后生成订单
     */
    Order createOrder(Long userId, CreateOrderDTO dto);

    /**
     * 订单列表（含下单用户、收货信息与商品明细）
     */
    List<OrderVO> listOrders();

    /**
     * 发起支付宝沙箱电脑网站支付，返回自动提交的支付表单 HTML
     */
    String createAlipayPagePay(Long orderId);

    /**
     * 处理支付宝异步通知
     */
    boolean handleAlipayNotify(java.util.Map<String, String> params);

    /**
     * 查询并同步支付宝支付状态
     */
    Order syncAlipayPaymentStatus(Long orderId);

    /**
     * 将超过支付时限仍未支付的订单更新为订单超时
     */
    int markTimeoutOrders();

    /**
     * 申请仅退款：仅已支付订单可申请，退款后恢复库存
     */
    void applyRefund(Long userId, RefundDTO dto);

    /**
     * 申请退货退款：仅已支付订单可申请，退货后恢复库存
     */
    void applyReturn(Long userId, RefundDTO dto);
}
