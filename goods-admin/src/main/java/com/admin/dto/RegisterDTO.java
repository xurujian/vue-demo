package com.admin.dto;

import lombok.Data;

@Data
public class RegisterDTO {
    private String username;
    private String phone;
    private String email;
    private String code;
    private String nickname;
    private String password;
}
