package com.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("orders")
public class Order {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    private BigDecimal totalAmount;

    /** 1-待支付 2-已支付 3-已取消 4-已超时 5-已退款 6-已退货 */
    private Integer status;

    /** 支付方式：ALIPAY */
    private String payMethod;

    /** 支付宝交易号 */
    private String tradeNo;

    /** 支付时间 */
    private LocalDateTime payTime;

    /** 收货地址ID */
    private Long addressId;

    /** 收货人姓名（下单时快照） */
    private String receiverName;

    /** 收货人电话（下单时快照） */
    private String receiverPhone;

    /** 收货地址（下单时快照） */
    private String receiverAddress;

    private LocalDateTime createTime;
}
