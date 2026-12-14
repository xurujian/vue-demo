package com.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客服会话消息：USER 用户 / AI 智能助手 / STAFF 人工客服 / SYSTEM 系统提示
 */
@Data
@TableName("service_message")
public class ServiceMessage {

    public static final String TYPE_USER = "USER";
    public static final String TYPE_AI = "AI";
    public static final String TYPE_STAFF = "STAFF";
    public static final String TYPE_SYSTEM = "SYSTEM";

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 会话ID */
    private Long ticketId;

    /** USER-用户 AI-智能助手 STAFF-人工客服 SYSTEM-系统提示 */
    private String senderType;

    /** 发送人ID（AI/SYSTEM 为空） */
    private Long senderId;

    /** 发送人名称 */
    private String senderName;

    /** 消息内容 */
    private String content;

    private LocalDateTime createTime;
}
