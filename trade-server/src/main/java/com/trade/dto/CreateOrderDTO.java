package com.trade.dto;

import lombok.Data;

import java.util.List;

@Data
public class CreateOrderDTO {

    private List<Item> items;

    /** 收货地址ID */
    private Long addressId;

    @Data
    public static class Item {

        private Long goodsId;

        private Integer quantity;
    }
}
