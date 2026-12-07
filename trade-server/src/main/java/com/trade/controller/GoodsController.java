package com.trade.controller;

import com.trade.common.Result;
import com.trade.entity.Goods;
import com.trade.service.GoodsService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
    public Result<List<Goods>> onSale() {
        List<Goods> goods = goodsService.lambdaQuery()
                .eq(Goods::getStatus, 1)
                .orderByDesc(Goods::getCreateTime)
                .list();
        return Result.success(goods);
    }
}
