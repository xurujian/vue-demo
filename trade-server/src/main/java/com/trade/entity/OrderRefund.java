package com.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退款 / 退货记录
 */
@Data
@TableName("order_refund")
public class OrderRefund {

    /** 类型：仅退款 */
    public static final String TYPE_REFUND = "REFUND";

    /** 类型：退货退款 */
    public static final String TYPE_RETURN = "RETURN";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private String orderNo;

    private Long userId;

    /** REFUND-仅退款 RETURN-退货退款 */
    private String type;

    /** 退款金额 */
    private BigDecimal amount;

    /** 申请原因 */
    private String reason;

    /** 1-处理中 2-退款成功 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime finishTime;
}
