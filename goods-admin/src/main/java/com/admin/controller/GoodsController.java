package com.admin.controller;

import com.admin.common.Result;
import com.admin.dto.CreateGoodsDTO;
import com.admin.dto.GoodsStatusDTO;
import com.admin.entity.Goods;
import com.admin.service.GoodsService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/goods")
public class GoodsController {

    /** 单个商品最多保存的图片数 */
    private static final int MAX_IMAGES = 9;

    /** 商品描述最大长度 */
    private static final int MAX_DESCRIPTION_LENGTH = 1000;

    /** 库存上限，防止异常大值参与下单扣减 */
    private static final int MAX_STOCK = 10_000_000;

    /** 商品价格上限，与库表 DECIMAL(10,2) 保持一致 */
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    @Resource
    private GoodsService goodsService;

    /**
     * 商品列表（含下架商品，支持名称模糊搜索）
     */
    @GetMapping("/list")
    public Result<List<Goods>> list(@RequestParam(required = false) String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        List<Goods> goods = goodsService.lambdaQuery()
                .like(!kw.isEmpty(), Goods::getGoodsName, kw)
                .orderByDesc(Goods::getCreateTime)
                .list();
        return Result.success(goods);
    }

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

    /**
     * 上架新商品
     */
    @PostMapping("/add")
    public Result<Void> add(@RequestBody CreateGoodsDTO dto) {
        String name = dto.getGoodsName() == null ? "" : dto.getGoodsName().trim();
        if (name.isEmpty()) {
            return Result.fail("商品名称不能为空");
        }
        String priceStockError = validatePriceAndStock(dto);
        if (priceStockError != null) {
            return Result.fail(priceStockError);
        }
        String description = normalizeDescription(dto.getDescription());
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            return Result.fail("商品描述不能超过" + MAX_DESCRIPTION_LENGTH + "字");
        }
        if (goodsService.lambdaQuery().eq(Goods::getGoodsName, name).count() > 0) {
            return Result.fail("商品名称已存在");
        }

        Goods goods = new Goods();
        goods.setGoodsName(name);
        goods.setDescription(description);
        goods.setPrice(dto.getPrice());
        goods.setStock(dto.getStock());
        goods.setImages(normalizeImages(dto.getImages()));
        goods.setStatus(1);
        goods.setCreateTime(LocalDateTime.now());
        goodsService.save(goods);
        log.info("商品上架成功: {}", name);
        return Result.success();
    }

    /**
     * 修改商品名称、价格、库存
     */
    @PostMapping("/update")
    public Result<Void> update(@RequestBody CreateGoodsDTO dto) {
        if (dto.getId() == null) {
            return Result.fail("商品ID不能为空");
        }
        Goods goods = goodsService.getById(dto.getId());
        if (goods == null) {
            return Result.fail("商品不存在");
        }
        String name = dto.getGoodsName() == null ? "" : dto.getGoodsName().trim();
        if (name.isEmpty()) {
            return Result.fail("商品名称不能为空");
        }
        String priceStockError = validatePriceAndStock(dto);
        if (priceStockError != null) {
            return Result.fail(priceStockError);
        }
        String description = normalizeDescription(dto.getDescription());
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            return Result.fail("商品描述不能超过" + MAX_DESCRIPTION_LENGTH + "字");
        }
        if (goodsService.lambdaQuery()
                .eq(Goods::getGoodsName, name)
                .ne(Goods::getId, dto.getId())
                .count() > 0) {
            return Result.fail("商品名称已存在");
        }

        Goods updateEntity = new Goods();
        updateEntity.setId(dto.getId());
        updateEntity.setGoodsName(name);
        updateEntity.setPrice(dto.getPrice());
        updateEntity.setStock(dto.getStock());
        // images 为 null 表示本次不改动图片
        if (dto.getImages() != null) {
            updateEntity.setImages(normalizeImages(dto.getImages()));
        }
        // 使用 updateById 以便 images 字段的 JSON 序列化生效
        goodsService.updateById(updateEntity);
        // description 为 null 表示本次不改动；updateById 忽略 null，需用 UpdateWrapper 才能把描述清空
        if (dto.getDescription() != null) {
            goodsService.lambdaUpdate()
                    .eq(Goods::getId, dto.getId())
                    .set(Goods::getDescription, description)
                    .update();
        }
        log.info("商品修改成功: {}", name);
        return Result.success();
    }

    /**
     * 上架 / 下架
     */
    @PostMapping("/status")
    public Result<Void> updateStatus(@RequestBody GoodsStatusDTO dto) {
        if (dto.getId() == null) {
            return Result.fail("商品ID不能为空");
        }
        if (dto.getStatus() == null || (dto.getStatus() != 0 && dto.getStatus() != 1)) {
            return Result.fail("状态值不合法");
        }
        boolean updated = goodsService.lambdaUpdate()
                .eq(Goods::getId, dto.getId())
                .set(Goods::getStatus, dto.getStatus())
                .update();
        if (!updated) {
            return Result.fail("商品不存在");
        }
        log.info("商品 {} 状态变更为 {}", dto.getId(), dto.getStatus() == 1 ? "上架" : "下架");
        return Result.success();
    }

    /**
     * 价格与库存范围校验，通过时返回 null
     */
    private String validatePriceAndStock(CreateGoodsDTO dto) {
        if (dto.getPrice() == null || dto.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            return "商品价格必须大于0";
        }
        if (dto.getPrice().compareTo(MAX_PRICE) > 0) {
            return "商品价格不能超过 " + MAX_PRICE.toPlainString() + " 元";
        }
        if (dto.getStock() == null || dto.getStock() < 0) {
            return "库存不能为负数";
        }
        if (dto.getStock() > MAX_STOCK) {
            return "库存不能超过 " + MAX_STOCK + " 件";
        }
        return null;
    }

    /**
     * 清理商品描述：去掉首尾空白，空字符串归一为 null
     */
    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String text = description.trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 清理图片地址：去空、去重、限长、限制数量
     */
    private List<String> normalizeImages(List<String> images) {
        if (images == null) {
            return null;
        }
        return images.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(url -> !url.isEmpty() && url.length() <= 500)
                .distinct()
                .limit(MAX_IMAGES)
                .collect(Collectors.toList());
    }

    /**
     * 删除商品
     */
    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        if (!goodsService.removeById(id)) {
            return Result.fail("商品不存在");
        }
        log.info("商品删除成功: {}", id);
        return Result.success();
    }
}
