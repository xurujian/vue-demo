package com.trade.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class OrderVO {

    private Long id;

    private String orderNo;

    private Long userId;

    private String username;

    private BigDecimal totalAmount;

    private Integer status;

    private String payMethod;

    private String tradeNo;

    private LocalDateTime payTime;

    private LocalDateTime createTime;

    /** 收货人姓名 */
    private String receiverName;

    /** 收货人电话 */
    private String receiverPhone;

    /** 收货地址 */
    private String receiverAddress;

    /** 退款/退货类型：REFUND-仅退款 RETURN-退货退款 */
    private String refundType;

    /** 退款/退货原因 */
    private String refundReason;

    private List<ItemVO> items;

    @Data
    public static class ItemVO {

        private Long goodsId;

        private String goodsName;

        /** 商品图片地址列表（取当前商品数据，第一张为封面） */
        private List<String> images;

        private BigDecimal price;

        private Integer quantity;

        private BigDecimal subtotal;
    }
}
