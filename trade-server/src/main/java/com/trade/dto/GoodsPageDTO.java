package com.trade.dto;

import lombok.Data;

import java.util.List;

@Data
public class GoodsPageDTO<T> {
    private List<T> records;
    private Long total;
    private Long current;
    private Long pageSize;
}
