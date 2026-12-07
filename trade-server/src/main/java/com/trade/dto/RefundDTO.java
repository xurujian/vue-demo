package com.trade.dto;

import lombok.Data;

@Data
public class RefundDTO {

    /** 订单ID */
    private Long orderId;

    /** 申请原因 */
    private String reason;
}
