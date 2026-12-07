package com.admin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "goods", autoResultMap = true)
public class Goods {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String goodsName;

    /** 商品描述（纯文本） */
    private String description;

    private BigDecimal price;

    private Integer stock;

    /** 商品图片地址列表（库中按 JSON 数组存储，第一张为封面） */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> images;

    /** 1-上架 0-下架 */
    private Integer status;

    private LocalDateTime createTime;
}
