package com.admin.dto;

import lombok.Data;

@Data
public class CreateUserDTO {

    private String username;

    private String password;

    private String nickname;

    private String phone;

    /** ADMIN-后台用户 USER-普通用户 */
    private String role;
}
