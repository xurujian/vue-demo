package com.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品（交易系统只读：商品维护在 goods-admin 商品后台）
 */
@Data
@TableName(value = "goods", autoResultMap = true)
public class Goods {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String goodsName;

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
