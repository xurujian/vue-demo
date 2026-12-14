package com.trade.dto;

import lombok.Data;

/**
 * 发送客服会话消息
 */
@Data
public class ServiceMessageDTO {

    /** 会话ID */
    private Long ticketId;

    /** 消息内容 */
    private String content;
}
