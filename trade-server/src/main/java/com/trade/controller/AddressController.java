package com.trade.controller;

import com.trade.common.Result;
import com.trade.dto.AddressDTO;
import com.trade.entity.UserAddress;
import com.trade.service.UserAddressService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 收货地址管理：仅能操作当前登录用户自己的地址
 */
@Slf4j
@RestController
@RequestMapping("/address")
public class AddressController {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    private static final int MAX_NAME_LENGTH = 50;

    private static final int MAX_ADDRESS_LENGTH = 255;

    @Resource
    private UserAddressService userAddressService;

    private Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    /**
     * 我的地址列表：默认地址排在最前
     */
    @GetMapping("/list")
    public Result<List<UserAddress>> list() {
        List<UserAddress> addresses = userAddressService.lambdaQuery()
                .eq(UserAddress::getUserId, currentUserId())
                .orderByDesc(UserAddress::getIsDefault)
                .orderByDesc(UserAddress::getId)
                .list();
        return Result.success(addresses);
    }

    /**
     * 新增 / 修改收货地址
     */
    @PostMapping("/save")
    public Result<Void> save(@RequestBody AddressDTO dto) {
        String name = dto.getReceiverName() == null ? "" : dto.getReceiverName().trim();
        String phone = dto.getReceiverPhone() == null ? "" : dto.getReceiverPhone().trim();
        String address = dto.getReceiverAddress() == null ? "" : dto.getReceiverAddress().trim();
        if (name.isEmpty()) {
            return Result.fail("收货人姓名不能为空");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            return Result.fail("收货人姓名不能超过" + MAX_NAME_LENGTH + "字");
        }
        if (!PHONE_PATTERN.matcher(phone).matches()) {
            return Result.fail("请输入正确的11位手机号");
        }
        if (address.isEmpty()) {
            return Result.fail("收货地址不能为空");
        }
        if (address.length() > MAX_ADDRESS_LENGTH) {
            return Result.fail("收货地址不能超过" + MAX_ADDRESS_LENGTH + "字");
        }

        Long userId = currentUserId();
        boolean setDefault = Boolean.TRUE.equals(dto.getIsDefault());
        if (dto.getId() == null) {
            UserAddress entity = new UserAddress();
            entity.setUserId(userId);
            entity.setReceiverName(name);
            entity.setReceiverPhone(phone);
            entity.setReceiverAddress(address);
            entity.setIsDefault(setDefault ? 1 : 0);
            entity.setCreateTime(LocalDateTime.now());
            userAddressService.save(entity);
            if (setDefault) {
                clearOtherDefault(userId, entity.getId());
            }
            log.info("用户 {} 新增收货地址 {}", userId, entity.getId());
            return Result.success();
        }

        UserAddress existing = userAddressService.getById(dto.getId());
        if (existing == null || !Objects.equals(existing.getUserId(), userId)) {
            return Result.fail("收货地址不存在");
        }
        userAddressService.lambdaUpdate()
                .eq(UserAddress::getId, dto.getId())
                .set(UserAddress::getReceiverName, name)
                .set(UserAddress::getReceiverPhone, phone)
                .set(UserAddress::getReceiverAddress, address)
                .set(UserAddress::getIsDefault, setDefault ? 1 : 0)
                .update();
        if (setDefault) {
            clearOtherDefault(userId, dto.getId());
        }
        log.info("用户 {} 修改收货地址 {}", userId, dto.getId());
        return Result.success();
    }

    /**
     * 删除收货地址
     */
    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        Long userId = currentUserId();
        UserAddress existing = userAddressService.getById(id);
        if (existing == null || !Objects.equals(existing.getUserId(), userId)) {
            return Result.fail("收货地址不存在");
        }
        userAddressService.removeById(id);
        log.info("用户 {} 删除收货地址 {}", userId, id);
        return Result.success();
    }

    /**
     * 把该用户其他地址的默认标记清除
     */
    private void clearOtherDefault(Long userId, Long keepId) {
        userAddressService.lambdaUpdate()
                .eq(UserAddress::getUserId, userId)
                .ne(UserAddress::getId, keepId)
                .set(UserAddress::getIsDefault, 0)
                .update();
    }
}
