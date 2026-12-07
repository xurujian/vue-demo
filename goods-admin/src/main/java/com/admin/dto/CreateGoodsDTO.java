package com.admin.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class CreateGoodsDTO {

    /** 修改时必填 */
    private Long id;

    private String goodsName;

    /** 商品描述（纯文本），修改时传 null 表示不改动 */
    private String description;

    private BigDecimal price;

    private Integer stock;

    /** 商品图片地址列表，第一张作为封面 */
    private List<String> images;
}
