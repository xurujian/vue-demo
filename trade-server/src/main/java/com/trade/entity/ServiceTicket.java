package com.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客服工单：用户提交咨询，客服在后台回复
 */
@Data
@TableName("service_ticket")
public class ServiceTicket {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 咨询用户 */
    private Long userId;

    /** 咨询账号昵称（提交时快照，方便客服识别） */
    private String username;

    /** 关联订单ID（可空） */
    private Long orderId;

    /** 关联订单号（可空） */
    private String orderNo;

    /** 咨询内容 */
    private String content;

    /** 客服回复 */
    private String reply;

    /** 0-待回复 1-已回复（兼容旧版留言模式，多轮会话使用 needHuman） */
    private Integer status;

    /** 1-需要人工介入 0-机器人接待 */
    private Integer needHuman;

    /** 最后一条消息摘要 */
    private String lastMessage;

    /** 最后一条消息时间 */
    private LocalDateTime lastTime;

    private LocalDateTime createTime;

    /** 回复时间 */
    private LocalDateTime replyTime;

    /** 回复人 */
    private String replyBy;
}
