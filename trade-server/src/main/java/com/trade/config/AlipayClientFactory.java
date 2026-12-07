package com.trade.config;

import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 支付宝客户端工厂：首次使用时按配置创建，未配置密钥时给出明确提示
 */
@Slf4j
@Component
public class AlipayClientFactory {

    private static final String CONFIG_HINT =
            "支付宝沙箱支付未配置，请先在 application.yml 中填写 alipay.app-id、alipay.private-key、alipay.alipay-public-key";

    @Resource
    private AlipayProperties properties;

    private volatile AlipayClient client;

    /**
     * 启动时提示配置状态，避免直到下单支付才暴露缺失项
     */
    @PostConstruct
    public void init() {
        if (properties.isConfigured()) {
            log.info("支付宝沙箱支付已配置，appId：{}", properties.getAppId());
        } else {
            log.warn(CONFIG_HINT);
        }
    }

    public AlipayClient getClient() {
        if (!properties.isConfigured()) {
            throw new IllegalArgumentException(CONFIG_HINT);
        }
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    client = new DefaultAlipayClient(properties.getGatewayUrl(), properties.getAppId(),
                            properties.getPrivateKey(), "json", properties.getCharset(),
                            properties.getAlipayPublicKey(), properties.getSignType());
                }
            }
        }
        return client;
    }
}
