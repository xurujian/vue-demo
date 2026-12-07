package com.trade.dto;

import lombok.Data;

@Data
public class AddressDTO {

    /** 修改时传，新增时为空 */
    private Long id;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    /** 是否设为默认地址 */
    private Boolean isDefault;
}
