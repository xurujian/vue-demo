package com.admin.dto;

import lombok.Data;

@Data
public class SendResetCodeDTO {
    private String phone;
    private String email;
}
