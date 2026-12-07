package com.trade.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 支付宝沙箱支付配置
 */
@Slf4j
@Data
@Component
@ConfigurationProperties(prefix = "alipay")
public class AlipayProperties {

    /** 支付宝网关，沙箱环境为 https://openapi-sandbox.dl.alipaydev.com/gateway.do */
    private String gatewayUrl;

    /** 沙箱应用 APPID */
    private String appId;

    /** 应用私钥（PKCS8 单行 Base64，不含头尾） */
    private String privateKey;

    /** 应用私钥文件路径，private-key 为空时从该文件读取 */
    private String privateKeyPath;

    /** 支付宝公钥（单行 Base64，不含头尾） */
    private String alipayPublicKey;

    /** 支付宝公钥文件路径，alipay-public-key 为空时从该文件读取 */
    private String alipayPublicKeyPath;

    /** 异步通知地址 */
    private String notifyUrl;

    /** 支付完成后的同步跳转地址 */
    private String returnUrl;

    /** 签名类型 */
    private String signType = "RSA2";

    /** 字符编码 */
    private String charset = "UTF-8";

    /** 电脑网站支付产品码 */
    private String productCode = "FAST_INSTANT_TRADE_PAY";

    public void setAppId(String appId) {
        this.appId = appId == null ? null : appId.trim();
    }

    public void setPrivateKey(String privateKey) {
        this.privateKey = normalizeKey(privateKey);
    }

    public void setAlipayPublicKey(String alipayPublicKey) {
        this.alipayPublicKey = normalizeKey(alipayPublicKey);
    }

    /**
     * 三项密钥配置齐全才视为已配置
     */
    public boolean isConfigured() {
        return hasText(appId) && hasText(privateKey) && hasText(alipayPublicKey);
    }

    /**
     * 密钥外置：配置文件中未直接填写时，从 private-key-path / alipay-public-key-path 指向的本地文件加载，
     * 避免把私钥明文写进仓库；环境变量注入的值优先级更高，不会被文件覆盖
     */
    @PostConstruct
    public void loadKeysFromFile() {
        if (!hasText(privateKey) && hasText(privateKeyPath)) {
            privateKey = readKeyFile(privateKeyPath, "应用私钥");
        }
        if (!hasText(alipayPublicKey) && hasText(alipayPublicKeyPath)) {
            alipayPublicKey = readKeyFile(alipayPublicKeyPath, "支付宝公钥");
        }
    }

    private String readKeyFile(String path, String keyName) {
        Path file = Paths.get(path);
        if (!Files.isReadable(file)) {
            log.warn("{}文件不存在或不可读：{}", keyName, file.toAbsolutePath());
            return null;
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            log.info("已从本地文件加载{}：{}", keyName, file.toAbsolutePath());
            return normalizeKey(content);
        } catch (IOException e) {
            log.warn("读取{}文件失败：{}", keyName, file.toAbsolutePath(), e);
            return null;
        }
    }

    /**
     * 兼容整段 PEM 粘贴：去掉 BEGIN/END 头尾、换行缩进以及字面量 \n，只保留单行 Base64
     */
    private String normalizeKey(String key) {
        if (key == null) {
            return null;
        }
        return key.replace("\\n", "")
                .replaceAll("-----(BEGIN|END)[^-]*-----", "")
                .replaceAll("\\s+", "");
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
