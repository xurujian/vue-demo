package com.admin.dto;

import lombok.Data;

@Data
public class ResetPasswordDTO {
    private String phone;
    private String email;
    private String code;
    private String password;
}
