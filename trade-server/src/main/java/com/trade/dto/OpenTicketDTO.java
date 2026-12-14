package com.trade.dto;

import lombok.Data;

/**
 * 打开客服会话（每个用户复用最近一个会话）
 */
@Data
public class OpenTicketDTO {

    /** 关联订单ID（可空，从订单页进入时带上） */
    private Long orderId;
}
