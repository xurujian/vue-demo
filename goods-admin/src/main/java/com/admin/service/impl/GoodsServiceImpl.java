package com.admin.service.impl;

import com.admin.entity.Goods;
import com.admin.mapper.GoodsMapper;
import com.admin.service.GoodsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class GoodsServiceImpl extends ServiceImpl<GoodsMapper, Goods> implements GoodsService {
}
