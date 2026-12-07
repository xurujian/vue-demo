package com.admin.vo;

import lombok.Data;

import java.util.List;

@Data
public class MenuVO {

    private Long id;

    private String menuName;

    private String path;

    private String icon;

    private List<MenuVO> children;
}
