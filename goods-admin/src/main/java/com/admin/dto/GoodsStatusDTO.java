package com.admin.dto;

import lombok.Data;

@Data
public class GoodsStatusDTO {

    private Long id;

    /** 1-上架 0-下架 */
    private Integer status;
}
