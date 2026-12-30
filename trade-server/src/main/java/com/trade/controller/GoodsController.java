package com.trade.controller;

import com.trade.common.Result;
import com.trade.dto.GoodsPageDTO;
import com.trade.entity.Goods;
import com.trade.service.GoodsService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

/**
 * 下单页商品查询（只读，商品维护在 goods-admin 商品后台）
 */
@RestController
@RequestMapping("/goods")
public class GoodsController {

    @Resource
    private GoodsService goodsService;

    /**
     * 已上架商品（下单页展示）
     */
    @GetMapping("/onSale")
    public Result<GoodsPageDTO<Goods>> onSale(
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "12") Long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "all") String stockFilter) {
        long current = Math.max(page, 1L);
        long pageSize = Math.max(1L, Math.min(size, 50L));

        LambdaQueryWrapper<Goods> wrapper = new LambdaQueryWrapper<Goods>()
                .eq(Goods::getStatus, 1);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(item -> item.like(Goods::getGoodsName, keyword.trim())
                    .or().like(Goods::getDescription, keyword.trim()));
        }
        if ("stock".equals(stockFilter)) {
            wrapper.gt(Goods::getStock, 0);
        } else if ("soldout".equals(stockFilter)) {
            wrapper.le(Goods::getStock, 0);
        }
        wrapper.orderByDesc(Goods::getCreateTime);

        Page<Goods> result = goodsService.page(new Page<>(current, pageSize), wrapper);
        GoodsPageDTO<Goods> data = new GoodsPageDTO<>();
        data.setRecords(result.getRecords());
        data.setTotal(result.getTotal());
        data.setCurrent(result.getCurrent());
        data.setPageSize(result.getSize());
        return Result.success(data);
    }
}
